package com.arch.sns.core.data

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.Frame
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.PostView
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.domain.model.Post as DomainPost
import com.arch.sns.core.model.AppNotification
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.CommentPreview
import com.arch.sns.core.model.CuratorCard
import com.arch.sns.core.model.HotCover
import com.arch.sns.core.model.HotItem
import com.arch.sns.core.model.NotificationKind
import com.arch.sns.core.model.FollowListEntry
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.model.User
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import java.time.Instant
import java.util.Date
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await



internal fun hotItemsOf(raw: Any?): List<HotItem> {
    val rows = raw as? List<*> ?: return emptyList()
    return rows.mapNotNull { row ->
        val map = row as? Map<*, *> ?: return@mapNotNull null
        val postId = map["postId"] as? String ?: return@mapNotNull null
        val cover = map["cover"] as? Map<*, *>
        HotItem(
            postId = postId,
            authorId = map["authorId"] as? String ?: "",
            authorName = map["authorName"] as? String ?: "",
            title = map["title"] as? String ?: "",
            cover = when {
                cover == null -> null
                cover["photoPath"] is String -> HotCover(photoPath = cover["photoPath"] as String)
                cover["keyword"] is String -> HotCover(
                    keyword = cover["keyword"] as String,
                    title = cover["title"] as? String,
                )
                else -> null
            },
            reactionScore = (map["reactionScore"] as? Number)?.toDouble() ?: 0.0,
        )
    }
}

internal fun DocumentSnapshot.toUser(): User? {
    if (!exists()) return null
    return User(
        id = id,
        handle = getString("handle").orEmpty(),
        displayName = getString("displayName") ?: getString("name").orEmpty(),
        bio = getString("bio").orEmpty(),
        photoPath = getString("photoPath"),
        deleteRequestedAt = if (getString("state") == "deleting") Instant.EPOCH else null,
    )
}

/**
 * 글 문서 → [PostRead](domain [PostView] + 작성자·블록).
 * [withBlocks]면(글 상세) 장의 블록마다 `blocks/{id}`를 읽어 모든 칸을 채운다.
 * 아니면(목록) 글 문서의 요약(keyword·title)만 쓴다. db.md: 글 상세는 블록 문서를 직접 읽는다.
 */
internal suspend fun DocumentSnapshot.asPostRead(me: String, withBlocks: Boolean = false): PostRead? {
    if (!exists()) return null
    val authorId = getString("authorId") ?: return null
    val moderation = moderationFromWire(getString("moderation"))
    val underReview = moderation.asUnderReview() && authorId == me
    if (getBoolean("listable") == false && !underReview) return null
    val liked = runCatching {
        reference.collection("likes").document(me).get().await().exists()
    }.getOrDefault(false)
    val copied = User(
        id = authorId,
        handle = getString("authorHandle").orEmpty(),
        displayName = getString("authorName").orEmpty(),
        bio = getString("authorBio").orEmpty(),
        photoPath = getString("authorPhotoPath"),
    )
    val author = if (copied.handle.isEmpty() && copied.displayName.isEmpty()) {
        runCatching { reference.firestore.collection("users").document(authorId).get().await().toUser() }.getOrNull()
            ?: copied
    } else {
        copied
    }
    val published = instant("publishedAt").let { if (it == Instant.EPOCH) instant("createdAt") else it }
    val updated = instant("updatedAt").let { if (it == Instant.EPOCH) published else it }
    val (frames, blocks) = readFrames(withBlocks)
    val view = PostView(
        post = DomainPost(
            id = PostId(id),
            authorId = UserId(authorId),
            title = getString("title").orEmpty(),
            body = getString("body").orEmpty(),
            frames = frames,
            visibility = visibilityFromWire(getString("visibility")),
            moderation = moderation,
            publishedAt = published,
            updatedAt = updated,
        ),
        likeCount = (getLong("likeCount") ?: 0L).toInt(),
        likedByMe = liked,
        bookmarkCount = (getLong("bookmarkCount") ?: 0L).toInt(),
        commentCount = (getLong("commentCount") ?: 0L).toInt(),
        underReview = underReview,
        appealNote = if (underReview) getString("appeal") else null,
    )
    return PostRead(
        view = view,
        author = author,
        blocks = withOwnerHandles(blocks, authorId, author.handle),
        tags = stringList("tags").ifEmpty { stringList("keywords") },
        lastComment = (get("lastComment") as? Map<*, *>)?.let { m ->
            val commentId = m["id"] as? String
            val by = m["authorId"] as? String
            val body = m["body"] as? String
            if (commentId == null || by == null || body.isNullOrBlank()) null
            else CommentPreview(commentId, by, (m["authorHandle"] as? String).orEmpty(), body)
        },
    )
}

