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

class FirestoreSocialRepository(
    private val db: FirebaseFirestore,
    override val currentUserId: String,
    private val functions: FirebaseFunctions? = null,
) : SocialRepository {
    private val safety = FirestoreSocialSafety(db, currentUserId, functions)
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

    /**
     * 피드 후보. db.md "쿼리와 복합 인덱스": listable == true, 최근 14일, publishedAt 내림차순.
     * 규칙이 목록 쿼리를 허락하려면 조건에 listable == true가 있어야 한다.
     */
    private fun feedQuery(): Query = db.collection("posts")
        .whereEqualTo("listable", true)
        .whereGreaterThanOrEqualTo("publishedAt", Timestamp(Date(System.currentTimeMillis() - FEED_WINDOW_MS)))
        .orderBy("publishedAt", Query.Direction.DESCENDING)

    override fun observeFeedRead(): Flow<List<PostRead>> {
        safety.ensureBlockedListener()
        safety.ensureReportListener()
        ensureBookmarkListener()
        return combine(rawFeedRead(), safety.blockedIds, safety.reportedKeys, likeOverride, savedIds) { reads, blocked, reported, likes, saved ->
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

    override fun observeSearchCorpusRead(): Flow<List<PostRead>> {
        safety.ensureBlockedListener()
        safety.ensureReportListener()
        ensureBookmarkListener()
        // 기간 제한 없이 공개 글 최근 SEARCH_CORPUS개. 블록 칸까지 읽어 #키·칸 조건 검색이 된다.
        val query = db.collection("posts")
            .whereEqualTo("listable", true)
            .orderBy("publishedAt", Query.Direction.DESCENDING)
            .limit(SEARCH_CORPUS.toLong())
        return combine(rawPostReads(query), safety.blockedIds, safety.reportedKeys, likeOverride, savedIds) { reads, blocked, reported, likes, saved ->
            reads.filter { read ->
                read.author.id !in blocked &&
                    reportKey(ReportTargetKind.Post, read.view.post.id.value) !in reported &&
                    reportKey(ReportTargetKind.User, read.author.id) !in reported
            }.map { read ->
                read.withOverrides(likes, bookmarked = read.view.post.id.value in saved)
            }
        }
    }

    private fun rawFeedRead(): Flow<List<PostRead>> = rawPostReads(feedQuery().limit(PAGE_SIZE.toLong()))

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

    override fun observePostRead(postId: String): Flow<PostRead?> {
        safety.ensureBlockedListener()
        safety.ensureReportListener()
        ensureBookmarkListener()
        return combine(rawPostRead(postId), safety.blockedIds, safety.reportedKeys, likeOverride, savedIds) { read, blocked, reported, likes, saved ->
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
        safety.ensureBlockedListener()
        safety.ensureReportListener()
        return combine(rawComments(postId), safety.blockedIds, safety.reportedKeys) { comments, blocked, reported ->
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

    override fun observeProfileRead(userId: String): Flow<ProfileRead?> {
        safety.ensureBlockedListener()
        safety.ensureReportListener()
        ensureBookmarkListener()
        return combine(rawProfileRead(userId), safety.blockedIds, safety.reportedKeys, likeOverride, savedIds) { profile, blocked, reported, likes, saved ->
            val reportedUser = userId != currentUserId && reportKey(ReportTargetKind.User, userId) in reported
            if (reportedUser || (userId != currentUserId && userId in blocked)) {
                null
            } else {
                profile?.copy(
                    posts = profile.posts.map { read ->
                        read.withOverrides(likes, bookmarked = read.view.post.id.value in saved)
                    },
                )
            }
        }
    }

    private fun rawProfileRead(userId: String): Flow<ProfileRead?> = callbackFlow {
        var userLoaded = false
        var user: User? = null
        var posts = emptyList<PostRead>()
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
                    ProfileRead(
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
                        .mapNotNull { it.asPostRead(currentUserId, withBlocks = true) }
                        .sortedByDescending { it.view.post.publishedAt }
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

    override fun observeBookmarksRead(): Flow<List<PostRead>> = combine(rawBookmarksRead(), likeOverride) { reads, likes ->
        reads.map { read ->
            read.withOverrides(likes, bookmarked = true)
        }
    }

    private fun rawBookmarksRead(): Flow<List<PostRead>> = callbackFlow {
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
                    val reads = ids.mapNotNull { id ->
                        runCatching {
                            db.collection("posts").document(id).get().await()
                                .asPostRead(currentUserId)
                                ?.let { read ->
                                    read.copy(view = read.view.copy(bookmarkedByMe = true))
                                }
                        }.getOrNull()
                    }.sortedByDescending { it.view.post.publishedAt }
                    trySend(reads)
                }
            }
        awaitClose { registration.remove() }
    }

    override fun observeFollowers(userId: String): Flow<List<FollowListEntry>> =
        observeFollowList(field = "followeeId", userId = userId, peerField = "followerId")

    override fun observeFollowing(userId: String): Flow<List<FollowListEntry>> =
        observeFollowList(field = "followerId", userId = userId, peerField = "followeeId")

    override fun observeHot(): Flow<List<HotItem>> {
        safety.ensureBlockedListener()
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
        return combine(raw, safety.blockedIds) { items, blocked ->
            items.filter { it.authorId == currentUserId || it.authorId !in blocked }
        }
    }

    override fun observeCurators(): Flow<List<CuratorCard>> {
        safety.ensureBlockedListener()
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
        return combine(people, observeFollowingIds(), safety.blockedIds) { listed, following, blocked ->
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
        safety.ensureBlockedListener()
        return combine(rawFollowList(field, userId, peerField), safety.blockedIds) { entries, blocked ->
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

    override fun observeBlocked(): Flow<List<User>> = safety.observeBlocked()
    override suspend fun block(userId: String) = safety.block(userId)
    override fun observeNotifications(): Flow<List<AppNotification>> = safety.observeNotifications()
    override suspend fun report(
        kind: ReportTargetKind,
        targetId: String,
        reason: ReportReason,
        note: String,
        postId: String?,
    ): ReportResult = safety.report(kind, targetId, reason, note, postId)
    override suspend fun appeal(
        kind: ReportTargetKind,
        targetId: String,
        text: String,
        postId: String?,
    ): ReportResult = safety.appeal(kind, targetId, text, postId)
    override suspend fun markNotificationRead(id: String) = safety.markNotificationRead(id)
    override suspend fun unblock(userId: String) = safety.unblock(userId)
    override suspend fun toggleFollow(userId: String) = safety.toggleFollow(userId)

    private companion object {
        const val PAGE_SIZE = 20
        /** 검색 엔진 전까지 검색이 훑는 공개 글 수. */
        const val SEARCH_CORPUS = 200
        const val FEED_WINDOW_MS = 14L * 24 * 60 * 60 * 1000
    }
}

