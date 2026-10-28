package com.arch.sns.core.data

import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import org.junit.Assert.assertEquals
import org.junit.Test

class CuratorFormsTest {
    @Test
    fun absorbAddsOnlyMissingKeys() {
        val forms = CuratorForms(
            "me",
            listOf(CuratorForm("me", "시음", listOf(FieldForm("바틀명", FieldKind.Text)))),
        )

        forms.absorb(
            "시음",
            listOf(
                FieldForm("바틀명", FieldKind.Number),
                FieldForm("점수", FieldKind.Score, scoreMax = 5),
            ),
        )

        val saved = forms.all().single()
        assertEquals(FieldKind.Text, saved.fields.first { it.key == "바틀명" }.kind)
        assertEquals(FieldKind.Score, saved.fields.first { it.key == "점수" }.kind)
    }

    @Test
    fun absorbCreatesAFormForANewKeyword() {
        val forms = CuratorForms("me", emptyList())

        forms.absorb("와인", listOf(FieldForm("품종", FieldKind.Text)))

        assertEquals(listOf("품종"), forms.all().single().fields.map { it.key })
    }
}