internal fun PostRead.withOverrides(likes: Map<String, Boolean>, bookmarked: Boolean): PostRead {
    val liked = likes[view.post.id.value]
    val viewNext = if (liked == null || liked == view.likedByMe) {
        view.copy(bookmarkedByMe = bookmarked)
    } else {
        val count = if (liked) view.likeCount + 1 else (view.likeCount - 1).coerceAtLeast(0)
        view.copy(likedByMe = liked, likeCount = count, bookmarkedByMe = bookmarked)
    }
    return copy(view = viewNext)
}

/**
 * 블록 원작자 아이디(2026-11-05). 글쓴이의 블록이면 글쓴이 아이디, 남의 블록을 빌려 왔으면
 * `users/{ownerId}`를 읽는다(앱이 떠 있는 동안 캐시). 아이디를 바꾸면 다음 읽기부터 새 아이디가 보인다.
 */
internal suspend fun DocumentSnapshot.withOwnerHandles(
    blocks: List<PostBlockRef>,
    authorId: String,
    authorHandle: String,
): List<NoteBlock> {
    suspend fun handleOf(uid: String): String? =
        if (uid == authorId) {
            authorHandle.ifBlank { null }
        } else {
            ownerHandleCache[uid] ?: runCatching {
                reference.firestore.collection("users").document(uid).get().await().getString("handle")
            }.getOrNull()?.ifBlank { null }?.also { ownerHandleCache[uid] = it }
        }
    return blocks.map { ref ->
        val owner = ref.block.ownerId.value.ifBlank { null }
        if (ref.unavailable || owner == null) {
            ref.toNoteBlock()
        } else {
            ref.toNoteBlock(
                ownerHandle = handleOf(owner),
                originHandle = ref.originOwnerId?.takeIf { it != owner }?.let { handleOf(it) },
            )
        }
    }
}

private val ownerHandleCache = java.util.concurrent.ConcurrentHashMap<String, String>()

/** `posts.frames`(`{kind: "photo", path}` / `{kind: "block", blockId, summary}`)를 domain 장·블록으로. */
internal suspend fun DocumentSnapshot.readFrames(fetchBlocks: Boolean): Pair<List<Frame>, List<PostBlockRef>> {
    val raw = get("frames") as? List<*> ?: return emptyList<Frame>() to emptyList()
    val frames = mutableListOf<Frame>()
    val byId = linkedMapOf<String, PostBlockRef>()
    val summaries = linkedMapOf<String, PostBlockRef>()
    raw.forEach { entry ->
        val map = entry as? Map<*, *> ?: return@forEach
        when (map["kind"]) {
            "photo" -> (map["path"] as? String)?.let {
                frames += Frame.Photo(it, (map["caption"] as? String)?.ifBlank { null })
            }
            "block" -> {
                val blockId = map["blockId"] as? String ?: return@forEach
                frames += Frame.BlockRef(BlockId(blockId))
                if (blockId in byId || blockId in summaries) return@forEach
                val summary = map["summary"] as? Map<*, *>
                // 지워졌거나 남의 비공개 블록이면 규칙이 읽기를 거부한다.
                val doc = if (fetchBlocks) {
                    runCatching { reference.firestore.collection("blocks").document(blockId).get().await() }.getOrNull()
                } else {
                    null
                }
                if (doc != null && doc.exists()) {
                    byId[blockId] = PostBlockRef(
                        block = doc.toDomainBlock(),
                        originOwnerId = (doc.get("forkOf") as? Map<*, *>)?.get("ownerId") as? String,
                    )
                } else {
                    summaries[blockId] = PostBlockRef(
                        block = blockFromWire(
                            blockId = blockId,
                            keyword = summary?.get("keyword") as? String ?: "",
                            title = summary?.get("title") as? String ?: "",
                            ownerId = summary?.get("ownerId") as? String,
                            visibility = summary?.get("visibility") as? String,
                            moderation = summary?.get("moderation") as? String,
                            version = (summary?.get("version") as? Number)?.toInt() ?: 1,
                            archiveNo = (summary?.get("archiveNo") as? Number)?.toInt(),
                        ),
                        // 상세에서 읽지 못했으면 볼 수 없는 블록으로 보인다.
                        unavailable = fetchBlocks,
                    )
                }
            }
        }
    }
    // 장 blockId 순서로 조립. 본문은 blocks/{id}, 없으면 프레임 summary(local의 임베디드 폴백과 같음).
    val blocks = assemblePostBlocks(
        frameBlockIds = frames.mapNotNull { it.blockIdOrNull() },
        byId = byId,
        fallback = summaries,
    )
    return frames to blocks
}

internal fun DocumentSnapshot.toDomainBlock() = blockFromWire(
    blockId = id,
    keyword = getString("keyword").orEmpty(),
    title = getString("title").orEmpty(),
    ownerId = getString("ownerId"),
    visibility = getString("visibility"),
    moderation = getString("moderation"),
    fields = parseWireFields(get("fields")),
    originPostId = getString("originPostId"),
    version = (getLong("version") ?: 1L).toInt(),
    updatedAt = instant("updatedAt"),
    archiveNo = getLong("archiveNo")?.toInt(),
)

