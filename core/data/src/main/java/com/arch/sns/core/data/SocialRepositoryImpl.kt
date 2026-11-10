package com.arch.sns.core.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.CuratorCard
import com.arch.sns.core.model.HotItem
import com.arch.sns.core.model.hotItems
import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.FollowListEntry
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.Profile
import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.model.User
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

    override fun observeBookmarks(): Flow<List<Post>> =
        store.snapshot().map { snapshot ->
            val ids = snapshot.bookmarks
                .filter { it.first == snapshot.currentUserId }
                .map { it.second }
                .toSet()
            snapshot.posts
                .filter { it.id in ids }
                .sortedByDescending { it.createdAt }
                .mapNotNull(snapshot::toPost)
        }

    override fun observeFollowers(userId: String): Flow<List<FollowListEntry>> =
        store.snapshot().map { snapshot ->
            snapshot.follows
                .filter { it.second == userId }
                .mapNotNull { (followerId, _) -> snapshot.toFollowEntry(followerId) }
        }

    override fun observeFollowing(userId: String): Flow<List<FollowListEntry>> =
        store.snapshot().map { snapshot ->
            snapshot.follows
                .filter { it.first == userId }
                .mapNotNull { (_, followeeId) -> snapshot.toFollowEntry(followeeId) }
        }

    override fun observeHot(): Flow<List<HotItem>> =
        store.snapshot().map { snapshot ->
            val posts = snapshot.posts
                .sortedByDescending { it.createdAt }
                .mapNotNull(snapshot::toPost)
            hotItems(posts)
        }

    override fun observeCurators(): Flow<List<CuratorCard>> =
        store.snapshot().map { snapshot ->
            snapshot.users.values.mapNotNull { user ->
                if (user.deleteRequestedAt != null) return@mapNotNull null
                if (snapshot.hides(user.id)) return@mapNotNull null
                CuratorCard(
                    user = user,
                    following = (snapshot.currentUserId to user.id) in snapshot.follows,
                    followerCount = snapshot.follows.count { it.second == user.id },
                )
            }
        }

    override fun observeFollowingIds(): Flow<Set<String>> =
        store.snapshot().map { snapshot ->
            snapshot.follows
                .filter { it.first == snapshot.currentUserId }
                .map { it.second }
                .toSet()
        }

    override suspend fun deletePost(postId: String) {
        edit { snapshot ->
            val deleted = snapshot.posts.find { it.id == postId && it.authorId == snapshot.currentUserId }
                ?: return@edit snapshot
            val remaining = snapshot.posts.filterNot { it.id == postId }
            val stillUsed = remaining.flatMap { post ->
                post.blocks.map { it.id } + post.frames.mapNotNull { it.blockId }
            }.toSet()
            val orphanIds = deleted.blocks.map { it.id }.filterNot { it in stillUsed }.toSet()
            snapshot.copy(
                posts = remaining,
                comments = snapshot.comments.filterNot { it.postId == postId },
                likes = snapshot.likes.filterNot { it.second == postId }.toSet(),
                bookmarks = snapshot.bookmarks.filterNot { it.second == postId }.toSet(),
            ).removeBlockIds(orphanIds)
        }
    }

    override suspend fun publishNote(draft: NoteDraft) {
        edit { snapshot ->
            val indexed = snapshot.ensureBlockIndex()
            val known = indexed.blocks
            val promoted = mutableSetOf<String>()
            val published = mutableListOf<NoteBlock>()
            val frames = draft.frames.mapNotNull { frame ->
                when (frame) {
                    is DraftFrame.Photo -> NoteFrame(id = frame.id, photoKey = frame.photoKey, caption = frame.caption.ifBlank { null })
                    is DraftFrame.Block -> {
                        val blockId = if (frame.linked) frame.id else UUID.randomUUID().toString()
                        val owner = indexed.ownerOf(blockId)
                        if (frame.linked && owner != null &&
                            (indexed.hides(owner) || indexed.withheld(ReportTargetKind.Block, blockId))
                        ) {
                            return@mapNotNull null
                        }
                        val existing = known[blockId]
                        val visibility = if (draft.visibility == Visibility.Public) {
                            if (existing?.visibility == Visibility.Private) promoted += blockId
                            Visibility.Public
                        } else {
                            existing?.visibility ?: Visibility.Private
                        }
                        if (published.none { it.id == blockId }) {
                            published += NoteBlock(
                                id = blockId,
                                keyword = frame.keyword,
                                fields = frame.fields,
                                visibility = visibility,
                                title = frame.title,
                                ownerId = owner ?: indexed.currentUserId,
                            )
                        }
                        NoteFrame(id = frame.id, blockId = blockId)
                    }
                }
            }
            val posts = indexed.posts.map { post ->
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
            val created = StoredPost(
                id = UUID.randomUUID().toString(),
                authorId = indexed.currentUserId,
                body = draft.body,
                createdAt = Instant.now(),
                tags = published.map { it.keyword }.distinct(),
                title = draft.title,
                visibility = draft.visibility,
                blocks = published.toList(),
                frames = frames,
            )
            val promotedBlocks = indexed.blocks.mapValues { (id, block) ->
                if (id in promoted) block.copy(visibility = Visibility.Public) else block
            }
            var next = indexed.copy(
                posts = posts + created,
                blocks = promotedBlocks + published.associateBy { it.id },
            )
            val now = created.createdAt
            created.blocks.forEach { block ->
                val owner = next.ownerOf(block.id) ?: return@forEach
                if (owner != created.authorId) next = next.addLinkNotice(owner, created, block, now)
            }
            next
        }
    }

    override suspend fun toggleLike(postId: String) {
        edit { snapshot ->
            val post = snapshot.posts.find { it.id == postId }
            if (post == null || snapshot.hides(post.authorId) || snapshot.hiddenPost(post)) {
                snapshot
            } else {
                val key = snapshot.currentUserId to postId
                val added = key !in snapshot.likes
                snapshot.copy(
                    likes = if (added) snapshot.likes + key else snapshot.likes - key,
                ).syncLikeNotice(snapshot.currentUserId, postId, added, Instant.now())
            }
        }
    }

    override suspend fun toggleBookmark(postId: String) {
        edit { snapshot ->
            val post = snapshot.posts.find { it.id == postId }
            if (post == null || snapshot.hides(post.authorId) || snapshot.hiddenPost(post)) {
                snapshot
            } else {
                val key = snapshot.currentUserId to postId
                snapshot.copy(
                    bookmarks = if (key in snapshot.bookmarks) snapshot.bookmarks - key else snapshot.bookmarks + key,
                )
            }
        }
    }

    override suspend fun addComment(postId: String, body: String) {
        edit { snapshot ->
            val post = snapshot.posts.find { it.id == postId }
            if (post == null || snapshot.hides(post.authorId) || snapshot.hiddenPost(post)) {
                snapshot
            } else {
                val comment = StoredComment(
                    id = UUID.randomUUID().toString(),
                    postId = postId,
                    authorId = snapshot.currentUserId,
                    body = body,
                    createdAt = Instant.now(),
                )
                snapshot.copy(comments = snapshot.comments + comment).addCommentNotice(comment)
            }
        }
    }

    override suspend fun toggleFollow(userId: String) {
        edit { snapshot ->
            if (userId == snapshot.currentUserId || userId !in snapshot.users || snapshot.hides(userId)) {
                snapshot
            } else {
                val key = snapshot.currentUserId to userId
                val added = key !in snapshot.follows
                snapshot.copy(
                    follows = if (added) snapshot.follows + key else snapshot.follows - key,
                ).syncFollowNotice(snapshot.currentUserId, userId, added, Instant.now())
            }
        }
    }

    override fun observeBlocked(): Flow<List<User>> =
        store.snapshot().map { snapshot ->
            snapshot.blockings
                .filter { it.first == snapshot.currentUserId }
                .mapNotNull { (_, blockedId) -> snapshot.users[blockedId] }
        }

    override suspend fun block(userId: String) {
        edit { snapshot ->
            if (userId == snapshot.currentUserId || userId !in snapshot.users) return@edit snapshot
            val edge = snapshot.currentUserId to userId
            if (edge in snapshot.blockings) return@edit snapshot
            val me = snapshot.currentUserId
            snapshot.copy(
                blockings = snapshot.blockings + edge,
                follows = snapshot.follows.filterNot { (follower, followee) ->
                    (follower == me && followee == userId) || (follower == userId && followee == me)
                }.toSet(),
            ).syncFollowNotice(me, userId, added = false, now = Instant.now())
                .syncFollowNotice(userId, me, added = false, now = Instant.now())
        }
    }

    override fun observeNotifications(): Flow<List<com.arch.sns.core.model.AppNotification>> =
        store.snapshot().map { it.visibleNotifications(Instant.now()) }

    override suspend fun markNotificationRead(id: String) {
        edit { it.markNoticeRead(id) }
    }

    override suspend fun report(
        kind: ReportTargetKind,
        targetId: String,
        reason: ReportReason,
        note: String,
        postId: String?,
    ): ReportResult {
        var result: ReportResult = ReportResult.Err("report_failed")
        edit { snapshot ->
            val (next, outcome) = snapshot.submitReport(kind, targetId, reason, note, Instant.now())
            result = outcome
            next
        }
        return result
    }

    override suspend fun appeal(
        kind: ReportTargetKind,
        targetId: String,
        text: String,
        postId: String?,
    ): ReportResult {
        var result: ReportResult = ReportResult.Err("appeal_failed")
        edit { snapshot ->
            val (next, outcome) = snapshot.submitAppeal(kind, targetId, text)
            result = outcome
            next
        }
        return result
    }

    override suspend fun unblock(userId: String) {
        edit { snapshot ->
            snapshot.copy(blockings = snapshot.blockings - (snapshot.currentUserId to userId))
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

private fun SocialSnapshot.hiddenPost(stored: StoredPost): Boolean {
    if (concealed(ReportTargetKind.Post, stored.id) || concealed(ReportTargetKind.User, stored.authorId)) return true
    if (stored.authorId == currentUserId) return false
    return withheld(ReportTargetKind.Post, stored.id) || withheld(ReportTargetKind.User, stored.authorId)
}

private fun SocialSnapshot.toPost(stored: StoredPost): Post? {
    val author = users[stored.authorId] ?: return null
    if (author.deleteRequestedAt != null) return null
    if (hides(stored.authorId)) return null
    if (hiddenPost(stored)) return null
    val review = stored.authorId == currentUserId && withheld(ReportTargetKind.Post, stored.id)
    return Post(
        id = stored.id,
        author = author,
        body = stored.body,
        createdAt = stored.createdAt,
        likeCount = likes.count { it.second == stored.id },
        likedByMe = (currentUserId to stored.id) in likes,
        bookmarkedByMe = (currentUserId to stored.id) in bookmarks,
        bookmarkCount = bookmarks.count { it.second == stored.id },
        commentCount = comments.count { it.postId == stored.id && toComment(it) != null },
        tags = stored.tags,
        title = stored.title,
        visibility = stored.visibility,
        rank = stored.rank,
        blocks = maskBlocks(stored),
        frames = stored.frames,
        underReview = review,
        appealNote = if (review) appealOf(ReportTargetKind.Post, stored.id) else null,
        // 최근 댓글 한 줄: 내가 볼 수 있는 댓글 중 가장 최근 것
        lastComment = comments.filter { it.postId == stored.id && toComment(it) != null }
            .maxByOrNull { it.createdAt }
            ?.let { c ->
                com.arch.sns.core.model.CommentPreview(
                    id = c.id,
                    authorId = c.authorId,
                    authorHandle = users[c.authorId]?.handle.orEmpty(),
                    body = c.body.trim().take(80),
                )
            },
    )
}

private fun SocialSnapshot.toComment(stored: StoredComment): Comment? {
    val author = users[stored.authorId] ?: return null
    if (author.deleteRequestedAt != null) return null
    if (hides(stored.authorId)) return null
    if (concealed(ReportTargetKind.Comment, stored.id) || concealed(ReportTargetKind.User, stored.authorId)) return null
    val hidden = stored.authorId != currentUserId &&
        (withheld(ReportTargetKind.Comment, stored.id) || withheld(ReportTargetKind.User, stored.authorId))
    if (hidden) return null
    return Comment(
        id = stored.id,
        postId = stored.postId,
        author = author,
        body = stored.body,
        createdAt = stored.createdAt,
        underReview = stored.authorId == currentUserId && withheld(ReportTargetKind.Comment, stored.id),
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

internal fun SocialSnapshot.hides(userId: String): Boolean =
    userId != currentUserId && userId in blockedWith(currentUserId)

private fun SocialSnapshot.blockedWith(userId: String): Set<String> =
    blockings.mapNotNull { (blocker, blocked) ->
        when (userId) {
            blocker -> blocked
            blocked -> blocker
            else -> null
        }
    }.toSet()

internal fun SocialSnapshot.ownerOf(blockId: String): String? =
    blocks[blockId]?.ownerId
        ?: posts.filter { post -> post.blocks.any { it.id == blockId } }
            .minByOrNull { it.createdAt }
            ?.authorId

private fun SocialSnapshot.maskBlocks(stored: StoredPost): List<NoteBlock> {
    val hidden = blockedWith(currentUserId)
    return blocksForPost(stored).map { block ->
        val owner = block.ownerId ?: ownerOf(block.id)
        val blockedOwner = owner != null && owner != currentUserId && owner in hidden
        val hiddenBlock = concealed(ReportTargetKind.Block, block.id) ||
            (owner != null && owner != currentUserId &&
                (withheld(ReportTargetKind.Block, block.id) || withheld(ReportTargetKind.User, owner)))
        if (blockedOwner || hiddenBlock) {
            block.copy(keyword = "", title = "", fields = emptyList(), unavailable = true, ownerId = owner, ownerHandle = null)
        } else if (owner == currentUserId && withheld(ReportTargetKind.Block, block.id)) {
            block.copy(
                ownerId = owner,
                ownerHandle = users[owner]?.handle,
                underReview = true,
                appealNote = appealOf(ReportTargetKind.Block, block.id),
            )
        } else {
            block.copy(ownerId = owner, ownerHandle = owner?.let { users[it]?.handle })
        }
    }
}

private fun SocialSnapshot.toProfile(userId: String): Profile? {
    val user = users[userId] ?: return null
    if (user.deleteRequestedAt != null && userId != currentUserId) return null
    if (hides(userId)) return null
    if (concealed(ReportTargetKind.User, userId)) return null
    if (userId != currentUserId && withheld(ReportTargetKind.User, userId)) return null
    val authored = posts.filter { it.authorId == userId }
    val visible = when {
        user.deleteRequestedAt != null -> emptyList()
        userId == currentUserId -> authored
        else -> authored.filter { it.visibility == Visibility.Public }
    }
    val shown = visible.sortedByDescending { it.createdAt }.mapNotNull(::toPost)
    val review = userId == currentUserId && withheld(ReportTargetKind.User, userId)
    return Profile(
        user = user,
        isMe = userId == currentUserId,
        following = (currentUserId to userId) in follows,
        followerCount = follows.count { it.second == userId },
        followingCount = follows.count { it.first == userId },
        posts = shown,
        postCount = if (user.deleteRequestedAt != null) 0 else if (userId == currentUserId) authored.size else shown.size,
        underReview = review,
        appealNote = if (review) appealOf(ReportTargetKind.User, userId) else null,
    )
}

private fun SocialSnapshot.toFollowEntry(userId: String): FollowListEntry? {
    val user = users[userId] ?: return null
    if (user.deleteRequestedAt != null) return null
    if (hides(userId)) return null
    return FollowListEntry(
        user = user,
        following = (currentUserId to userId) in follows,
    )
}
