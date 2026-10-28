package com.arch.sns.core.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.Profile
import com.arch.sns.core.model.Visibility
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SocialRepositoryImpl(
    private val store: SocialStore,
) : SocialRepository {
    override val currentUserId: String = store.currentUserId

    private val feedSources = CopyOnWriteArrayList<PagingSource<Int, Post>>()

    override fun feed(): Flow<PagingData<Post>> = Pager(
        config = PagingConfig(pageSize = PAGE_SIZE, initialLoadSize = PAGE_SIZE, enablePlaceholders = false),
    ) {
        SnapshotPagingSource(loadPosts = { postsNow() }).also(feedSources::add)
    }.flow

    override fun observeFeed(): Flow<List<Post>> =
        store.snapshot().map { snapshot ->
            snapshot.posts
                .sortedByDescending { it.createdAt }
                .mapNotNull(snapshot::toPost)
        }

    override fun search(tags: List<String>): Flow<List<Post>> =
        observeFeed().map { posts ->
            if (tags.isEmpty()) {
                emptyList()
            } else {
                posts.filter { post ->
                    post.visibility == Visibility.Public &&
                        tags.all { tag ->
                            post.tags.any { it.equals(tag, ignoreCase = true) } ||
                                post.blocks.any { block ->
                                    block.keyword.equals(tag, ignoreCase = true) ||
                                        block.fields.any { field ->
                                            field.form.key.equals(tag, ignoreCase = true) ||
                                                field.value.contains(tag, ignoreCase = true)
                                        }
                                }
                        }
                }
            }
        }

    override fun observePost(postId: String): Flow<Post?> =
        store.snapshot().map { snapshot ->
            snapshot.posts.firstOrNull { it.id == postId }?.let(snapshot::toPost)
        }

    override fun observeComments(postId: String): Flow<List<Comment>> =
        store.snapshot().map { snapshot ->
            snapshot.comments
                .filter { it.postId == postId }
                .sortedBy { it.createdAt }
                .mapNotNull(snapshot::toComment)
        }

    override fun observeProfile(userId: String): Flow<Profile?> =
        store.snapshot().map { snapshot -> snapshot.toProfile(userId) }

    override suspend fun publishPost(body: String, tags: List<String>) {
        edit { snapshot ->
            snapshot.copy(
                posts = snapshot.posts + StoredPost(
                    id = UUID.randomUUID().toString(),
                    authorId = snapshot.currentUserId,
                    body = body,
                    createdAt = Instant.now(),
                    tags = tags,
                ),
            )
        }
    }

    override suspend fun publishNote(draft: NoteDraft) {
        edit { snapshot ->
            val known = snapshot.posts.flatMap { it.blocks }.associateBy { it.id }
            val promoted = mutableSetOf<String>()
            val blocks = mutableListOf<NoteBlock>()
            val frames = draft.frames.map { frame ->
                when (frame) {
                    is DraftFrame.Photo -> NoteFrame(id = frame.id, photoKey = frame.photoKey)
                    is DraftFrame.Block -> {
                        val blockId = if (frame.linked) frame.id else UUID.randomUUID().toString()
                        val existing = known[blockId]
                        val visibility = if (draft.visibility == Visibility.Public) {
                            if (existing?.visibility == Visibility.Private) promoted += blockId
                            Visibility.Public
                        } else {
                            existing?.visibility ?: Visibility.Private
                        }
                        if (blocks.none { it.id == blockId }) {
                            blocks += NoteBlock(
                                id = blockId,
                                keyword = frame.keyword,
                                fields = frame.fields,
                                visibility = visibility,
                            )
                        }
                        NoteFrame(id = frame.id, blockId = blockId)
                    }
                }
            }
            val posts = snapshot.posts.map { post ->
                if (post.blocks.none { it.id in promoted }) {
                    post
                } else {
                    post.copy(
                        blocks = post.blocks.map { block ->
                            if (block.id in promoted) block.copy(visibility = Visibility.Public) else block
                        },
                    )
                }
            }
            snapshot.copy(
                posts = posts + StoredPost(
                    id = UUID.randomUUID().toString(),
                    authorId = snapshot.currentUserId,
                    body = draft.body,
                    createdAt = Instant.now(),
                    tags = blocks.map { it.keyword }.distinct(),
                    title = draft.title,
                    visibility = draft.visibility,
                    blocks = blocks.toList(),
                    frames = frames,
                ),
            )
        }
    }

    override suspend fun toggleLike(postId: String) {
        edit { snapshot ->
            if (snapshot.posts.none { it.id == postId }) {
                snapshot
            } else {
                val key = snapshot.currentUserId to postId
                snapshot.copy(
                    likes = if (key in snapshot.likes) snapshot.likes - key else snapshot.likes + key,
                )
            }
        }
    }

    override suspend fun addComment(postId: String, body: String) {
        edit { snapshot ->
            if (snapshot.posts.none { it.id == postId }) {
                snapshot
            } else {
                snapshot.copy(
                    comments = snapshot.comments + StoredComment(
                        id = UUID.randomUUID().toString(),
                        postId = postId,
                        authorId = snapshot.currentUserId,
                        body = body,
                        createdAt = Instant.now(),
                    ),
                )
            }
        }
    }

    override suspend fun toggleFollow(userId: String) {
        edit { snapshot ->
            if (userId == snapshot.currentUserId || userId !in snapshot.users) {
                snapshot
            } else {
                val key = snapshot.currentUserId to userId
                snapshot.copy(
                    follows = if (key in snapshot.follows) snapshot.follows - key else snapshot.follows + key,
                )
            }
        }
    }

    private suspend fun edit(transform: (SocialSnapshot) -> SocialSnapshot) {
        store.update(transform)
        invalidateFeed()
    }

    private fun postsNow(): List<Post> {
        val snapshot = store.current()
        return snapshot.posts
            .filter { it.visibility == Visibility.Public }
            .sortedWith(compareByDescending<StoredPost> { it.rank }.thenByDescending { it.createdAt })
            .mapNotNull(snapshot::toPost)
    }

    private fun invalidateFeed() {
        val current = feedSources.toList()
        feedSources.clear()
        current.forEach { it.invalidate() }
    }

    private companion object {
        const val PAGE_SIZE = 2
    }
}