internal suspend fun DocumentSnapshot.asComment(postId: String, me: String): Comment? {
    if (!exists()) return null
    val authorId = getString("authorId") ?: return null
    if (getString("moderation") == "hidden" && authorId != me) return null
    val copied = User(
        id = authorId,
        handle = getString("authorHandle").orEmpty(),
        displayName = getString("authorName").orEmpty(),
        bio = getString("authorBio").orEmpty(),
    )
    val author = if (copied.handle.isEmpty() && copied.displayName.isEmpty()) {
        runCatching { reference.firestore.collection("users").document(authorId).get().await().toUser() }.getOrNull()
            ?: copied
    } else {
        copied
    }
    return Comment(
        id = id,
        postId = postId,
        author = author,
        body = getString("body").orEmpty(),
        createdAt = instant("createdAt"),
        underReview = getString("moderation") == "hidden" && authorId == me,
    )
}

internal fun DocumentSnapshot.instant(field: String): Instant {
    getTimestamp(field)?.let { return it.toDate().toInstant() }
    val millis = getLong(field) ?: return Instant.EPOCH
    return Instant.ofEpochMilli(millis)
}

internal fun DocumentSnapshot.stringList(field: String): List<String> =
    (get(field) as? List<*>)?.mapNotNull { it as? String }.orEmpty()

internal fun DocumentSnapshot.toNotification(
    me: String,
    names: Map<String, String>,
): Pair<List<String>, AppNotification>? {
    val created = instant("createdAt")
    if (created == Instant.EPOCH) return null
    val cutoff = System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000
    if (created.toEpochMilli() < cutoff) return null
    val kind = runCatching { NotificationKind.valueOf(getString("kind").orEmpty()) }.getOrNull() ?: return null
    val actors = stringList("actorIds")
    val actorCount = (getLong("actorCount") ?: actors.size.toLong()).toInt().coerceAtLeast(actors.size)
    val targetPostId = getString("targetPostId") ?: getString("postId")
    val targetBlockId = getString("targetBlockId")
    val leadId = actors.lastOrNull()
    val lead = leadId?.let { names[it] } ?: "누군가"
    val (title, body, userId) = notificationCopy(kind, id, leadId, lead, actorCount, targetPostId, targetBlockId, me)
    return actors to AppNotification(
        id = id,
        kind = kind,
        title = title,
        body = body,
        createdAt = created,
        read = getBoolean("read") == true,
        postId = targetPostId,
        userId = userId,
    )
}

internal fun notificationCopy(
    kind: NotificationKind,
    id: String,
    leadId: String?,
    lead: String,
    actorCount: Int,
    targetPostId: String?,
    targetBlockId: String?,
    me: String,
): Triple<String, String, String?> = when (kind) {
    NotificationKind.Follow -> Triple("새 팔로우", "${lead}님이 회원님을 팔로우했습니다", leadId)
    NotificationKind.Like -> Triple(
        "좋아요",
        if (actorCount <= 1) "${lead}님이 회원님의 글을 좋아합니다" else "${lead}님 외 ${actorCount - 1}명이 회원님의 글을 좋아합니다",
        null,
    )
    NotificationKind.Comment -> Triple("댓글", "${lead}님이 댓글을 남겼습니다", null)
    NotificationKind.BlockLink -> Triple("기록 링크", "${lead}님이 기록을 링크했습니다", null)
    NotificationKind.LinkedBlockChanged -> Triple("기록 변경", "링크한 기록이 바뀌었습니다", null)
    NotificationKind.Report -> {
        val body = when {
            targetBlockId != null -> "회원님의 기록이 검토 중입니다"
            id.startsWith("report_comment_") -> "회원님의 댓글이 검토 중입니다"
            targetPostId != null -> "회원님의 글이 검토 중입니다"
            else -> "회원님의 프로필이 검토 중입니다"
        }
        Triple("신고", body, if (targetPostId == null && targetBlockId == null) me else null)
    }
}

internal fun followId(followerId: String, followeeId: String) = "${followerId}_$followeeId"

internal fun reportKey(kind: ReportTargetKind, id: String) = "${kind.name}_$id"

/** 규칙이 받는 target.id. 댓글은 `postId/commentId`. 문서 id에는 슬래시를 넣지 않는다. */
internal fun reportTargetId(kind: ReportTargetKind, targetId: String, postId: String?): String? =
    if (kind == ReportTargetKind.Comment) {
        val parent = postId?.takeIf { it.isNotBlank() } ?: return null
        "$parent/$targetId"
    } else {
        targetId
    }
