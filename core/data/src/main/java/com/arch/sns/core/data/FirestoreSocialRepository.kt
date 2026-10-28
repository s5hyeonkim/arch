package com.arch.sns.core.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.Profile
import com.arch.sns.core.model.User
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirestoreSocialRepository(
    private val db: FirebaseFirestore,
    override val currentUserId: String,
) : SocialRepository {
    private val feedSources = CopyOnWriteArrayList<PagingSource<DocumentSnapshot, Post>>()

    override fun feed(): Flow<PagingData<Post>> = Pager(
        config = PagingConfig(pageSize = PAGE_SIZE, initialLoadSize = PAGE_SIZE, enablePlaceholders = false),
    ) {
        PostPagingSource(
            query = db.collection("posts").orderBy("createdAt", Query.Direction.DESCENDING),
            me = currentUserId,
        ).also(feedSources::add)
    }.flow

    override fun observeFeed(): Flow<List<Post>> = callbackFlow {
        val registration = db.collection("posts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(PAGE_SIZE.toLong())
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.documents?.mapNotNull { it.toPost(currentUserId) }.orEmpty())
            }
        awaitClose { registration.remove() }
    }

    override fun search(tags: List<String>): Flow<List<Post>> = callbackFlow {
        if (tags.isEmpty()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val registration = db.collection("posts")
            .whereArrayContains("tags", tags.first())
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val posts = snapshot?.documents
                    ?.mapNotNull { it.toPost(currentUserId) }
                    ?.filter { post ->
                        tags.all { tag -> post.tags.any { it.equals(tag, ignoreCase = true) } }
                    }
                    ?.sortedByDescending { it.createdAt }
                    .orEmpty()
                trySend(posts)
            }
        awaitClose { registration.remove() }
    }

    override fun observePost(postId: String): Flow<Post?> = callbackFlow {
        val registration = db.collection("posts").document(postId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toPost(currentUserId))
            }
        awaitClose { registration.remove() }
    }

    override fun observeComments(postId: String): Flow<List<Comment>> = callbackFlow {
        val registration = db.collection("posts").document(postId).collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.documents?.mapNotNull { it.toComment(postId) }.orEmpty())
            }
        awaitClose { registration.remove() }
    }

    override fun observeProfile(userId: String): Flow<Profile?> = callbackFlow {
        var userLoaded = false
        var user: User? = null
        var posts = emptyList<Post>()
        var followerCount = 0
        var followingCount = 0
        var following = false

        fun emit() {
            if (!userLoaded) return
            val current = user
            trySend(
                if (current == null) {
                    null
                } else {
                    Profile(
                        user = current,
                        isMe = userId == currentUserId,
                        following = following,
                        followerCount = followerCount,
                        followingCount = followingCount,
                        posts = posts,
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
            emit()
        }
        val postsReg = db.collection("posts").whereEqualTo("authorId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                posts = snapshot?.documents
                    ?.mapNotNull { it.toPost(currentUserId) }
                    ?.sortedByDescending { it.createdAt }
                    .orEmpty()
                emit()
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

    override suspend fun publishPost(body: String, tags: List<String>) {
        val author = ensureMe()
        val id = UUID.randomUUID().toString()
        db.collection("posts").document(id).set(
            mapOf(
                "authorId" to author.id,
                "authorHandle" to author.handle,
                "authorName" to author.displayName,
                "authorBio" to author.bio,
                "body" to body,
                "createdAt" to System.currentTimeMillis(),
                "tags" to tags,
                "likeCount" to 0,
                "commentCount" to 0,
                "likedBy" to emptyList<String>(),
            ),
        ).await()
        invalidateFeed()
    }

    override suspend fun publishNote(draft: NoteDraft) {
        val keywords = draft.frames.mapNotNull { frame ->
            (frame as? DraftFrame.Block)?.keyword
        }.distinct()
        publishPost(draft.body.ifBlank { draft.title }, keywords)
    }

    override suspend fun toggleLike(postId: String) {
        val ref = db.collection("posts").document(postId)
        db.runTransaction { transaction ->
            val snapshot = transaction.get(ref)
            if (!snapshot.exists()) return@runTransaction
            val likedBy = snapshot.stringList("likedBy").toMutableList()
            if (currentUserId in likedBy) likedBy.remove(currentUserId) else likedBy.add(currentUserId)
            transaction.update(ref, mapOf("likedBy" to likedBy, "likeCount" to likedBy.size))
        }.await()
        invalidateFeed()
    }

    override suspend fun addComment(postId: String, body: String) {
        val author = ensureMe()
        val postRef = db.collection("posts").document(postId)
        val commentRef = postRef.collection("comments").document()
        db.runTransaction { transaction ->
            val snapshot = transaction.get(postRef)
            if (!snapshot.exists()) return@runTransaction
            val count = snapshot.getLong("commentCount") ?: 0L
            transaction.set(
                commentRef,
                mapOf(
                    "authorId" to author.id,
                    "authorHandle" to author.handle,
                    "authorName" to author.displayName,
                    "authorBio" to author.bio,
                    "body" to body,
                    "createdAt" to System.currentTimeMillis(),
                ),
            )
            transaction.update(postRef, mapOf("commentCount" to count + 1))
        }.await()
        invalidateFeed()
    }

    override suspend fun toggleFollow(userId: String) {
        if (userId == currentUserId) return
        val ref = db.collection("follows").document(followId(currentUserId, userId))
        val snapshot = ref.get().await()
        if (snapshot.exists()) {
            ref.delete().await()
        } else {
            ref.set(mapOf("followerId" to currentUserId, "followeeId" to userId)).await()
        }
    }

    private suspend fun ensureMe(): User {
        val ref = db.collection("users").document(currentUserId)
        val snapshot = ref.get().await()
        snapshot.toUser()?.let { return it }
        val created = if (currentUserId == SampleSocial.ME) {
            User(currentUserId, "sohyeon", "소현", "만들고 있는 것들을 적어요.")
        } else {
            User(currentUserId, currentUserId, currentUserId, "")
        }
        ref.set(
            mapOf(
                "handle" to created.handle,
                "displayName" to created.displayName,
                "bio" to created.bio,
            ),
        ).await()
        return created
    }

    private fun invalidateFeed() {
        val current = feedSources.toList()
        feedSources.clear()
        current.forEach { it.invalidate() }
    }

    private companion object {
        const val PAGE_SIZE = 20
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
                data = documents.mapNotNull { it.toPost(me) },
                prevKey = null,
                nextKey = if (documents.size < params.loadSize) null else documents.lastOrNull(),
            )
        } catch (error: Exception) {
            LoadResult.Error(error)
        }
    }
}

private fun DocumentSnapshot.toUser(): User? {
    if (!exists()) return null
    return User(
        id = id,
        handle = getString("handle").orEmpty(),
        displayName = getString("displayName").orEmpty(),
        bio = getString("bio").orEmpty(),
    )
}

private fun DocumentSnapshot.toPost(me: String): Post? {
    if (!exists()) return null
    val authorId = getString("authorId") ?: return null
    val likedBy = stringList("likedBy")
    return Post(
        id = id,
        author = User(
            id = authorId,
            handle = getString("authorHandle").orEmpty(),
            displayName = getString("authorName").orEmpty(),
            bio = getString("authorBio").orEmpty(),
        ),
        body = getString("body").orEmpty(),
        createdAt = Instant.ofEpochMilli(getLong("createdAt") ?: 0L),
        likeCount = (getLong("likeCount") ?: likedBy.size.toLong()).toInt(),
        likedByMe = me in likedBy,
        commentCount = (getLong("commentCount") ?: 0L).toInt(),
        tags = stringList("tags"),
    )
}

private fun DocumentSnapshot.toComment(postId: String): Comment? {
    if (!exists()) return null
    val authorId = getString("authorId") ?: return null
    return Comment(
        id = id,
        postId = postId,
        author = User(
            id = authorId,
            handle = getString("authorHandle").orEmpty(),
            displayName = getString("authorName").orEmpty(),
            bio = getString("authorBio").orEmpty(),
        ),
        body = getString("body").orEmpty(),
        createdAt = Instant.ofEpochMilli(getLong("createdAt") ?: 0L),
    )
}

private fun DocumentSnapshot.stringList(field: String): List<String> =
    (get(field) as? List<*>)?.mapNotNull { it as? String }.orEmpty()

private fun followId(followerId: String, followeeId: String) = "${followerId}_$followeeId"
