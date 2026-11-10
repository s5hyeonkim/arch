package com.arch.sns.core.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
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
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.Profile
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
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class FirestoreSocialRepository(
    private val db: FirebaseFirestore,
    override val currentUserId: String,
    private val functions: FirebaseFunctions? = null,
) : SocialRepository {
    private val feedSources = CopyOnWriteArrayList<PagingSource<DocumentSnapshot, Post>>()
    private val blockedIds = MutableStateFlow<Set<String>>(emptySet())
    private val reportedKeys = MutableStateFlow<Set<String>>(emptySet())
    private val likeOverride = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    /** 담기를 누르면 서버 답을 기다리지 않고 바로 보이게. 글 id → 담음 여부. */
    private val bookmarkOverride = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    /** 내가 담은 글 id. users/{me}/bookmarks를 한 번 구독해 피드·글 상세·프로필이 함께 쓴다. */
    private val bookmarkedIds = MutableStateFlow<Set<String>>(emptySet())
    private val bookmarkLock = Any()
    private var bookmarkListening = false

    /** 지금 담겨 있는 글 id(서버 목록 + 방금 누른 것). */
    private val savedIds: Flow<Set<String>> = combine(bookmarkedIds, bookmarkOverride) { ids, override ->
        ids - override.filterValues { !it }.keys + override.filterValues { it }.keys
    }

    private fun ensureBookmarkListener() {
        synchronized(bookmarkLock) {
            if (bookmarkListening) return
            bookmarkListening = true
        }
        db.collection("users").document(currentUserId).collection("bookmarks")
            .addSnapshotListener { snapshot, _ ->
                bookmarkedIds.value = snapshot?.documents?.map { it.id }?.toSet().orEmpty()
            }
    }
    private val blockedLock = Any()
    private var blockedListening = false

    override fun feed(): Flow<PagingData<Post>> = Pager(
        config = PagingConfig(pageSize = PAGE_SIZE, initialLoadSize = PAGE_SIZE, enablePlaceholders = false),
    ) {
        PostPagingSource(
            query = feedQuery(),
            me = currentUserId,
        ).also(feedSources::add)
    }.flow

    /**
     * 피드 후보. db.md "쿼리와 복합 인덱스": listable == true, 최근 14일, publishedAt 내림차순.
     * 규칙이 목록 쿼리를 허락하려면 조건에 listable == true가 있어야 한다.
     */
    private fun feedQuery(): Query = db.collection("posts")
        .whereEqualTo("listable", true)
        .whereGreaterThanOrEqualTo("publishedAt", Timestamp(Date(System.currentTimeMillis() - FEED_WINDOW_MS)))
        .orderBy("publishedAt", Query.Direction.DESCENDING)

    override fun observeFeed(): Flow<List<Post>> =
        observeFeedRead().map { list -> list.map { it.asModelPost() } }

    override fun observeFeedRead(): Flow<List<PostRead>> {
        ensureBlockedListener()
        ensureReportListener()
        ensureBookmarkListener()
        return combine(rawFeedRead(), blockedIds, reportedKeys, likeOverride, savedIds) { reads, blocked, reported, likes, saved ->
            reads.filter { read ->
                read.author.id !in blocked &&
                    reportKey(ReportTargetKind.Post, read.view.post.id.value) !in reported &&
                    reportKey(ReportTargetKind.User, read.author.id) !in reported
            }.map { read ->
                // 내가 차단한 사람·신고한 댓글이 최근 댓글이면 그 줄은 숨긴다(명세).
                val last = read.lastComment?.takeUnless { c ->
                    c.authorId in blocked ||
                        reportKey(ReportTargetKind.Comment, c.id) in reported ||
                        reportKey(ReportTargetKind.User, c.authorId) in reported
                }
                read.withOverrides(likes, bookmarked = read.view.post.id.value in saved)
                    .copy(lastComment = last)
            }
        }
    }

    override fun observeSearchCorpus(): Flow<List<Post>> {
        ensureBlockedListener()
        ensureReportListener()
        ensureBookmarkListener()
        // 기간 제한 없이 공개 글 최근 SEARCH_CORPUS개. 블록 칸까지 읽어 #키·칸 조건 검색이 된다.
        val query = db.collection("posts")
            .whereEqualTo("listable", true)
            .orderBy("publishedAt", Query.Direction.DESCENDING)
            .limit(SEARCH_CORPUS.toLong())
        return combine(rawPosts(query), blockedIds, reportedKeys, likeOverride, savedIds) { posts, blocked, reported, likes, saved ->
            posts.filter { post ->
                post.author.id !in blocked &&
                    reportKey(ReportTargetKind.Post, post.id) !in reported &&
                    reportKey(ReportTargetKind.User, post.author.id) !in reported
            }.map { post -> post.withLikeOverride(likes).copy(bookmarkedByMe = post.id in saved) }
        }
    }

    private fun rawFeedRead(): Flow<List<PostRead>> = rawPostReads(feedQuery().limit(PAGE_SIZE.toLong()))

    private fun rawPosts(query: Query): Flow<List<Post>> =
        rawPostReads(query).map { list -> list.map { it.asModelPost() } }

    private fun rawPostReads(query: Query): Flow<List<PostRead>> = callbackFlow {
        val registration = query
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val documents = snapshot?.documents.orEmpty()
                launch {
                    // 피드도 블록의 모든 칸을 보이므로 블록 문서까지 읽는다(2026-11-05).
                    trySend(documents.mapNotNull { it.asPostRead(currentUserId, withBlocks = true) })
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observePost(postId: String): Flow<Post?> =
        observePostRead(postId).map { it?.asModelPost() }

    override fun observePostRead(postId: String): Flow<PostRead?> {
        ensureBlockedListener()
        ensureReportListener()
        ensureBookmarkListener()
        return combine(rawPostRead(postId), blockedIds, reportedKeys, likeOverride, savedIds) { read, blocked, reported, likes, saved ->
            read?.withOverrides(likes, bookmarked = postId in saved)?.takeUnless {
                it.author.id in blocked ||
                    reportKey(ReportTargetKind.Post, it.view.post.id.value) in reported ||
                    reportKey(ReportTargetKind.User, it.author.id) in reported
            }
        }
    }

    private fun rawPostRead(postId: String): Flow<PostRead?> = callbackFlow {
        val registration = db.collection("posts").document(postId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // 지워졌거나 볼 수 없는 글은 규칙이 거부한다. 화면에는 "없음"으로 보낸다.
                    trySend(null)
                    return@addSnapshotListener
                }
                val current = snapshot
                launch { trySend(current?.asPostRead(currentUserId, withBlocks = true)) }
            }
        awaitClose { registration.remove() }
    }

    override fun observeComments(postId: String): Flow<List<Comment>> {
        ensureBlockedListener()
        ensureReportListener()
        return combine(rawComments(postId), blockedIds, reportedKeys) { comments, blocked, reported ->
            comments.filter { comment ->
                comment.author.id !in blocked &&
                    reportKey(ReportTargetKind.Comment, comment.id) !in reported &&
                    reportKey(ReportTargetKind.User, comment.author.id) !in reported
            }
        }
    }

    private fun rawComments(postId: String): Flow<List<Comment>> = callbackFlow {
        val registration = db.collection("posts").document(postId).collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // 글이 지워졌거나 볼 수 없게 되면 댓글 읽기도 거부된다.
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val documents = snapshot?.documents.orEmpty()
                launch { trySend(documents.mapNotNull { it.asComment(postId, currentUserId) }) }
            }
        awaitClose { registration.remove() }
    }

    override fun observeProfile(userId: String): Flow<Profile?> {
        ensureBlockedListener()
        ensureReportListener()
        ensureBookmarkListener()
        return combine(rawProfile(userId), blockedIds, reportedKeys, likeOverride, savedIds) { profile, blocked, reported, likes, saved ->
            val reportedUser = userId != currentUserId && reportKey(ReportTargetKind.User, userId) in reported
            if (reportedUser || (userId != currentUserId && userId in blocked)) {
                null
            } else {
                profile?.copy(posts = profile.posts.map { it.withLikeOverride(likes).copy(bookmarkedByMe = it.id in saved) })
            }
        }
    }

    private fun rawProfile(userId: String): Flow<Profile?> = callbackFlow {
        var userLoaded = false
        var user: User? = null
        var posts = emptyList<Post>()
        var followerCount = 0
        var followingCount = 0
        var following = false
        var userReview = false
        var appealNote: String? = null

        fun emit() {
            if (!userLoaded) return
            val current = user
            val hiddenFromOthers = (current?.deleteRequestedAt != null || userReview) && userId != currentUserId
            trySend(
                if (current == null || hiddenFromOthers) {
                    null
                } else {
                    Profile(
                        user = current,
                        isMe = userId == currentUserId,
                        following = following,
                        followerCount = followerCount,
                        followingCount = followingCount,
                        posts = if (current.deleteRequestedAt != null) emptyList() else posts,
                        underReview = userReview && userId == currentUserId,
                        appealNote = if (userReview && userId == currentUserId) appealNote else null,
                    )
                },
            )
        }

        val userReg = db.collection("users").document(userId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            userLoaded = true
            user = snapshot?.toUser()
            userReview = snapshot?.getString("moderation") == "review"
            appealNote = snapshot?.getString("appeal")
            emit()
        }
        // 남의 프로필은 listable == true 조건이 있어야 규칙이 목록 쿼리를 허락한다.
        val postsQuery = db.collection("posts").whereEqualTo("authorId", userId)
            .let { if (userId == currentUserId) it else it.whereEqualTo("listable", true) }
            .orderBy("publishedAt", Query.Direction.DESCENDING)
        val postsReg = postsQuery
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val documents = snapshot?.documents.orEmpty()
                launch {
                    posts = documents
                        .mapNotNull { it.asPost(currentUserId) }
                        .sortedByDescending { it.createdAt }
                    emit()
                }
            }
        val followersReg = db.collection("follows").whereEqualTo("followeeId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                followerCount = snapshot?.size() ?: 0
                emit()
            }
        val followingReg = db.collection("follows").whereEqualTo("followerId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                followingCount = snapshot?.size() ?: 0
                emit()
            }
        val relationReg = db.collection("follows").document(followId(currentUserId, userId))
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                following = snapshot?.exists() == true
                emit()
            }
        awaitClose {
            userReg.remove()
            postsReg.remove()
            followersReg.remove()
            followingReg.remove()
            relationReg.remove()
        }
    }

    override fun observeBookmarks(): Flow<List<Post>> = combine(rawBookmarks(), likeOverride) { posts, likes ->
        posts.map { it.withLikeOverride(likes) }
    }

    private fun rawBookmarks(): Flow<List<Post>> = callbackFlow {
        val registration = db.collection("users").document(currentUserId)
            .collection("bookmarks")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val ids = snapshot?.documents?.map { it.id }.orEmpty()
                if (ids.isEmpty()) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                launch {
                    val posts = ids.mapNotNull { id ->
                        runCatching {
                            db.collection("posts").document(id).get().await().asPost(currentUserId)
                                ?.copy(bookmarkedByMe = true)
                        }.getOrNull()
                    }.sortedByDescending { it.createdAt }
                    trySend(posts)
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeFollowers(userId: String): Flow<List<FollowListEntry>> =
        observeFollowList(field = "followeeId", userId = userId, peerField = "followerId")

    override fun observeFollowing(userId: String): Flow<List<FollowListEntry>> =
        observeFollowList(field = "followerId", userId = userId, peerField = "followeeId")

    override fun observeHot(): Flow<List<HotItem>> {
        ensureBlockedListener()
        val raw = callbackFlow {
            val registration = db.collection("explore").document("hot")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }
                    trySend(hotItemsOf(snapshot?.get("items")))
                }
            awaitClose { registration.remove() }
        }
        return combine(raw, blockedIds) { items, blocked ->
            items.filter { it.authorId == currentUserId || it.authorId !in blocked }
        }
    }

    override fun observeCurators(): Flow<List<CuratorCard>> {
        ensureBlockedListener()
        val people = callbackFlow {
            val registration = db.collection("users").addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val cards = snapshot?.documents?.mapNotNull { doc ->
                    val user = doc.toUser() ?: return@mapNotNull null
                    user to (doc.getLong("followerCount")?.toInt() ?: 0)
                }.orEmpty()
                trySend(cards)
            }
            awaitClose { registration.remove() }
        }
        return combine(people, observeFollowingIds(), blockedIds) { listed, following, blocked ->
            listed.mapNotNull { (user, followers) ->
                if (user.deleteRequestedAt != null) return@mapNotNull null
                if (user.id != currentUserId && user.id in blocked) return@mapNotNull null
                CuratorCard(
                    user = user,
                    following = user.id in following,
                    followerCount = followers,
                )
            }
        }
    }

    override fun observeFollowingIds(): Flow<Set<String>> = callbackFlow {
        val registration = db.collection("follows").whereEqualTo("followerId", currentUserId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(
                    snapshot?.documents
                        ?.mapNotNull { it.getString("followeeId") }
                        .orEmpty()
                        .toSet(),
                )
            }
        awaitClose { registration.remove() }
    }

    private fun observeFollowList(
        field: String,
        userId: String,
        peerField: String,
    ): Flow<List<FollowListEntry>> {
        ensureBlockedListener()
        return combine(rawFollowList(field, userId, peerField), blockedIds) { entries, blocked ->
            entries.filter { it.user.id !in blocked }
        }
    }

    private fun rawFollowList(
        field: String,
        userId: String,
        peerField: String,
    ): Flow<List<FollowListEntry>> = callbackFlow {
        val registration = db.collection("follows").whereEqualTo(field, userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val peerIds = snapshot?.documents
                    ?.mapNotNull { it.getString(peerField) }
                    .orEmpty()
                    .distinct()
                if (peerIds.isEmpty()) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                launch {
                    val entries = peerIds.mapNotNull { peerId ->
                        val user = runCatching {
                            db.collection("users").document(peerId).get().await().toUser()
                        }.getOrNull() ?: return@mapNotNull null
                        val following = if (peerId == currentUserId) {
                            false
                        } else {
                            runCatching {
                                db.collection("follows").document(followId(currentUserId, peerId)).get().await().exists()
                            }.getOrDefault(false)
                        }
                        FollowListEntry(user = user, following = following)
                    }
                    trySend(entries)
                }
            }
        awaitClose { registration.remove() }
    }

    override suspend fun publishNote(draft: NoteDraft) {
        error("글 발행은 publishPost 호출형으로만 합니다.")
    }

    override suspend fun deletePost(postId: String) {
        val callable = functions ?: return
        callable.getHttpsCallable("deletePost").call(
            mapOf("postId" to postId, "preview" to false),
        ).await()
        invalidateFeed()
    }

    override suspend fun toggleLike(postId: String) {
        val likeRef = db.collection("posts").document(postId)
            .collection("likes").document(currentUserId)
        val liked = likeOverride.value[postId] ?: likeRef.get().await().exists()
        likeOverride.update { it + (postId to !liked) }
        try {
            if (liked) {
                likeRef.delete().await()
            } else {
                likeRef.set(
                    mapOf(
                        "uid" to currentUserId,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
        } catch (error: Exception) {
            likeOverride.update { it + (postId to liked) }
            throw error
        }
    }

    override suspend fun toggleBookmark(postId: String) {
        val ref = db.collection("users").document(currentUserId)
            .collection("bookmarks").document(postId)
        val saved = ref.get().await().exists()
        // 화면은 바로 바뀌고, 서버가 거절하면 되돌린다.
        bookmarkOverride.update { it + (postId to !saved) }
        try {
            if (saved) {
                ref.delete().await()
                return
            }
            val authorId = db.collection("posts").document(postId).get().await().getString("authorId")
                ?: error("post_missing")
            ref.set(
                mapOf(
                    "postId" to postId,
                    "postAuthorId" to authorId,
                    "savedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        } catch (error: Exception) {
            bookmarkOverride.update { it + (postId to saved) }
            throw error
        }
    }

    override suspend fun addComment(postId: String, body: String) {
        val trimmed = body.trim().take(500)
        if (trimmed.isEmpty()) return
        db.collection("posts").document(postId).collection("comments").document().set(
            mapOf(
                "authorId" to currentUserId,
                "body" to trimmed,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    override fun observeBlocked(): Flow<List<User>> = callbackFlow {
        ensureBlockedListener()
        val registration = db.collection("blockings").whereEqualTo("blockerId", currentUserId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val ids = snapshot?.documents?.mapNotNull { it.getString("blockedId") }.orEmpty()
                launch {
                    val users = ids.mapNotNull { id ->
                        runCatching { db.collection("users").document(id).get().await().toUser() }.getOrNull()
                    }
                    trySend(users)
                }
            }
        awaitClose { registration.remove() }
    }

    override suspend fun block(userId: String) {
        if (userId == currentUserId) return
        // 차단은 blockUser 함수만 한다(api.md). 상대가 나를 팔로우한 문서는 앱이 지울 수 없다.
        val callable = functions ?: return
        callable.getHttpsCallable("blockUser").call(mapOf("userId" to userId)).await()
    }

    override fun observeNotifications(): Flow<List<AppNotification>> {
        ensureBlockedListener()
        val raw = callbackFlow {
            val registration = db.collection("users").document(currentUserId)
                .collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }
                    val documents = snapshot?.documents.orEmpty()
                    launch {
                        val actorIds = documents
                            .flatMap { it.stringList("actorIds") }
                            .distinct()
                        val names = actorIds.associateWith { id ->
                            runCatching {
                                val user = db.collection("users").document(id).get().await()
                                user.getString("displayName") ?: user.getString("name")
                            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "누군가"
                        }
                        trySend(documents.mapNotNull { it.toNotification(currentUserId, names) })
                    }
                }
            awaitClose { registration.remove() }
        }
        return combine(raw, blockedIds) { items, blocked ->
            items.mapNotNull { (actors, notice) ->
                if (actors.isNotEmpty() && actors.all { it in blocked }) null else notice
            }
        }
    }

    override suspend fun report(
        kind: ReportTargetKind,
        targetId: String,
        reason: ReportReason,
        note: String,
        postId: String?,
    ): ReportResult {
        val trimmed = note.trim().take(500)
        if (reason == ReportReason.Other && trimmed.isBlank()) return ReportResult.Err("note_required")
        val wireId = reportTargetId(kind, targetId, postId) ?: return ReportResult.Err("missing")
        if (kind == ReportTargetKind.Post) {
            val post = runCatching { db.collection("posts").document(targetId).get().await() }.getOrNull()
            if (post == null || !post.exists()) return ReportResult.Err("missing")
            if (post.getString("visibility").equals("private", ignoreCase = true)) return ReportResult.Err("private")
        }
        val ownerId = runCatching { reportOwner(kind, targetId, postId) }.getOrNull()
            ?: return ReportResult.Err("missing")
        if (ownerId == currentUserId) return ReportResult.Err("self")
        val payload = mutableMapOf<String, Any>(
            "reporterId" to currentUserId,
            "target" to mapOf(
                "kind" to kind.name.lowercase(),
                "id" to wireId,
                "ownerId" to ownerId,
            ),
            "reason" to reason.name.lowercase(),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        if (trimmed.isNotEmpty()) payload["note"] = trimmed
        val ref = db.collection("reports").document("${currentUserId}_${kind.name.lowercase()}_$targetId")
        return runCatching {
            ref.set(payload).await()
            reportedKeys.value = reportedKeys.value + reportKey(kind, targetId)
            ReportResult.Ok
        }.getOrElse { error ->
            val denied = error is FirebaseFirestoreException &&
                error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            ReportResult.Err(if (denied) "already_reported" else "report_failed")
        }
    }

    override suspend fun appeal(
        kind: ReportTargetKind,
        targetId: String,
        text: String,
        postId: String?,
    ): ReportResult {
        val trimmed = text.trim().take(200)
        if (trimmed.isBlank()) return ReportResult.Err("note_required")
        val wireId = reportTargetId(kind, targetId, postId) ?: return ReportResult.Err("missing")
        val callable = functions ?: return ReportResult.Err("appeal_failed")
        return runCatching {
            callable.getHttpsCallable("appealReport").call(
                mapOf(
                    "kind" to kind.name.lowercase(),
                    "targetId" to wireId,
                    "text" to trimmed,
                ),
            ).await()
            ReportResult.Ok
        }.getOrElse { ReportResult.Err("appeal_failed") }
    }

    private suspend fun reportOwner(kind: ReportTargetKind, targetId: String, postId: String?): String? =
        when (kind) {
            ReportTargetKind.Post -> {
                val post = db.collection("posts").document(targetId).get().await()
                if (!post.exists() || post.getString("visibility").equals("private", ignoreCase = true)) return null
                post.getString("authorId")
            }
            ReportTargetKind.User -> {
                val user = db.collection("users").document(targetId).get().await()
                if (user.exists()) targetId else null
            }
            ReportTargetKind.Comment -> {
                val parent = postId ?: return null
                val comment = db.collection("posts").document(parent).collection("comments").document(targetId).get().await()
                val post = db.collection("posts").document(parent).get().await()
                if (post.getString("visibility").equals("private", ignoreCase = true)) return null
                comment.getString("authorId")
            }
            // 블록의 주인은 그 블록을 넣은 글의 작성자와 다를 수 있다.
            ReportTargetKind.Block -> db.collection("blocks").document(targetId).get().await().getString("ownerId")
        }

    override suspend fun markNotificationRead(id: String) {
        db.collection("users").document(currentUserId)
            .collection("notifications").document(id)
            .update("read", true)
            .await()
    }

    override suspend fun unblock(userId: String) {
        val callable = functions ?: return
        callable.getHttpsCallable("unblockUser").call(mapOf("userId" to userId)).await()
    }

    override suspend fun toggleFollow(userId: String) {
        if (userId == currentUserId || userId in blockedIds.value) return
        val ref = db.collection("follows").document(followId(currentUserId, userId))
        val snapshot = ref.get().await()
        if (snapshot.exists()) {
            ref.delete().await()
        } else {
            ref.set(
                mapOf(
                    "followerId" to currentUserId,
                    "followeeId" to userId,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }
    }

    /**
     * 규칙상 reports는 앱이 읽을 수 없다(신고자 보호). 내가 신고한 대상은 신고할 때
     * reportedKeys에 더한 것만 이 실행 동안 가린다.
     */
    private fun ensureReportListener() = Unit

    private fun ensureBlockedListener() {
        synchronized(blockedLock) {
            if (blockedListening) return
            blockedListening = true
        }
        // 규칙상 차단 문서는 차단한 사람만 읽는다. 나를 차단한 사람은 알 수 없으므로
        // 그쪽 글은 피드·검색에서 서버가 거른다(architecture.md "보안 규칙 요점").
        db.collection("blockings").whereEqualTo("blockerId", currentUserId)
            .addSnapshotListener { snapshot, _ ->
                blockedIds.value = snapshot?.documents?.mapNotNull { it.getString("blockedId") }?.toSet().orEmpty()
            }
    }

    private fun Post.withLikeOverride(override: Map<String, Boolean>): Post {
        val liked = override[id] ?: return this
        if (liked == likedByMe) return this
        val count = if (liked) likeCount + 1 else (likeCount - 1).coerceAtLeast(0)
        return copy(likedByMe = liked, likeCount = count)
    }

    private fun invalidateFeed() {
        val current = feedSources.toList()
        feedSources.clear()
        current.forEach { it.invalidate() }
    }

    private companion object {
        const val PAGE_SIZE = 20
        /** 검색 엔진 전까지 검색이 훑는 공개 글 수. */
        const val SEARCH_CORPUS = 200
        const val FEED_WINDOW_MS = 14L * 24 * 60 * 60 * 1000
    }
}

private class PostPagingSource(
    private val query: Query,
    private val me: String,
) : PagingSource<DocumentSnapshot, Post>() {
    override fun getRefreshKey(state: PagingState<DocumentSnapshot, Post>): DocumentSnapshot? = null

    override suspend fun load(params: LoadParams<DocumentSnapshot>): LoadResult<DocumentSnapshot, Post> {
        return try {
            var page = query.limit(params.loadSize.toLong())
            val cursor = params.key
            if (cursor != null) page = page.startAfter(cursor)
            val snapshot = page.get().await()
            val documents = snapshot.documents
            LoadResult.Page(
                data = documents.mapNotNull { it.asPost(me, withBlocks = true) },
                prevKey = null,
                nextKey = if (documents.size < params.loadSize) null else documents.lastOrNull(),
            )
        } catch (error: Exception) {
            LoadResult.Error(error)
        }
    }
}

private fun hotItemsOf(raw: Any?): List<HotItem> {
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

private fun DocumentSnapshot.toUser(): User? {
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

/** 글 문서 → [PostRead]. 목록·피드는 [asPost]로 model에 투영한다. */
private suspend fun DocumentSnapshot.asPost(me: String, withBlocks: Boolean = false): Post? =
    asPostRead(me, withBlocks)?.asModelPost()

/**
 * 글 문서 → [PostRead](domain [PostView] + 작성자·블록).
 * [withBlocks]면(글 상세) 장의 블록마다 `blocks/{id}`를 읽어 모든 칸을 채운다.
 * 아니면(목록) 글 문서의 요약(keyword·title)만 쓴다. db.md: 글 상세는 블록 문서를 직접 읽는다.
 */
private suspend fun DocumentSnapshot.asPostRead(me: String, withBlocks: Boolean = false): PostRead? {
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

private fun PostRead.withOverrides(likes: Map<String, Boolean>, bookmarked: Boolean): PostRead {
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
private suspend fun DocumentSnapshot.withOwnerHandles(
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
private suspend fun DocumentSnapshot.readFrames(fetchBlocks: Boolean): Pair<List<Frame>, List<PostBlockRef>> {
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

private fun DocumentSnapshot.toDomainBlock() = blockFromWire(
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

private suspend fun DocumentSnapshot.asComment(postId: String, me: String): Comment? {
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

private fun DocumentSnapshot.instant(field: String): Instant {
    getTimestamp(field)?.let { return it.toDate().toInstant() }
    val millis = getLong(field) ?: return Instant.EPOCH
    return Instant.ofEpochMilli(millis)
}

private fun DocumentSnapshot.stringList(field: String): List<String> =
    (get(field) as? List<*>)?.mapNotNull { it as? String }.orEmpty()

private fun DocumentSnapshot.toNotification(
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

private fun notificationCopy(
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

private fun followId(followerId: String, followeeId: String) = "${followerId}_$followeeId"

private fun reportKey(kind: ReportTargetKind, id: String) = "${kind.name}_$id"

/** 규칙이 받는 target.id. 댓글은 `postId/commentId`. 문서 id에는 슬래시를 넣지 않는다. */
private fun reportTargetId(kind: ReportTargetKind, targetId: String, postId: String?): String? =
    if (kind == ReportTargetKind.Comment) {
        val parent = postId?.takeIf { it.isNotBlank() } ?: return null
        "$parent/$targetId"
    } else {
        targetId
    }
