package com.arch.sns.core.data

import com.arch.sns.core.model.ProfileProblem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAccountOpsTest {
    @Test
    fun updateRenamesAndRejectsTakenHandle() = runBlocking {
        val store = InMemorySocialStore()
        val ops = LocalAccountOps(store)
        val repo = SocialRepositoryImpl(store)

        val taken = ops.updateProfile("소현", "mina", "짧은 소개", null)
        assertEquals(ProfileProblem.HandleTaken.name, (taken as AccountResult.Err).code)

        val ok = ops.updateProfile("소현", "arch_note", "짧은 소개", null)
        assertTrue(ok is AccountResult.Ok)
        val me = repo.observeProfileRead(SampleSocial.ME).first()
        assertEquals("arch_note", me?.user?.handle)
        assertEquals("소현", me?.user?.displayName)
        assertEquals("짧은 소개", me?.user?.bio)

        assertTrue(ops.updateProfile("소현", "arch_note", "짧은 소개", "/tmp/me.jpg") is AccountResult.Ok)
        assertEquals("/tmp/me.jpg", repo.observeProfileRead(SampleSocial.ME).first()?.user?.photoPath)

        val shape = ops.updateProfile("소현", "julie.terroir", "", null)
        assertEquals(ProfileProblem.HandleShape.name, (shape as AccountResult.Err).code)

        val again = ops.updateProfile("소현", "next_name", "", null)
        assertEquals(ProfileProblem.HandleTooSoon.name, (again as AccountResult.Err).code)
    }

    @Test
    fun deletionHidesPostsUntilRestore() = runBlocking {
        val store = InMemorySocialStore()
        val ops = LocalAccountOps(store)
        val repo = SocialRepositoryImpl(store)
        val before = repo.observeFeedRead().first().count { it.author.id == SampleSocial.ME }
        assertTrue(before > 0)

        assertTrue(ops.requestDeletion() is AccountResult.Ok)
        assertEquals(0, repo.observeFeedRead().first().count { it.author.id == SampleSocial.ME })
        assertNull(repo.observeProfileRead(SampleSocial.ME).first()?.posts?.firstOrNull())
        assertEquals(0, repo.observeProfileRead(SampleSocial.ME).first()?.postCount)

        assertTrue(ops.restoreAccount() is AccountResult.Ok)
        assertEquals(before, repo.observeFeedRead().first().count { it.author.id == SampleSocial.ME })
    }
}
