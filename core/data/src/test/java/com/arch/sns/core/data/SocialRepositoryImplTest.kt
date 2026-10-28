package com.arch.sns.core.data

import com.arch.sns.core.data.PublishPostUseCase
import com.arch.sns.core.model.Visibility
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

        PublishPostUseCase(repository).invoke("첫 글")

        val published = repository.observeFeed().first().first()
        assertEquals("첫 글", published.body)
        assertEquals(0, published.likeCount)
        assertFalse(published.likedByMe)

        repository.toggleLike(published.id)
        val liked = repository.observeFeed().first().first { it.id == published.id }
        assertTrue(liked.likedByMe)
        assertEquals(1, liked.likeCount)

        repository.toggleLike(published.id)
        val unliked = repository.observeFeed().first().first { it.id == published.id }
        assertFalse(unliked.likedByMe)
        assertEquals(0, unliked.likeCount)
    }

    @Test
    fun followAndCommentUpdateProfileCounts() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val before = repository.observeProfile(SampleSocial.MINA).first()!!
        assertTrue(before.following)

        repository.toggleFollow(SampleSocial.MINA)
        val unfollowed = repository.observeProfile(SampleSocial.MINA).first()!!
        assertFalse(unfollowed.following)
        assertEquals(before.followerCount - 1, unfollowed.followerCount)

        repository.toggleFollow(repository.currentUserId)
        val me = repository.observeProfile(repository.currentUserId).first()!!
        assertEquals(before.followerCount, repository.observeProfile(SampleSocial.MINA).first()!!.followerCount + 1)
        assertTrue(me.isMe)
        assertFalse(me.following)

        val postId = before.posts.first().id
        repository.addComment(postId, "잘 읽었어요")
        val commented = repository.observePost(postId).first()!!
        assertEquals(before.posts.first().commentCount + 1, commented.commentCount)
    }

    @Test
    fun blankPostIsRejected() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val before = repository.observeFeed().first().size
        val result = PublishPostUseCase(repository).invoke("   ")
        assertTrue(result.isFailure)
        assertEquals(before, repository.observeFeed().first().size)
    }

    @Test
    fun searchReturnsPostsThatHaveEveryTag() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val search = SearchPostsUseCase(repository)

        assertEquals(listOf("post-mina-1"), search(listOf("커피")).first().map { it.id })
        assertEquals(listOf("post-haeun-1"), search(listOf("#요리")).first().map { it.id })
        assertTrue(search(listOf("커피", "요리")).first().isEmpty())
    }

    @Test
    fun privateNoteStaysOnMyProfileAndOutOfSearch() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val found = repository.search(listOf("시음")).first().map { it.id }

        assertTrue(found.contains("post-julie-wine"))
        assertFalse(found.contains("post-me-private"))

        val me = repository.observeProfile(SampleSocial.ME).first()!!
        assertTrue(me.posts.any { it.id == "post-me-private" && it.visibility == Visibility.Private })
        assertEquals(me.posts.size, me.postCount)
    }
}
