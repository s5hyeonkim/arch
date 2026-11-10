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
    }

    @Test
    fun keywordStillStartsWithLetter() {
        assertEquals(NameError.BadStart, Names.check("2차"))
        assertNull(Names.check("시음"))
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
        assertEquals("2025/04/03", Values.typingDate("2025/04/039", true))
    }
}
