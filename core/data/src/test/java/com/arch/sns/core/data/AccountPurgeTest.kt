package com.arch.sns.core.data

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.Frame
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.User
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountPurgeTest {
    private val now = Instant.parse("2026-10-29T00:00:00Z")

    @Test
    fun expiredAccountDropsPostsReactionsAndForeignFrames() {
        val me = User("me", "me", "나", "", deleteRequestedAt = now.minus(31, ChronoUnit.DAYS))
        val other = User("other", "other", "남", "")
        val block = NoteBlock(id = "b1", keyword = "방문", fields = emptyList(), title = "집", ownerId = "me")
        val mine = StoredPost(
            id = "p1",
            authorId = "me",
            body = "내 글",
            createdAt = now,
            frames = listOf(Frame.BlockRef(BlockId("b1"))),
        )
        val theirs = StoredPost(
            id = "p2",
            authorId = "other",
            body = "남의 글",
            createdAt = now,
            frames = listOf(Frame.BlockRef(BlockId("b1")), Frame.Photo("a")),
        )
        val snapshot = SocialSnapshot(
            currentUserId = "me",
            users = mapOf(me.id to me, other.id to other),
            posts = listOf(mine, theirs),
            comments = listOf(
                StoredComment("c1", "p2", "me", "내 댓글", now),
                StoredComment("c2", "p1", "other", "남의 댓글", now),
            ),
            likes = setOf("me" to "p2", "other" to "p1"),
            bookmarks = setOf("me" to "p2", "other" to "p1"),
            follows = setOf("me" to "other", "other" to "me"),
            blocks = mapOf("b1" to block.toDomainBlock()),
        )

        val purged = snapshot.withoutExpiredAccounts(now)
        val kept = purged.posts.single()
        assertNull(purged.users["me"])
        assertEquals(other, purged.users["other"])
        assertEquals("p2", kept.id)
        assertEquals(1, kept.frames.size)
        assertTrue(kept.frames.single() is Frame.Photo)
        assertEquals("a", (kept.frames.single() as Frame.Photo).storagePath)
        assertTrue(kept.blocks.isEmpty())
        assertTrue(purged.blocks.isEmpty())
        assertTrue(purged.comments.isEmpty())
        assertTrue(purged.likes.isEmpty())
        assertTrue(purged.bookmarks.isEmpty())
        assertTrue(purged.follows.isEmpty())
    }

    @Test
    fun accountInsideTheWindowStays() {
        val me = User("me", "me", "나", "", deleteRequestedAt = now.minus(29, ChronoUnit.DAYS))
        val snapshot = SocialSnapshot(
            currentUserId = "me",
            users = mapOf(me.id to me),
            posts = emptyList(),
            comments = emptyList(),
            likes = emptySet(),
            follows = emptySet(),
        )
        assertEquals(setOf("me"), snapshot.withoutExpiredAccounts(now).users.keys)
    }

    @Test
    fun restoreAfterTheWindowRemovesTheAccountAndSession() = runBlocking {
        val me = User(
            id = SampleSocial.ME,
            handle = "sohyeon",
            displayName = "소현",
            bio = "",
            deleteRequestedAt = Instant.now().minus(31, ChronoUnit.DAYS),
        )
        val base = SampleSocial.snapshot()
        val store = InMemorySocialStore(base.copy(users = base.users + (me.id to me)))
        val auth = MemoryAuthClient(MemoryMapStore())
        auth.continueSample()
        auth.setDeletion(me.id, me.deleteRequestedAt)
        val ops = LocalAccountOps(store, auth)

        val result = ops.restoreAccount()
        assertEquals("deletion_expired", (result as AccountResult.Err).code)
        assertNull(store.current().users[me.id])
        assertTrue(store.current().posts.none { it.authorId == me.id })
        assertNull(auth.current())
        assertTrue(auth.knownUsers().none { it.id == me.id })
    }
}

private class MemoryMapStore : AuthStore {
    private val values = mutableMapOf<String, String>()

    override fun get(key: String): String? = values[key]

    override fun put(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}
