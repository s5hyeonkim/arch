package com.arch.sns.core.data

import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Visibility
import com.arch.sns.core.model.parseQuery
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialRepositoryImplTest {
    @Test
    fun publishLandsOnTopOfFeedAndLikeToggles() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())

        PublishPostUseCase(repository).publish(
            NoteDraft(title = "", body = "첫 글", visibility = Visibility.Public, frames = emptyList()),
        )

        val published = repository.observeFeedRead().first().first()
        assertEquals("첫 글", published.view.post.body)
        assertEquals(0, published.view.likeCount)
        assertFalse(published.view.likedByMe)

        repository.toggleLike(published.view.post.id.value)
        val liked = repository.observeFeedRead().first().first { it.view.post.id == published.view.post.id }
        assertTrue(liked.view.likedByMe)
        assertEquals(1, liked.view.likeCount)

        repository.toggleLike(published.view.post.id.value)
        val unliked = repository.observeFeedRead().first().first { it.view.post.id == published.view.post.id }
        assertFalse(unliked.view.likedByMe)
        assertEquals(0, unliked.view.likeCount)
    }

    @Test
    fun followAndCommentUpdateProfileCounts() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val before = repository.observeProfileRead(SampleSocial.MINA).first()!!
        assertTrue(before.following)

        repository.toggleFollow(SampleSocial.MINA)
        val unfollowed = repository.observeProfileRead(SampleSocial.MINA).first()!!
        assertFalse(unfollowed.following)
        assertEquals(before.followerCount - 1, unfollowed.followerCount)

        repository.toggleFollow(repository.currentUserId)
        val me = repository.observeProfileRead(repository.currentUserId).first()!!
        assertEquals(before.followerCount, repository.observeProfileRead(SampleSocial.MINA).first()!!.followerCount + 1)
        assertTrue(me.isMe)
        assertFalse(me.following)

        val postId = before.posts.first().view.post.id.value
        repository.addComment(postId, "잘 읽었어요")
        val commented = repository.observePostRead(postId).first()!!
        assertEquals(before.posts.first().view.commentCount + 1, commented.view.commentCount)
    }

    @Test
    fun blankPostIsRejected() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val before = repository.observeFeedRead().first().size
        val result = PublishPostUseCase(repository).publish(
            NoteDraft(title = "  ", body = "   ", visibility = Visibility.Public, frames = emptyList()),
        )
        assertTrue(result.isFailure)
        assertEquals(before, repository.observeFeedRead().first().size)
    }

    @Test
    fun privateNoteStaysOnMyProfileAndOutOfSearch() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val found = searchPostReads(
            reads = repository.observeFeedRead().first(),
            query = parseQuery("시음"),
        ).map { it.read.view.post.id.value }

        assertTrue(found.contains("post-julie-wine"))
        assertFalse(found.contains("post-me-private"))

        val me = repository.observeProfileRead(SampleSocial.ME).first()!!
        assertTrue(me.posts.any { it.view.post.id.value == "post-me-private" && it.view.post.visibility == com.arch.sns.core.domain.model.Visibility.Private })
        assertEquals(me.posts.size, me.postCount)
    }
}
