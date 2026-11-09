package com.arch.sns.core.data

import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Visibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteDraftJsonTest {
    @Test
    fun roundTripKeepsTheNoteAndItsLinks() {
        val draft = NoteDraft(
            title = "오후",
            body = "한 줄\n\"인용\"",
            visibility = Visibility.Private,
            frames = listOf(
                DraftFrame.Photo("photo-1", "composer_hero"),
                DraftFrame.Block(
                    id = "link-majorbar",
                    keyword = "방문",
                    fields = listOf(
                        FilledField(FieldForm("이름", FieldKind.Text), "메이저바"),
                        FilledField(FieldForm("점수", FieldKind.Score, scoreMax = 5), "4.5"),
                        FilledField(FieldForm("가격", FieldKind.Currency, unit = "원"), "12000"),
                        FilledField(FieldForm("표", FieldKind.Table, rows = 2, cols = 4), ""),
                    ),
                    linked = true,
                ),
            ),
        )
        val links = listOf("inline-시음-1" to "시음")

        val stored = NoteDraftJson.decode(
            NoteDraftJson.encode(draft, links, mode = "Block", source = "draft"),
        )

        requireNotNull(stored)
        assertEquals(draft, stored.draft)
        assertEquals(links, stored.links)
        assertEquals("Block", stored.mode)
        assertEquals("draft", stored.source)
    }

    @Test
    fun plainTextIsNotANote() {
        assertNull(NoteDraftJson.decode("오후의 기록"))
    }
}
