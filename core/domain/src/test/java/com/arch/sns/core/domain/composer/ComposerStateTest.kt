package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.domain.rules.BlockProblem
import com.arch.sns.core.domain.rules.PostProblem
import com.arch.sns.core.domain.rules.RawField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerStateTest {

    private val tasting = Template(
        ownerId = UserId("me"),
        keyword = "시음",
        fields = listOf(
            TemplateField("바틀명", FieldType.Text),
            TemplateField("점수", FieldType.Score(5)),
        ),
    )

    @Test
    fun newlineAfterCommittedAtLineStillFillsTheTemplate() {
        val started = ComposerState(templates = listOf(tasting))
        val result = Composer.reduce(started, ComposerEvent.EditBody("@시음 글렌\n"))
        assertTrue(result.state.body.contains("#바틀명:텍스트"))
        assertTrue(result.state.body.contains("#점수:점수(5)"))
    }

    @Test
    fun scenario1_templateLinesFillOnNewline() {
        val started = ComposerState(templates = listOf(tasting), body = "@시음 글렌")
        val result = Composer.reduce(started, ComposerEvent.EditBody("@시음 글렌\n"))
        assertTrue(result.state.body.contains("#바틀명:텍스트"))
        assertTrue(result.state.body.contains("#점수:점수(5)"))
        assertTrue(result.effects.isEmpty())
    }

    @Test
    fun scenario2_unknownKeywordAddsNoLinesAndNoSheet() {
        val started = ComposerState(templates = listOf(tasting), body = "@요리 파스타")
        val result = Composer.reduce(started, ComposerEvent.EditBody("@요리 파스타\n"))
        assertTrue(result.effects.isEmpty())
        assertEquals("@요리 파스타\n", result.state.body)
    }

    @Test
    fun scenario3_blankLinesShowNoticeThenSettle() {
        val open = ComposerState(templates = listOf(tasting))
        val closed = Composer.reduce(
            open,
            ComposerEvent.EditBody(
                """
                @시음 글렌그란트
                #바틀명:텍스트 글렌그란트
                #점수:점수(5) 4.5

                다음 문장
                """.trimIndent() + "\n",
            ),
        )
        assertTrue(closed.state.pending is Pending.Notice)
        assertTrue(closed.effects.contains(ComposerEffect.ShowPublishNotice))
        assertFalse("@시음" in closed.state.body)
        assertTrue("다음 문장" in closed.state.body)
        assertTrue(closed.state.locked)
        // 안내를 기다리지 않고 장 줄에 바로(흐리게) 들어간다
        assertEquals(true, (closed.state.frames.single() as DraftFrame.PublishedBlock).pending)

        val settled = Composer.reduce(closed.state, ComposerEvent.NoticeElapsed)
        assertEquals(false, (settled.state.frames.single() as DraftFrame.PublishedBlock).pending)
        assertEquals(null, settled.state.pending)
        assertEquals(1, settled.state.frames.size)
        val block = settled.state.frames.single() as DraftFrame.PublishedBlock
        assertEquals("시음", block.keyword)
        assertEquals("글렌그란트", block.title)
        assertEquals(1, settled.state.bodyLinks.size)
    }

    @Test
    fun scenario4_undoRestoresBodyWithoutFrame() {
        val pending = pendingState()
        val undone = Composer.reduce(pending, ComposerEvent.UndoNotice)
        assertEquals(null, undone.state.pending)
        assertTrue(undone.state.frames.isEmpty())
        assertTrue("@시음" in undone.state.body)
    }

    @Test
    fun scenario6_invalidScoreKeepsGrammarAndProblems() {
        val open = ComposerState(templates = listOf(tasting))
        val bad = Composer.reduce(
            open,
            ComposerEvent.EditBody(
                """
                @시음 글렌
                #점수:점수(5) 6

                다음
                """.trimIndent() + "\n",
            ),
        )
        assertEquals(null, bad.state.pending)
        assertTrue(bad.state.problems.isNotEmpty())
        assertTrue("@시음" in bad.state.body)
        assertTrue(bad.effects.isEmpty())
    }

    @Test
    fun scenario7_missingTitleMarksTheTitleWithoutAsking() {
        val open = ComposerState(templates = listOf(tasting))
        val asked = Composer.reduce(
            open,
            ComposerEvent.EditBody(
                """
                @시음
                #바틀명:텍스트 글렌

                다음
                """.trimIndent() + "\n",
            ),
        )
        assertEquals(null, asked.state.pending)
        assertTrue(asked.effects.isEmpty())
        assertTrue(BlockProblem.TitleMissing in asked.state.problems)
        assertTrue("@시음" in asked.state.body)
        assertTrue(asked.state.frames.isEmpty())
    }

    @Test
    fun missingTitleInBlockModeKeepsTheCardOnceAndMarksTheTitle() {
        val card = ComposerState(
            templates = listOf(tasting),
            mode = WritingMode.Block,
            body = "본문",
            editing = EditingBlock("시음", "", listOf(RawField("바틀명", "텍스트", "글렌"))),
        )
        val closed = Composer.reduce(card, ComposerEvent.CloseEditingBlock)
        assertEquals(null, closed.state.pending)
        assertTrue(closed.effects.isEmpty())
        assertTrue(BlockProblem.TitleMissing in closed.state.problems)
        assertEquals("시음", closed.state.editing?.keyword)
        assertEquals("본문", closed.state.body)
    }

    @Test
    fun scenario16_noticeTakesTextButBlocksOtherActions() {
        val pending = pendingState()
        val titled = Composer.reduce(pending, ComposerEvent.SetTitle("제목"))
        assertEquals("제목", titled.state.title)
        assertTrue(titled.state.pending is Pending.Notice)
        for (event in listOf(
            ComposerEvent.SetMode(WritingMode.Block),
            ComposerEvent.AddPhoto("p1", "file:///a.jpg"),
            ComposerEvent.PublishPost,
            ComposerEvent.StartNewBlock("b", "방문"),
        )) {
            val blocked = Composer.reduce(pending, event)
            assertEquals(event.toString(), pending, blocked.state)
            assertTrue(blocked.effects.isEmpty())
        }
    }

    @Test
    fun typingDuringNoticeIsKeptOnSettleAndOnUndo() {
        val pending = pendingState()
        val typed = Composer.reduce(pending, ComposerEvent.EditBody(pending.body + "\n이어 쓴 글")).state
        assertTrue(typed.pending is Pending.Notice)
        assertTrue(typed.body.endsWith("이어 쓴 글"))

        val settled = Composer.reduce(typed, ComposerEvent.NoticeElapsed).state
        assertEquals(1, settled.frames.size)
        assertTrue(settled.body.endsWith("이어 쓴 글"))

        val undone = Composer.reduce(typed, ComposerEvent.UndoNotice).state
        assertTrue(undone.frames.isEmpty())
        assertTrue("@시음 글렌그란트" in undone.body)
        assertTrue(undone.body.endsWith("이어 쓴 글"))
    }

    @Test
    fun undoInBlockModeReopensTheCardWithoutDuplicatingBody() {
        val open = ComposerState(
            templates = listOf(tasting),
            mode = WritingMode.Block,
            body = "본문",
            editing = EditingBlock("시음", "글렌", listOf(RawField("바틀명", "텍스트", "글렌"), RawField("점수", "점수(5)", "4"))),
        )
        val pending = Composer.reduce(open, ComposerEvent.CloseEditingBlock).state
        assertTrue(pending.pending is Pending.Notice)
        val undone = Composer.reduce(pending, ComposerEvent.UndoNotice).state
        assertEquals("글렌", undone.editing?.title)
        assertEquals("본문", undone.body)
    }

    @Test
    fun emptyPostCannotPublish() {
        val result = Composer.reduce(ComposerState(), ComposerEvent.PublishPost)
        assertEquals(listOf(PostProblem.Empty), result.state.postProblems)
        assertFalse(result.state.publishing)
    }

    @Test
    fun titleOnlyPublishesWithEffect() {
        val result = Composer.reduce(ComposerState(title = "제목만"), ComposerEvent.PublishPost)
        assertTrue(result.state.postProblems.isEmpty())
        assertTrue(result.state.publishing)
        assertEquals(listOf(ComposerEffect.Publish), result.effects)
    }

    @Test
    fun scenario8_duplicateNameAsksThenLink() {
        val open = ComposerState(
            templates = listOf(tasting),
            ownedBlocks = listOf(OwnedBlock("blk_mine_1", "시음", "글렌그란트")),
        )
        val asked = Composer.reduce(
            open,
            ComposerEvent.EditBody(
                """
                @시음 글렌그란트
                #바틀명:텍스트 글렌그란트
                #점수:점수(5) 4.5

                다음
                """.trimIndent() + "\n",
            ),
        )
        assertTrue(asked.state.pending is Pending.DuplicateName)
        assertTrue(asked.effects.any { it is ComposerEffect.AskDuplicateName })
        val linked = Composer.reduce(asked.state, ComposerEvent.ResolveDuplicateLink)
        assertEquals(null, linked.state.pending)
        assertTrue(linked.state.frames.any { it is DraftFrame.LinkedBlock && it.blockId == "blk_mine_1" })
    }

    @Test
    fun sameNameUnderAnotherParentIsANewRecordWithoutAsking() {
        // 같은 기록은 분류·타이틀·상위가 같은 것(2026-11-16). 상위가 다르면 묻지 않고 새 기록, 서버 이름 검사는 asRecord로 넘는다.
        val body = "@시음 글렌그란트\n#바틀명:텍스트 글렌그란트\n#지역:상위 @지역 종로\n\n다음\n"
        fun open(parent: String) = ComposerState(
            templates = listOf(tasting),
            ownedBlocks = listOf(OwnedBlock("blk_mine_1", "시음", "글렌그란트", parentId = "p1")),
            blockRefs = mapOf("@지역 종로" to com.arch.sns.core.domain.model.FieldValue.BlockRef("@지역 종로", blockId = parent)),
        )
        val other = Composer.reduce(open("p2"), ComposerEvent.EditBody(body))
        assertTrue(other.state.pending !is Pending.DuplicateName)
        assertTrue(other.effects.none { it is ComposerEffect.AskDuplicateName })
        assertTrue(other.state.frames.filterIsInstance<DraftFrame.PublishedBlock>().single().asRecord)
        val same = Composer.reduce(open("p1"), ComposerEvent.EditBody(body))
        assertTrue(same.state.pending is Pending.DuplicateName)
    }

    @Test
    fun scenario8_duplicateNameAddsAsSameRecord() {
        val open = ComposerState(
            templates = listOf(tasting),
            ownedBlocks = listOf(OwnedBlock("blk_mine_1", "시음", "글렌그란트")),
        )
        val asked = Composer.reduce(
            open,
            ComposerEvent.EditBody(
                """
                @시음 글렌그란트
                #바틀명:텍스트 글렌그란트
                #점수:점수(5) 4.5

                다음
                """.trimIndent() + "\n",
            ),
        )
        val added = Composer.reduce(asked.state, ComposerEvent.ResolveDuplicateRecord("시음", "글렌그란트"))
        assertTrue(added.state.pending is Pending.Notice)
        val frame = added.state.frames.filterIsInstance<DraftFrame.PublishedBlock>().single()
        assertTrue(frame.asRecord)
        assertEquals("글렌그란트", frame.title)
        // 발행 뒤 서버가 물은 경우: 이름이 같은 새 블록 장을 같은 기록으로 표시만 한다.
        val plain = added.state.copy(pending = null, frames = added.state.frames.map { (it as? DraftFrame.PublishedBlock)?.copy(asRecord = false) ?: it })
        val marked = Composer.reduce(plain, ComposerEvent.ResolveDuplicateRecord("시음", "글렌그란트"))
        assertTrue(marked.state.frames.filterIsInstance<DraftFrame.PublishedBlock>().single().asRecord)
    }

    @Test
    fun scenario8_duplicateNameRenameMarksTheTitle() {
        val open = ComposerState(
            templates = listOf(tasting),
            ownedBlocks = listOf(OwnedBlock("blk_mine_1", "시음", "글렌그란트")),
        )
        val asked = Composer.reduce(
            open,
            ComposerEvent.EditBody(
                """
                @시음 글렌그란트
                #바틀명:텍스트 글렌그란트
                #점수:점수(5) 4.5

                다음
                """.trimIndent() + "\n",
            ),
        )
        val rename = Composer.reduce(asked.state, ComposerEvent.ResolveDuplicateRename)
        assertEquals(null, rename.state.pending)
        assertTrue(rename.effects.isEmpty())
        assertEquals(listOf<BlockProblem>(BlockProblem.TitleTaken), rename.state.problems)
        assertTrue("@시음 글렌그란트" in rename.state.body)
    }

    @Test
    fun photoUploadingThenReady() {
        val added = Composer.reduce(ComposerState(), ComposerEvent.AddPhoto("p1", "file:///tmp/a.jpg"))
        assertTrue(added.state.photosUploading)
        assertEquals(listOf(ComposerEffect.UploadPhoto("p1", "file:///tmp/a.jpg")), added.effects)
        val ready = Composer.reduce(
            added.state,
            ComposerEvent.PhotoReady("p1", "users/u1/posts/post1/p1.jpg"),
        )
        assertFalse(ready.state.photosUploading)
        val photo = ready.state.frames.filterIsInstance<DraftFrame.Photo>().single()
        assertEquals("users/u1/posts/post1/p1.jpg", photo.storagePath)
        assertFalse(photo.uploading)
    }

    @Test
    fun photoFailedStaysForRetry() {
        val added = Composer.reduce(ComposerState(), ComposerEvent.AddPhoto("p1", "file:///tmp/a.jpg"))
        val failed = Composer.reduce(added.state, ComposerEvent.PhotoFailed("p1", "upload_failed"))
        val photo = failed.state.frames.filterIsInstance<DraftFrame.Photo>().single()
        assertTrue(photo.uploadFailed)
        assertFalse(photo.uploading)
        assertFalse(failed.state.awaitingUpload)
        val retry = Composer.reduce(failed.state, ComposerEvent.RetryPhoto("p1"))
        assertTrue(retry.state.photosUploading)
        assertEquals(listOf(ComposerEffect.UploadPhoto("p1", "file:///tmp/a.jpg")), retry.effects)
    }

    @Test
    fun publishOnEmptyStaysWithProblem() {
        val result = Composer.reduce(ComposerState(), ComposerEvent.PublishPost)
        assertEquals(listOf(PostProblem.Empty), result.state.postProblems)
        assertTrue(result.effects.isEmpty())
    }

    @Test
    fun publishTreatsTheOpenInlineBlockAsClosedWithoutNotice() {
        val state = ComposerState(
            title = "글",
            templates = listOf(tasting),
            body = "앞 문장\n@시음 글렌\n#바틀명:텍스트 글렌그란트\n#점수:점수(5) 4",
        )
        val result = Composer.reduce(state, ComposerEvent.PublishPost)
        assertEquals(listOf(ComposerEffect.Publish), result.effects)
        assertEquals(null, result.state.pending)
        assertEquals("앞 문장", result.state.body)
        assertEquals("글렌", (result.state.frames.single() as DraftFrame.PublishedBlock).title)
    }

    @Test
    fun publishWithAWrongOpenBlockDoesNotPublish() {
        val state = ComposerState(
            title = "글",
            templates = listOf(tasting),
            body = "@시음 글렌\n#점수:점수(5) 6",
        )
        val result = Composer.reduce(state, ComposerEvent.PublishPost)
        assertFalse(result.effects.contains(ComposerEffect.Publish))
        assertTrue(result.state.problems.isNotEmpty())
        assertTrue(result.state.frames.isEmpty())
    }

    @Test
    fun addedFramesGoToTheEndEvenWhileViewingOne() {
        val frames = listOf(DraftFrame.Photo("a", "1"), DraftFrame.Photo("b", "2"))
        val state = ComposerState(frames = frames, current = 0)
        val added = Composer.reduce(state, ComposerEvent.AddPhoto("c", "file:///c.jpg")).state
        assertEquals(listOf("a", "b", "c"), added.frames.map { it.id })
    }

    @Test
    fun tenPhotosAtMost() {
        var state = ComposerState()
        repeat(11) { state = Composer.reduce(state, ComposerEvent.AddPhoto("p$it", "file:///$it.jpg")).state }
        assertEquals(10, state.photoCount)
    }

    @Test
    fun reopenPublishedPutsGrammarAtTheEnd() {
        val block = DraftFrame.PublishedBlock("b1", "시음", "글렌", emptyList())
        val state = ComposerState(title = "글", body = "본문", frames = listOf(block), current = 0, templates = listOf(tasting))
        val editing = Composer.reduce(state, ComposerEvent.ReopenPublished("b1")).state
        assertTrue(editing.body.endsWith("@시음 글렌"))
        assertEquals(null, editing.current)
    }

    @Test
    fun blockModeOpensTheCardAfterKeywordAndSpace() {
        val typing = Composer.reduce(
            ComposerState(templates = listOf(tasting), mode = WritingMode.Block),
            ComposerEvent.EditBody("@시"),
        ).state
        assertEquals(null, typing.editing)

        val opened = Composer.reduce(typing.copy(body = "@시음"), ComposerEvent.EditBody("@시음 "))
        assertEquals("시음", opened.state.editing?.keyword)
        assertEquals(listOf("바틀명", "점수"), opened.state.editing?.fields?.map { it.key })
        assertEquals("", opened.state.body)
        assertTrue(opened.effects.isEmpty())
    }

    @Test
    fun blockModeUnknownKeywordOpensAnEmptyCard() {
        val opened = Composer.reduce(
            ComposerState(templates = listOf(tasting), mode = WritingMode.Block, body = "@요리"),
            ComposerEvent.EditBody("@요리 "),
        )
        assertEquals("요리", opened.state.editing?.keyword)
        assertTrue(opened.state.editing?.fields.isNullOrEmpty())
        assertTrue(opened.effects.isEmpty())
    }

    @Test
    fun keywordSuggestionInInlineReplacesTheTypedAt() {
        val state = ComposerState(templates = listOf(tasting), body = "앞\n@시")
        val next = Composer.reduce(state, ComposerEvent.StartNewBlock("b", "시음")).state
        assertEquals(WritingMode.Inline, next.mode)
        // 엔터 없이 양식 줄까지 바로 들어간다
        assertEquals("앞\n@시음 \n#바틀명:텍스트 \n#점수:점수(5) ", next.body)
        assertEquals(null, next.editing)

        // 치던 줄이 가운데 있어도 그 줄을 바꾼다
        val middle = ComposerState(body = "앞\n@요\n뒤")
        val replaced = Composer.reduce(middle, ComposerEvent.StartNewBlock("b", "요리", atLine = 1)).state
        assertEquals("앞\n@요리 \n뒤", replaced.body)

        // 블록 모드면 그 줄을 지우고 카드를 연다
        val block = ComposerState(templates = listOf(tasting), mode = WritingMode.Block, body = "앞\n@시")
        val card = Composer.reduce(block, ComposerEvent.StartNewBlock("b", "시음", atLine = 1)).state
        assertEquals("앞", card.body)
        assertEquals(listOf("바틀명", "점수"), card.editing?.fields?.map { it.key })
    }

    @Test
    fun erasingTheAtDropsTheBlockKeyLinesButRenamingKeepsThem() {
        val state = ComposerState(templates = listOf(tasting), body = "앞\n@시")
        val opened = Composer.reduce(state, ComposerEvent.StartNewBlock("b", "시음")).state
        assertEquals("앞\n@시음 \n#바틀명:텍스트 \n#점수:점수(5) ", opened.body)
        val filled = opened.copy(body = "앞\n@시음 \n#바틀명:텍스트 글렌피딕\n#점수:점수(5) ")

        // 키워드만 바꾸면 칸 줄은 그대로(블록 복사)
        val renamed = Composer.reduce(filled, ComposerEvent.EditBody("앞\n@요리 \n#바틀명:텍스트 글렌피딕\n#점수:점수(5) ")).state
        assertEquals("앞\n@요리 \n#바틀명:텍스트 글렌피딕\n#점수:점수(5) ", renamed.body)

        // `@`만 남겨도 그대로
        val bare = Composer.reduce(filled, ComposerEvent.EditBody("앞\n@\n#바틀명:텍스트 글렌피딕\n#점수:점수(5) ")).state
        assertEquals("앞\n@\n#바틀명:텍스트 글렌피딕\n#점수:점수(5) ", bare.body)

        // `@`까지 지우면 칸 줄을 모두(값을 적은 줄도) 지운다
        val erased = Composer.reduce(filled, ComposerEvent.EditBody("앞\n\n#바틀명:텍스트 글렌피딕\n#점수:점수(5) ")).state
        assertEquals("앞\n", erased.body)
        val erasedTyped = Composer.reduce(filled, ComposerEvent.EditBody("앞\n시음 \n#바틀명:텍스트 글렌피딕\n#점수:점수(5) ")).state
        assertEquals("앞\n시음 ", erasedTyped.body)

        // 한 글자씩 지워 `@`만 남은 뒤 `@`를 지워도 지운다
        val onlyAt = filled.copy(body = "앞\n@\n#바틀명:텍스트 글렌피딕\n#점수:점수(5) ")
        val gone = Composer.reduce(onlyAt, ComposerEvent.EditBody("앞\n\n#바틀명:텍스트 글렌피딕\n#점수:점수(5) ")).state
        assertEquals("앞\n", gone.body)
    }

    @Test
    fun pickingAnExistingBlockWhileTitlingLinksIt() {
        val fields = listOf(RawField("바틀명", "텍스트", "글렌피딕"))
        val inline = ComposerState(templates = listOf(tasting), body = "앞\n@시음 글")
        val linked = Composer.reduce(inline, ComposerEvent.LinkInsteadOfNew("blk_1", "시음", "글렌피딕 12년", fields)).state
        assertEquals("앞", linked.body)
        assertEquals("blk_1", (linked.frames.single() as DraftFrame.LinkedBlock).blockId)

        val block = ComposerState(
            templates = listOf(tasting),
            mode = WritingMode.Block,
            editing = EditingBlock("시음", "글", emptyList()),
        )
        val linked2 = Composer.reduce(block, ComposerEvent.LinkInsteadOfNew("blk_1", "시음", "글렌피딕 12년", fields)).state
        assertEquals(null, linked2.editing)
        assertEquals(1, linked2.frames.size)
    }

    @Test
    fun publishWaitsUntilPhotosUploaded() {
        val added = Composer.reduce(ComposerState(title = "글"), ComposerEvent.AddPhoto("p1", "file:///tmp/a.jpg"))
        val waiting = Composer.reduce(added.state, ComposerEvent.PublishPost)
        assertTrue(waiting.state.awaitingUpload)
        assertFalse(waiting.state.publishing)
        assertTrue(waiting.effects.isEmpty())
        val sent = Composer.reduce(waiting.state, ComposerEvent.PhotoReady("p1", "users/u/p1.jpg"))
        assertTrue(sent.state.publishing)
        assertEquals(listOf(ComposerEffect.Publish), sent.effects)
    }

    @Test
    fun modeToggleMovesTheOpenBlockBothWays() {
        val inline = ComposerState(
            body = """
                앞에서
                @시음 글렌
                #바틀명:텍스트 글렌그란트
                #점수:점수(5) 4.5
                뒤에서
            """.trimIndent(),
        )
        val block = Composer.reduce(inline, ComposerEvent.SetMode(WritingMode.Block)).state
        assertEquals(WritingMode.Block, block.mode)
        assertEquals("시음", block.editing?.keyword)
        assertEquals("글렌", block.editing?.title)
        assertEquals("글렌그란트", block.editing?.fields?.first()?.raw)
        assertFalse(block.body.contains("@시음"))
        assertTrue(block.body.contains("앞에서"))
        assertTrue(block.body.contains("뒤에서"))

        val back = Composer.reduce(block, ComposerEvent.SetMode(WritingMode.Inline)).state
        assertEquals(WritingMode.Inline, back.mode)
        assertEquals(null, back.editing)
        assertTrue(back.body.contains("@시음 글렌"))
        assertTrue(back.body.contains("#바틀명:텍스트 글렌그란트"))
        assertTrue(back.body.contains("#점수:점수(5) 4.5"))
    }

    @Test
    fun blockModeCanAddAndRemoveFields() {
        val open = Composer.reduce(
            ComposerState(templates = listOf(tasting), mode = WritingMode.Block),
            ComposerEvent.StartNewBlock("b1", "시음"),
        ).state
        assertEquals(2, open.editing?.fields?.size)
        val added = Composer.reduce(open, ComposerEvent.AddField("캐스크", "텍스트", "1st fill"))
        assertEquals(3, added.state.editing?.fields?.size)
        assertEquals("캐스크", added.state.editing?.fields?.last()?.key)
        assertEquals("1st fill", added.state.editing?.fields?.last()?.raw)
        val removed = Composer.reduce(added.state, ComposerEvent.RemoveField(0))
        assertEquals(2, removed.state.editing?.fields?.size)
        assertEquals("점수", removed.state.editing?.fields?.first()?.key)
        val dup = Composer.reduce(removed.state, ComposerEvent.AddField("점수", "텍스트"))
        assertEquals(2, dup.state.editing?.fields?.size)
    }

    @Test
    fun typingAtKeywordInBlockModeOpensTheEditor() {
        val result = Composer.reduce(
            ComposerState(templates = listOf(tasting), mode = WritingMode.Block),
            ComposerEvent.EditBody("@시음 글렌\n"),
        )
        assertEquals("시음", result.state.editing?.keyword)
        assertEquals("글렌", result.state.editing?.title)
        assertEquals(2, result.state.editing?.fields?.size)
        assertFalse(result.state.body.contains("@시음"))
    }

    @Test
    fun closedGrammarPublishesEvenInBlockMode() {
        val closed = Composer.reduce(
            ComposerState(templates = listOf(tasting), mode = WritingMode.Block),
            ComposerEvent.EditBody(
                """
                @시음 글렌그란트
                #바틀명:텍스트 글렌그란트
                #점수:점수(5) 4.5

                다음 문장
                """.trimIndent() + "\n",
            ),
        )
        assertTrue(closed.state.pending is Pending.Notice)
        assertTrue(closed.effects.contains(ComposerEffect.ShowPublishNotice))
        assertTrue("다음 문장" in closed.state.body)
    }

    @Test
    fun startNewBlockWithoutTemplateOpensAnEmptyCard() {
        val result = Composer.reduce(
            ComposerState(mode = WritingMode.Block),
            ComposerEvent.StartNewBlock("b1", "요리"),
        )
        assertEquals(WritingMode.Block, result.state.mode)
        assertEquals("요리", result.state.editing?.keyword)
        assertTrue(result.state.editing?.fields.isNullOrEmpty())
        assertTrue(result.effects.isEmpty())
    }

    @Test
    fun saveTemplateFillsEmptyEditingBlock() {
        val open = Composer.reduce(ComposerState(mode = WritingMode.Block), ComposerEvent.StartNewBlock("b1", "시음")).state
        val saved = Composer.reduce(open, ComposerEvent.SaveTemplate("시음", tasting.fields)).state
        assertEquals(2, saved.editing?.fields?.size)
        assertEquals("바틀명", saved.editing?.fields?.first()?.key)
        assertEquals("점수", saved.editing?.fields?.last()?.key)
        assertFalse(saved.body.contains("#바틀명"))
    }

    @Test
    fun blockButtonKeepsTheCurrentMode() {
        // 인라인이면 모드를 바꾸지 않고 본문 끝에 `@` 줄(키워드 검색 목록이 뜸)
        val inline = Composer.reduce(ComposerState(body = "본문"), ComposerEvent.OpenBlankBlock).state
        assertEquals(WritingMode.Inline, inline.mode)
        assertEquals("본문\n@", inline.body)
        assertEquals(null, inline.editing)

        val opened = Composer.reduce(ComposerState(body = "본문", mode = WritingMode.Block), ComposerEvent.OpenBlankBlock).state
        assertEquals(WritingMode.Block, opened.mode)
        assertEquals("", opened.editing?.keyword)
        assertEquals("본문", opened.body)

        val again = Composer.reduce(opened, ComposerEvent.OpenBlankBlock).state
        assertEquals(opened, again)
    }

    @Test
    fun choosingTheKeywordFillsTheTemplateOrLeavesItEmpty() {
        val opened = Composer.reduce(ComposerState(templates = listOf(tasting), mode = WritingMode.Block), ComposerEvent.OpenBlankBlock).state
        val known = Composer.reduce(opened, ComposerEvent.SetBlockKeyword("@시음"))
        assertEquals("시음", known.state.editing?.keyword)
        assertEquals(listOf("바틀명", "점수"), known.state.editing?.fields?.map { it.key })
        assertTrue(known.effects.isEmpty())

        val unknown = Composer.reduce(opened, ComposerEvent.SetBlockKeyword("요리"))
        assertTrue(unknown.effects.isEmpty())
        assertEquals("요리", unknown.state.editing?.keyword)
        assertTrue(unknown.state.editing?.fields.isNullOrEmpty())
    }

    @Test
    fun closingWithoutAKeywordMarksTheKeyword() {
        val opened = Composer.reduce(ComposerState(mode = WritingMode.Block), ComposerEvent.OpenBlankBlock).state
        val closed = Composer.reduce(opened, ComposerEvent.CloseEditingBlock).state
        assertEquals(null, closed.pending)
        assertTrue(closed.problems.isNotEmpty())
        assertTrue(closed.problems.all { it is BlockProblem.Keyword })
        assertTrue(closed.editing != null)
    }

    @Test
    fun discardDropsTheOpenBlock() {
        val card = ComposerState(
            mode = WritingMode.Block,
            body = "본문",
            editing = EditingBlock("시음", "글렌", listOf(RawField("바틀명", "텍스트", "글렌"))),
        )
        val dropped = Composer.reduce(card, ComposerEvent.DiscardOpenBlock).state
        assertEquals(null, dropped.editing)
        assertEquals("본문", dropped.body)
        assertTrue(dropped.frames.isEmpty())

        val inline = ComposerState(body = "앞\n@시음 글렌\n#바틀명:텍스트 글렌")
        assertEquals("앞", Composer.reduce(inline, ComposerEvent.DiscardOpenBlock).state.body)
    }

    @Test
    fun discardingAReopenedBlockKeepsTheLastPublishedFrame() {
        val frame = DraftFrame.PublishedBlock("b1", "시음", "글렌", listOf(RawField("바틀명", "텍스트", "글렌")))
        val reopened = Composer.reduce(
            ComposerState(frames = listOf(frame), mode = WritingMode.Block, templates = listOf(tasting)),
            ComposerEvent.ReopenPublished("b1"),
        ).state
        val edited = Composer.reduce(reopened, ComposerEvent.UpdateField(0, "바뀐 값")).state
        val dropped = Composer.reduce(edited, ComposerEvent.DiscardOpenBlock).state
        assertEquals(null, dropped.editing)
        assertEquals(null, dropped.editingFrameId)
        assertEquals(listOf(frame), dropped.frames)
    }

    @Test
    fun keywordsThatBreakTheNameRuleDoNotOpenABlock() {
        // 2026-11-11: 종류는 숫자로 시작·숫자만이어도 됨(`@2025`). 띄어쓰기·기호만 막는다.
        val card = Composer.reduce(ComposerState(mode = WritingMode.Block), ComposerEvent.OpenBlankBlock).state
        for (bad in listOf("시 음", "a#b")) {
            val result = Composer.reduce(card, ComposerEvent.SetBlockKeyword(bad)).state
            assertEquals(bad, "", result.editing?.keyword)
            assertTrue(bad, result.problems.single() is BlockProblem.Keyword)
        }
        val okDigit = Composer.reduce(card, ComposerEvent.SetBlockKeyword("111")).state
        assertEquals("111", okDigit.editing?.keyword)
        assertTrue(okDigit.problems.isEmpty())
        val inline = ComposerState(body = "@시 음")
        assertEquals(inline, Composer.reduce(inline, ComposerEvent.StartNewBlock("b", "시 음", atLine = 0)).state)
    }

    @Test
    fun typingATitleClearsTheTitleMark() {
        val card = ComposerState(
            templates = listOf(tasting),
            mode = WritingMode.Block,
            editing = EditingBlock("시음", "", listOf(RawField("바틀명", "텍스트", "글렌"))),
        )
        val marked = Composer.reduce(card, ComposerEvent.CloseEditingBlock).state
        assertTrue(BlockProblem.TitleMissing in marked.problems)
        val typed = Composer.reduce(marked, ComposerEvent.SetBlockTitle("글")).state
        assertTrue(typed.problems.isEmpty())
    }

    @Test
    fun undoingAReopenedBlockRestoresTheFrameBeforeTheEdit() {
        val before = DraftFrame.PublishedBlock("b1", "시음", "글렌", listOf(RawField("바틀명", "텍스트", "글렌")))
        val reopened = Composer.reduce(
            ComposerState(frames = listOf(before), mode = WritingMode.Block, templates = listOf(tasting)),
            ComposerEvent.ReopenPublished("b1"),
        ).state
        val edited = Composer.reduce(reopened, ComposerEvent.UpdateField(0, "바뀐 값")).state
        val notice = Composer.reduce(edited, ComposerEvent.CloseEditingBlock).state
        val shown = notice.frames.single() as DraftFrame.PublishedBlock
        assertEquals("바뀐 값", shown.fields.first().raw)
        assertTrue(shown.pending)

        val undone = Composer.reduce(notice, ComposerEvent.UndoNotice).state
        assertEquals(listOf<DraftFrame>(before), undone.frames)
    }

    @Test
    fun newBlocksGetIdsThatNeverRepeat() {
        // 다른 글의 같은 키워드 첫 블록과 id가 겹치면 서버가 그 블록을 덮어쓴다.
        val first = Composer.reduce(pendingState(), ComposerEvent.NoticeElapsed).state.frames.single().id
        val second = Composer.reduce(pendingState(), ComposerEvent.NoticeElapsed).state.frames.single().id
        assertTrue(first.startsWith("blk_"))
        assertTrue(first != second)
    }

    @Test
    fun typingATitleAfterTheTitleMarkDoesNotPublishUntilEnter() {
        val body = "@시음\n#바틀명:텍스트 글렌\n\n다음\n"
        val marked = Composer.reduce(ComposerState(templates = listOf(tasting)), ComposerEvent.EditBody(body)).state
        assertTrue(BlockProblem.TitleMissing in marked.problems)

        // 타이틀을 치는 중: 한 글자씩 넣어도 발행되지 않는다
        val typing = Composer.reduce(marked, ComposerEvent.EditBody(marked.body.replaceFirst("@시음", "@시음 글")))
        assertEquals(null, typing.state.pending)
        assertTrue(typing.state.frames.isEmpty())
        assertTrue(typing.effects.isEmpty())

        // 엔터를 치면 그때 판단해서 닫힌다
        val entered = Composer.reduce(typing.state, ComposerEvent.EditBody(typing.state.body + "\n"))
        assertTrue(entered.state.pending is Pending.Notice)
    }

    private fun pendingState(): ComposerState {
        val open = ComposerState(templates = listOf(tasting))
        return Composer.reduce(
            open,
            ComposerEvent.EditBody(
                """
                @시음 글렌그란트
                #바틀명:텍스트 글렌그란트
                #점수:점수(5) 4.5

                다음 문장
                """.trimIndent() + "\n",
            ),
        ).state
    }

    // 인라인 블록이 열려 있는 동안 친 `@` 줄은 새 블록(양식 펼치기)이 아니라 기존 블록 링크다(2026-11-06).
    @Test
    fun atLineInsideOpenInlineBlockIsALinkNotANewBlock() {
        val open = ComposerState(templates = listOf(tasting), body = "@시음 글렌\n#바틀명:텍스트 글렌\n@시음 라프로익")
        val result = Composer.reduce(open, ComposerEvent.EditBody(open.body + "\n"))
        assertFalse(result.state.body.contains("#점수"))
        assertTrue(result.effects.contains(ComposerEffect.LookupBlock("시음", "라프로익")))
    }
}
