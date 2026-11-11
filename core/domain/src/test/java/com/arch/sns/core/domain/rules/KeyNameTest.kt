package com.arch.sns.core.domain.rules

import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.grammar.InlineAssist
import com.arch.sns.core.domain.grammar.Segment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 키 이름은 숫자로 시작해도 되지만 숫자만으로는 안 된다(2026-11-09). 키워드는 그대로 글자로 시작. */
class KeyNameTest {
    @Test
    fun keyMayStartWithDigitButNotOnlyDigits() {
        assertNull(Names.checkKey("2차"))
        assertNull(Names.checkKey("노즈2"))
        assertEquals(NameError.OnlyDigits, Names.checkKey("2024"))
        assertEquals(NameError.BadChar, Names.checkKey("2 차"))
        assertEquals(NameError.Empty, Names.checkKey(" "))
        // 키에는 괄호를 쓸 수 있다(2026-11-11). 종류에는 여전히 안 된다.
        assertNull(Names.checkKey("가격(원)"))
        assertEquals(NameError.BadChar, Names.check("가격(원)"))
        val block = Grammar.parse("@시음 글렌\n#가격(원):통화 30000\n").filterIsInstance<Segment.Block>().single()
        assertEquals("가격(원)", block.fields.single().key)
    }

    @Test
    fun keywordMayBeDigits() {
        // 종류는 숫자로 시작하거나 숫자만이어도 된다(2026-11-11).
        assertNull(Names.check("2차"))
        assertNull(Names.check("2025"))
        assertNull(Names.check("시음"))
        assertEquals(NameError.BadChar, Names.check("20 25"))
        val block = Grammar.parse("@2025 서울\n#기간 4월\n").filterIsInstance<Segment.Block>().single()
        assertEquals("2025", block.keyword)
    }

    @Test
    fun inlineFieldWithDigitKey() {
        val block = Grammar.parse("@시음 글렌\n#2차 복숭아\n").filterIsInstance<Segment.Block>().single()
        assertEquals("2차", block.fields.single().key)
        assertFalse(InlineAssist.needsKeyAfterHash("@시음 글렌\n#2차", 10))
        assertTrue(InlineAssist.needsKeyAfterHash("@시음 글렌\n#12", 10))
    }
}

class DateTypeTest {
    @Test
    fun dateTypeParsesAndFormats() {
        assertEquals(com.arch.sns.core.domain.model.FieldType.Date, com.arch.sns.core.domain.model.FieldType.parse("날짜"))
        assertEquals(com.arch.sns.core.domain.model.FieldType.Date, com.arch.sns.core.domain.model.FieldType.parse("기간"))
        val ok = Values.parse(com.arch.sns.core.domain.model.FieldType.Date, "2025.4.3") as ValueResult.Ok
        assertEquals(com.arch.sns.core.domain.model.FieldValue.Date("2025/04/03"), ok.value)
        assertTrue(Values.parse(com.arch.sns.core.domain.model.FieldType.Date, "2025.2.30") is ValueResult.Error)
        val block = Grammar.parse("@독서 데미안\n#읽은날:날짜 2025-04-03\n").filterIsInstance<Segment.Block>().single()
        assertEquals("읽은날", block.fields.single().key)
    }

    @Test
    fun typingDateAddsSlashes() {
        assertEquals("2025/", Values.typingDate("2025", true))
        assertEquals("2025", Values.typingDate("2025", false))
        assertEquals("2025/04/", Values.typingDate("2025/04", true))
        assertEquals("2025/04/03", Values.typingDate("20250403", true))
        assertEquals("2025/04/03", Values.typingDate("2025.04.03", true))
        assertEquals("2025/4/3", Values.typingDate("2025/4/3", true))
        // 기간(2026-11-11): 시작이 다 찬 뒤 숫자를 더 치면 `~`로 끝 날짜에.
        assertEquals("2025/04/03~9", Values.typingDate("2025/04/039", true))
        assertEquals("2025/04/03~2025/", Values.typingDate("2025/04/032025", true))
        assertEquals("2025/04/03~2025/04/05", Values.typingDate("2025/04/03~20250405", true))
        assertEquals("2025/04/03~", Values.typingDate("2025/04/03~", false))
    }

    @Test
    fun periodRanges() {
        assertEquals("2025/04/03", Values.date("2025.4.3"))
        assertEquals("2025/04/03~2025/04/05", Values.date("2025/04/03~2025/04/05"))
        assertEquals("2025/04/03~2025/04/05", Values.date("2025/04/03 ~ 04/05"))
        assertEquals("2025/04/03~2025/04/05", Values.date("2025/04/03~5"))
        assertEquals("2025/04/03~2025/04/05", Values.date("2025-04-03 - 2025-04-05"))
        assertEquals("2025/12/30~2026/01/02", Values.date("2025/12/30~2026/01/02"))
        assertEquals("2025/04/03", Values.date("2025/04/03~2025/04/03"))
        assertNull(Values.date("2025/04/05~2025/04/03"))
        assertNull(Values.date("2025/04/03~2025/02/30"))
        assertEquals("2025/04/03~04/05", Values.periodLabel("2025/04/03~2025/04/05"))
        assertEquals("2025/12/30~2026/01/02", Values.periodLabel("2025/12/30~2026/01/02"))
        assertEquals("2025/04/03", Values.singleDate("2025.4.3"))
        assertNull(Values.singleDate("2025/04/03~05"))
    }
}
