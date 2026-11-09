package com.arch.sns.core.domain.grammar

import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.rules.ValueResult
import com.arch.sns.core.domain.rules.Values
import org.junit.Assert.assertEquals
import org.junit.Test

/** 양식이 표 안의 키도 기억한다(2026-11-05). */
class TableKeysTest {
    private val info = TemplateField("정보", FieldType.Table(2, 4), listOf("크기", "무게", "연도", "작가"))

    @Test
    fun templateLineFillsTableKeys() {
        assertEquals(
            listOf("#정보:테이블(2*4) 크기=(), 무게=(), 연도=(), 작가=()"),
            Grammar.templateLines(listOf(info)),
        )
        assertEquals(listOf("#이름:텍스트 "), Grammar.templateLines(listOf(TemplateField("이름", FieldType.Text))))
    }

    @Test
    fun readsTableKeysFromValue() {
        assertEquals(listOf("크기", "무게"), Grammar.tableKeysOf("크기=(32cm), 무게=()"))
        assertEquals(listOf("산지"), Grammar.tableKeysOf("산지=(스코틀랜드, 스페이사이드)"))
        assertEquals(emptyList<String>(), Grammar.tableKeysOf(""))
    }

    @Test
    fun emptyTemplatePairsAreAnEmptyValueButPartlyFilledStay() {
        val type = FieldType.Table(2, 4)
        assertEquals(ValueResult.Ok(FieldValue.Empty), Values.parse(type, info.startRaw))
        val partly = Values.parse(type, "크기=(32cm), 무게=(), 연도=(), 작가=()")
        assertEquals(
            ValueResult.Ok(FieldValue.Pairs(listOf("크기" to "32cm", "무게" to "", "연도" to "", "작가" to ""))),
            partly,
        )
    }
}
