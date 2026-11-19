package com.arch.sns.core.data

import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NotificationKind
import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.model.ReportStatus
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.model.User
import com.arch.sns.core.model.Visibility
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportTest {
    private val now = Instant.parse("2026-10-30T00:00:00Z")
    private val me = User("me", "me", "나", "")
    private val mina = User("mina", "mina", "미나", "")
    private val jun = User("jun", "jun", "준", "")

    @Test
    fun highSeverityHidesFromEveryoneExceptTheAuthor() = runBlocking {
        val store = store(current = "mina")
        val reporter = SocialRepositoryImpl(store)
        assertTrue(reporter.report(ReportTargetKind.Post, "p", ReportReason.Sexual, "") is ReportResult.Ok)
        assertNull(reporter.observePostRead("p").first())

        val author = SocialRepositoryImpl(view(store, "me"))
        val post = author.observePostRead("p").first()
        assertEquals(true, post?.view?.underReview)
        assertTrue(author.observeNotifications().first().any {
            it.kind == NotificationKind.Report && it.body.contains("검토")
        })

        assertNull(SocialRepositoryImpl(view(store, "jun")).observePostRead("p").first())
        assertTrue(reporter.report(ReportTargetKind.Post, "p", ReportReason.Hate, "") is ReportResult.Err)
    }

    @Test
    fun lowSeverityStaysVisibleUntilThreePeopleReport() = runBlocking {
        val store = store(current = "mina")
        val repo = SocialRepositoryImpl(store)
        assertTrue(repo.report(ReportTargetKind.Post, "p", ReportReason.Spam, "") is ReportResult.Ok)
        assertNotNull(SocialRepositoryImpl(view(store, "jun")).observePostRead("p").first())
        assertNull(repo.observePostRead("p").first())

        store.update { it.copy(currentUserId = "jun") }
        assertTrue(repo.report(ReportTargetKind.Post, "p", ReportReason.Spam, "") is ReportResult.Ok)
        store.update { it.copy(currentUserId = "lee") }
        val lee = User("lee", "lee", "리", "")
        store.update { it.copy(users = it.users + (lee.id to lee)) }
        assertTrue(repo.report(ReportTargetKind.Post, "p", ReportReason.Spam, "") is ReportResult.Ok)

        assertTrue(store.current().reports.all { it.status == ReportStatus.Queued })
        val viewer = User("v", "v", "뷰", "")
        val seen = store.current().copy(
            currentUserId = "v",
            users = store.current().users + (viewer.id to viewer),
        )
        assertNotNull(SocialRepositoryImpl(InMemorySocialStore(seen)).observePostRead("p").first())
    }

    @Test
    fun privateAndSelfReportsAreRejected() = runBlocking {
        val store = InMemorySocialStore(
            base().copy(
                posts = listOf(StoredPost("p", "me", "비밀", now, visibility = Visibility.Private)),
            ),
        )
        val repo = SocialRepositoryImpl(store)
        assertEquals("private", (repo.report(ReportTargetKind.Post, "p", ReportReason.Spam, "") as ReportResult.Err).code)
        store.update { it.copy(currentUserId = "me", posts = listOf(StoredPost("p", "me", "공개", now))) }
        assertEquals("self", (repo.report(ReportTargetKind.Post, "p", ReportReason.Hate, "") as ReportResult.Err).code)
    }

    @Test
    fun commentAndBlockHideAndAppealOnce() = runBlocking {
        val block = NoteBlock(id = "b", keyword = "방문", fields = emptyList(), title = "집", ownerId = "me")
        val store = InMemorySocialStore(
            base().copy(
                currentUserId = "jun",
                posts = listOf(
                    StoredPost(
                        "p",
                        "me",
                        "글",
                        now,
                        frames = listOf(com.arch.sns.core.domain.model.Frame.BlockRef(com.arch.sns.core.domain.model.BlockId("b"))),
                    ),
                ),
                comments = listOf(StoredComment("c", "p", "mina", "싫어요", now)),
                blocks = mapOf("b" to block.toDomainBlock()),
            ),
        )
        val repo = SocialRepositoryImpl(store)
        assertTrue(repo.report(ReportTargetKind.Comment, "c", ReportReason.Violence, "") is ReportResult.Ok)
        assertTrue(repo.observeComments("p").first().none { it.id == "c" })
        val mina = SocialRepositoryImpl(view(store, "mina"))
        assertEquals(true, mina.observeComments("p").first().single().underReview)
        assertTrue(mina.appeal(ReportTargetKind.Comment, "c", "오해입니다") is ReportResult.Ok)
        assertTrue(mina.appeal(ReportTargetKind.Comment, "c", "또") is ReportResult.Err)

        store.update { it.copy(currentUserId = "jun") }
        assertTrue(repo.report(ReportTargetKind.Block, "b", ReportReason.Violence, "") is ReportResult.Ok)
        val third = SocialRepositoryImpl(view(store, "lee").let { snap ->
            InMemorySocialStore(snap.current().copy(users = snap.current().users + ("lee" to User("lee", "lee", "리", ""))))
        })
        assertEquals(true, third.observePostRead("p").first()?.blocks?.single()?.unavailable)
        val author = SocialRepositoryImpl(view(store, "me"))
        val mine = author.observePostRead("p").first()?.blocks?.single()
        assertEquals(true, mine?.underReview)
        assertEquals(false, mine?.unavailable)
    }

    private fun store(current: String) = InMemorySocialStore(base().copy(currentUserId = current))

    private fun view(store: InMemorySocialStore, userId: String) =
        InMemorySocialStore(store.current().copy(currentUserId = userId))

    private fun base() = SocialSnapshot(
        currentUserId = "mina",
        users = mapOf(me.id to me, mina.id to mina, jun.id to jun),
        posts = listOf(StoredPost("p", "me", "공개 글", now)),
        comments = emptyList(),
        likes = emptySet(),
        follows = emptySet(),
    )
}
