package com.arch.sns.core.data

import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NotificationKind
import com.arch.sns.core.model.User
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxTest {
    private val now = Instant.parse("2026-10-29T00:00:00Z")

    @Test
    fun likesGroupAndBookmarkDoesNotNotify() = runBlocking {
        val me = User("me", "me", "나", "")
        val mina = User("mina", "mina", "미나", "")
        val jun = User("jun", "jun", "준", "")
        val store = InMemorySocialStore(
            SocialSnapshot(
                currentUserId = "mina",
                users = mapOf(me.id to me, mina.id to mina, jun.id to jun),
                posts = listOf(StoredPost("p1", "me", "글", now.minusSeconds(100))),
                comments = emptyList(),
                likes = emptySet(),
                follows = emptySet(),
            ),
        )
        val asMina = SocialRepositoryImpl(store)
        asMina.toggleLike("p1")
        val bookmarkBefore = store.current().notifications.size
        asMina.toggleBookmark("p1")
        assertEquals(bookmarkBefore, store.current().notifications.size)

        val junStore = InMemorySocialStore(store.current().copy(currentUserId = "jun"))
        SocialRepositoryImpl(junStore).toggleLike("p1")

        val mine = junStore.current().copy(currentUserId = "me").visibleNotifications(Instant.now())
        val like = mine.single { it.kind == NotificationKind.Like }
        assertEquals("준님 외 1명이 회원님의 글을 좋아합니다", like.body)
        assertEquals("p1", like.postId)

        SocialRepositoryImpl(junStore).toggleLike("p1")
        val after = junStore.current().copy(currentUserId = "me").visibleNotifications(Instant.now())
        assertEquals("미나님이 회원님의 글을 좋아합니다", after.single { it.kind == NotificationKind.Like }.body)
    }

    @Test
    fun followCommentAndBlockLinkReachTheOwner() = runBlocking {
        val now = Instant.parse("2026-10-29T00:00:00Z")
        val me = User("me", "me", "나", "")
        val mina = User("mina", "mina", "미나", "")
        val block = NoteBlock(id = "b", keyword = "방문", fields = emptyList(), title = "집", ownerId = "me")
        val store = InMemorySocialStore(
            SocialSnapshot(
                currentUserId = "mina",
                users = mapOf(me.id to me, mina.id to mina),
                posts = listOf(
                    StoredPost(
                        id = "origin",
                        authorId = "me",
                        body = "",
                        createdAt = now.minusSeconds(500),
                        frames = listOf(com.arch.sns.core.domain.model.Frame.BlockRef(com.arch.sns.core.domain.model.BlockId("b"))),
                    ),
                ),
                comments = emptyList(),
                likes = emptySet(),
                follows = emptySet(),
                blocks = mapOf("b" to block.toDomainBlock()),
            ),
        )
        val repo = SocialRepositoryImpl(store)
        repo.toggleFollow("me")
        repo.addComment("origin", "좋네요")
        repo.publishNote(
            com.arch.sns.core.model.NoteDraft(
                title = "링크",
                body = "",
                visibility = com.arch.sns.core.model.Visibility.Public,
                frames = listOf(
                    com.arch.sns.core.model.DraftFrame.Block(
                        id = "b",
                        keyword = "방문",
                        fields = emptyList(),
                        title = "집",
                        linked = true,
                    ),
                ),
            ),
        )

        val notices = store.current().copy(currentUserId = "me").visibleNotifications(now)
        assertTrue(notices.any { it.kind == NotificationKind.Follow && it.body.contains("미나") })
        assertTrue(notices.any { it.kind == NotificationKind.Comment && it.body.contains("좋네요") })
        assertTrue(notices.any { it.kind == NotificationKind.BlockLink && it.body.contains("@방문") })
    }

    @Test
    fun blockedActorAndOldNoticeStayOut() {
        val me = User("me", "me", "나", "")
        val mina = User("mina", "mina", "미나", "")
        val snapshot = SocialSnapshot(
            currentUserId = "me",
            users = mapOf(me.id to me, mina.id to mina),
            posts = emptyList(),
            comments = emptyList(),
            likes = emptySet(),
            follows = emptySet(),
            blockings = setOf("me" to "mina"),
            notifications = listOf(
                StoredNotification(
                    id = "follow_mina_me",
                    recipientId = "me",
                    kind = NotificationKind.Follow,
                    createdAt = now,
                    actorIds = listOf("mina"),
                ),
                StoredNotification(
                    id = "old",
                    recipientId = "me",
                    kind = NotificationKind.Comment,
                    createdAt = now.minus(91, ChronoUnit.DAYS),
                    actorIds = listOf("jun"),
                    detail = "예전",
                ),
            ),
        )
        assertTrue(snapshot.visibleNotifications(now).isEmpty())
    }

    @Test
    fun openingMarksRead() = runBlocking {
        val store = InMemorySocialStore(
            SocialSnapshot(
                currentUserId = "me",
                users = mapOf("me" to User("me", "me", "나", ""), "mina" to User("mina", "mina", "미나", "")),
                posts = emptyList(),
                comments = emptyList(),
                likes = emptySet(),
                follows = emptySet(),
                notifications = listOf(
                    StoredNotification(
                        id = "follow_mina_me",
                        recipientId = "me",
                        kind = NotificationKind.Follow,
                        createdAt = now,
                        actorIds = listOf("mina"),
                    ),
                ),
            ),
        )
        val repo = SocialRepositoryImpl(store)
        assertEquals(false, repo.observeNotifications().first().single().read)
        repo.markNotificationRead("follow_mina_me")
        assertEquals(true, repo.observeNotifications().first().single().read)
    }
}