private fun SocialSnapshot.toPost(stored: StoredPost): Post? {
    val author = users[stored.authorId] ?: return null
    return Post(
        id = stored.id,
        author = author,
        body = stored.body,
        createdAt = stored.createdAt,
        likeCount = likes.count { it.second == stored.id },
        likedByMe = (currentUserId to stored.id) in likes,
        commentCount = comments.count { it.postId == stored.id },
        tags = stored.tags,
        title = stored.title,
        visibility = stored.visibility,
        rank = stored.rank,
        blocks = stored.blocks,
        frames = stored.frames,
    )
}

private fun SocialSnapshot.toComment(stored: StoredComment): Comment? {
    val author = users[stored.authorId] ?: return null
    return Comment(
        id = stored.id,
        postId = stored.postId,
        author = author,
        body = stored.body,
        createdAt = stored.createdAt,
    )
}

private class SnapshotPagingSource(
    private val loadPosts: () -> List<Post>,
) : PagingSource<Int, Post>() {
    override fun getRefreshKey(state: PagingState<Int, Post>): Int? {
        val anchor = state.anchorPosition ?: return null
        val page = state.closestPageToPosition(anchor) ?: return null
        return page.prevKey?.plus(1) ?: page.nextKey?.minus(1)
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Post> {
        val page = params.key ?: 0
        val posts = loadPosts()
        val from = page * params.loadSize
        val slice = posts.drop(from).take(params.loadSize)
        return LoadResult.Page(
            data = slice,
            prevKey = if (page == 0) null else page - 1,
            nextKey = if (from + slice.size >= posts.size) null else page + 1,
        )
    }
}

private fun SocialSnapshot.toProfile(userId: String): Profile? {
    val user = users[userId] ?: return null
    val authored = posts.filter { it.authorId == userId }
    val visible = if (userId == currentUserId) {
        authored
    } else {
        authored.filter { it.visibility == Visibility.Public }
    }
    return Profile(
        user = user,
        isMe = userId == currentUserId,
        following = (currentUserId to userId) in follows,
        followerCount = follows.count { it.second == userId },
        followingCount = follows.count { it.first == userId },
        posts = visible.sortedByDescending { it.createdAt }.mapNotNull(::toPost),
        postCount = authored.size,
    )
}
