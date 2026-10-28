package com.arch.sns.core.data

import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.InlineGrammar
import com.arch.sns.core.model.LinkRef
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Visibility
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineGrammarTest {
    @Test
    fun twoBlankLinesPublishTheBlockAndLeaveTheProse() {
        val closed = InlineGrammar.closedBlock(
            "오후의 기록\n@시음\n#바틀명:텍스트 글렌그란트 15년\n#점수:점수(5) 4.5\n#:텍스트 버림\n\n\n피니시가 길다.",
        )

        requireNotNull(closed)
        assertEquals("시음", closed.keyword)
        assertEquals("오후의 기록\n피니시가 길다.", closed.body)
        assertEquals(listOf("바틀명", "점수"), closed.fields.map { it.form.key })
        assertEquals("글렌그란트 15년", closed.fields[0].value)
        assertEquals(FieldKind.Score, closed.fields[1].form.kind)
        assertEquals(5, closed.fields[1].form.scoreMax)
        assertEquals("4.5", closed.fields[1].value)
    }

    @Test
    fun aBlockStaysOpenUntilTwoBlankLines() {
        assertNull(
            InlineGrammar.closedBlock(
                """
                @시음
                #바틀명:텍스트 글렌그란트
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun keywordAndFirstFieldCanShareALine() {
        val closed = InlineGrammar.closedBlock("@시음 #바틀명:텍스트 글렌그란트 15년\n\n\n끝")

        requireNotNull(closed)
        assertEquals("시음", closed.keyword)
        assertEquals("글렌그란트 15년", closed.fields.single().value)
        assertEquals("끝", closed.body)
    }

    @Test
    fun repeatingAKeyReplacesTheField() {
        val closed = InlineGrammar.closedBlock(
            "@시음\n#바틀명:텍스트 하나\n#바틀명:텍스트 둘\n\n\n",
        )

        requireNotNull(closed)
        assertEquals("둘", closed.fields.single().value)
    }

    @Test
    fun callingAKeywordFillsItsForm() {
        val forms = listOf(
            CuratorForm(
                "me",
                "시음",
                listOf(
                    FieldForm("바틀명", FieldKind.Text),
                    FieldForm("점수", FieldKind.Score, scoreMax = 5),
                ),
            ),
        )

        val edited = InlineGrammar.editBody("@시음", "@시음\n", forms)

        assertEquals("@시음\n#바틀명:텍스트 \n#점수:점수(5) \n", edited.body)
        assertTrue(edited.links.isEmpty())
        assertNull(edited.unseenKeyword)
    }

    @Test
    fun callingAnUnknownKeywordAsksForAForm() {
        val edited = InlineGrammar.editBody("본문\n@와인", "본문\n@와인\n", emptyList())

        assertEquals("본문\n@와인\n", edited.body)
        assertEquals("와인", edited.unseenKeyword)
    }

    @Test
    fun applyingAFormFillsTheCalledKeyword() {
        val filled = InlineGrammar.applyForm(
            "본문\n@와인\n",
            "와인",
            listOf(FieldForm("품종", FieldKind.Text)),
        )

        assertEquals("본문\n@와인\n#품종:텍스트 \n", filled)
    }

    @Test
    fun aFinishedLinkLineLeavesTheBody() {
        val edited = InlineGrammar.editBody("본문", "본문\n@방문:링크 메이저바\n", emptyList())

        assertEquals("본문\n", edited.body)
        assertEquals(listOf(LinkRef("방문", "메이저바")), edited.links)
    }

    @Test
    fun aLinkInsideABlockIsNotProse() {
        val closed = InlineGrammar.closedBlock(
            "@시음\n#바틀명:텍스트 글렌\n@방문:링크 메이저바\n\n\n끝",
        )

        requireNotNull(closed)
        assertEquals("끝", closed.body)
        assertEquals("글렌", closed.fields.single().value)
        assertEquals(listOf(LinkRef("방문", "메이저바")), closed.links)
    }

    @Test
    fun saveCanTakeABlockThatWasNotClosed() {
        val open = InlineGrammar.openBlock("서문\n@시음\n#바틀명:텍스트 글렌\n뒤")

        requireNotNull(open)
        assertEquals("시음", open.keyword)
        assertEquals("글렌", open.fields.single().value)
        assertEquals("서문\n뒤", open.body)
    }

    @Test
    fun renderWritesTheGrammarBack() {
        val fields = listOf(FilledField(FieldForm("바틀명", FieldKind.Text), "글렌그란트"))

        assertEquals("@시음\n#바틀명:텍스트 글렌그란트", InlineGrammar.render("시음", fields))
        assertEquals(
            "@시음\n#바틀명:텍스트 글렌그란트\n@방문:링크 메이저바",
            InlineGrammar.render("시음", fields, listOf(LinkRef("방문", "메이저바"))),
        )
    }
}

class PublishNoteTest {
    @Test
    fun savedNoteKeepsTheBlockAndTheFrameLink() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val block = DraftFrame.Block(
            id = "frame-tasting",
            keyword = "시음",
            fields = listOf(FilledField(com.arch.sns.core.model.FieldForm("바틀명", FieldKind.Text), "글렌그란트")),
        )
        val result = PublishPostUseCase(repository).publish(
            NoteDraft(
                title = "여름 오후",
                body = "오후의 기록",
                visibility = Visibility.Public,
                frames = listOf(block),
            ),
        )

        assertTrue(result.isSuccess)
        val saved = repository.observeFeed().first().first { it.title == "여름 오후" }
        assertEquals("오후의 기록", saved.body)
        assertEquals("시음", saved.blocks.single().keyword)
        assertEquals("글렌그란트", saved.blocks.single().fields.single().value)
        assertEquals(saved.blocks.single().id, saved.frames.single().blockId)
    }

    @Test
    fun linkingAnExistingBlockKeepsItsId() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val existing = LocalCatalog.notes().first { it.visibility == com.arch.sns.core.model.Visibility.Public }.blocks.first()
        val result = PublishPostUseCase(repository).publish(
            NoteDraft(
                title = "링크한 글",
                body = "장을 연결했다",
                visibility = Visibility.Public,
                frames = listOf(
                    DraftFrame.Block(
                        id = existing.id,
                        keyword = existing.keyword,
                        fields = existing.fields,
                        linked = true,
                    ),
                ),
            ),
        )

        assertTrue(result.isSuccess)
        val saved = repository.observeFeed().first().first { it.title == "링크한 글" }
        assertEquals(existing.id, saved.blocks.single().id)
        assertEquals(existing.id, saved.frames.single().blockId)
    }

    @Test
    fun aPrivateBlockBecomesPublicWhenAPublicPostLinksIt() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val secret = DraftFrame.Block(
            id = "frame-secret",
            keyword = "시음",
            fields = listOf(FilledField(FieldForm("바틀명", FieldKind.Text), "비밀 병")),
        )
        assertTrue(
            PublishPostUseCase(repository).publish(
                NoteDraft(title = "비공개 원본", body = "아직 비공개", visibility = Visibility.Private, frames = listOf(secret)),
            ).isSuccess,
        )
        val origin = repository.observeFeed().first().first { it.title == "비공개 원본" }
        val blockId = origin.blocks.single().id
        assertEquals(Visibility.Private, origin.visibility)
        assertEquals(Visibility.Private, origin.blocks.single().visibility)

        assertTrue(
            PublishPostUseCase(repository).publish(
                NoteDraft(
                    title = "공개로 연결",
                    body = "장을 넣었다",
                    visibility = Visibility.Public,
                    frames = listOf(secret.copy(id = blockId, linked = true)),
                ),
            ).isSuccess,
        )

        val posts = repository.observeFeed().first()
        val originAfter = posts.first { it.id == origin.id }
        val linked = posts.first { it.title == "공개로 연결" }
        assertEquals(Visibility.Private, originAfter.visibility)
        assertEquals(Visibility.Public, originAfter.blocks.single().visibility)
        assertEquals(Visibility.Public, linked.visibility)
        assertEquals(blockId, linked.blocks.single().id)
        assertEquals(Visibility.Public, linked.blocks.single().visibility)
    }

    @Test
    fun linkingAPrivateBlockOntoAPrivatePostLeavesItPrivate() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val secret = DraftFrame.Block(
            id = "frame-secret",
            keyword = "시음",
            fields = listOf(FilledField(FieldForm("바틀명", FieldKind.Text), "비밀 병")),
        )
        assertTrue(
            PublishPostUseCase(repository).publish(
                NoteDraft(title = "비공개 원본", body = "아직 비공개", visibility = Visibility.Private, frames = listOf(secret)),
            ).isSuccess,
        )
        val blockId = repository.observeFeed().first().first { it.title == "비공개 원본" }.blocks.single().id
        assertTrue(
            PublishPostUseCase(repository).publish(
                NoteDraft(
                    title = "또 비공개",
                    body = "같은 블록",
                    visibility = Visibility.Private,
                    frames = listOf(secret.copy(id = blockId, linked = true)),
                ),
            ).isSuccess,
        )

        val posts = repository.observeFeed().first()
        assertEquals(Visibility.Private, posts.first { it.title == "비공개 원본" }.blocks.single().visibility)
        assertEquals(Visibility.Private, posts.first { it.title == "또 비공개" }.visibility)
        assertEquals(Visibility.Private, posts.first { it.title == "또 비공개" }.blocks.single().visibility)
    }

    @Test
    fun emptyNoteIsRejected() = runTest {
        val repository = SocialRepositoryImpl(InMemorySocialStore())
        val result = PublishPostUseCase(repository).publish(
            NoteDraft(title = " ", body = "", visibility = Visibility.Public, frames = emptyList()),
        )
        assertTrue(result.isFailure)
    }
}
