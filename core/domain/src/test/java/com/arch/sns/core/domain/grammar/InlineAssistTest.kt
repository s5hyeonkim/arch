package com.arch.sns.core.domain.grammar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineAssistTest {
    @Test
    fun emptyTypeOffersTheCatalog() {
        val body = "#노즈:"
        val hint = InlineAssist.hint(body, body.length)
        assertEquals(InlineAssist.types, hint.types)
        assertNull(hint.valueExample)
    }

    @Test
    fun prefixFiltersTypes() {
        val body = "#노즈:리"
        val hint = InlineAssist.hint(body, body.length)
        assertEquals(listOf("리스트"), hint.types)
        val typed = "#출처:u"
        val link = InlineAssist.hint(typed, typed.length)
        assertEquals(listOf("URL"), link.types)
        val parent = "#여행:상"
        assertEquals(listOf("상위"), InlineAssist.hint(parent, parent.length).types)
    }

    @Test
    fun decidedParentShowsTheBlockRefShape() {
        val body = "#여행:상위 "
        val hint = InlineAssist.hint(body, body.length)
        assertTrue(hint.types.isEmpty())
        assertEquals("@키워드 타이틀을 치고 고르세요", hint.valueExample)
    }

    @Test
    fun decidedLinkShowsTheUrlShape() {
        val body = "#출처:URL "
        val hint = InlineAssist.hint(body, body.length)
        assertEquals("https://example.com", hint.valueExample)
    }

    @Test
    fun decidedTypeShowsTheValueShape() {
        val body = "#노즈:리스트 "
        val hint = InlineAssist.hint(body, body.length)
        assertTrue(hint.types.isEmpty())
        assertEquals("[항목, 항목]", hint.valueExample)
    }

    @Test
    fun templateLineShowsTheValueShapeAtTheLineStart() {
        val body = "@시음\n#도수:백분율"
        val hint = InlineAssist.hint(body, body.indexOf('#'))
        assertEquals("40%", hint.valueExample)
    }

    @Test
    fun filledValueHidesTheExample() {
        val body = "#도수:백분율 40%"
        val hint = InlineAssist.hint(body, body.length)
        assertNull(hint.valueExample)
    }

    @Test
    fun tableExampleFollowsThePairCount() {
        val body = "#구성:테이블(2*4) "
        val hint = InlineAssist.hint(body, body.length)
        assertEquals("a=(1), b=(2), c=(3), d=(4)", hint.valueExample)
    }

    @Test
    fun scoreAndCurrencyExamples() {
        fun example(body: String) = InlineAssist.hint(body, body.length).valueExample
        assertEquals("4.5", example("#맛:점수(5) "))
        assertEquals("18000", example("#가격:통화(원) "))
        assertEquals("12.50", example("#가격:통화(달러) "))
    }

    @Test
    fun plainLineHasNoHint() {
        val hint = InlineAssist.hint("오늘 마셨다", 3)
        assertTrue(hint.types.isEmpty())
        assertNull(hint.valueExample)
    }

    @Test
    fun applyTypeReplacesTheTokenAndLeavesTheCursorOnTheValue() {
        val body = "@시음\n#노즈:리"
        val applied = InlineAssist.applyType(body, body.length, "리스트")!!
        assertEquals("@시음\n#노즈:리스트 ", applied.text)
        assertEquals(applied.text.length, applied.cursor)
    }

    @Test
    fun listCommaKeepsCloseAtTheEnd() {
        val before = "#노즈:리스트 [복숭아"
        val after = "$before,"
        val stuck = InlineAssist.assistEdit(before, after, after.length)!!
        assertEquals("#노즈:리스트 [복숭아,]", stuck.text)
        assertEquals(stuck.text.length - 1, stuck.cursor)
    }

    @Test
    fun tableEqualsOpensParens() {
        val before = "#구성:테이블(2*2) a"
        val after = "$before="
        val assisted = InlineAssist.assistEdit(before, after, after.length)!!
        assertEquals("#구성:테이블(2*2) a=()", assisted.text)
    }

    @Test
    fun proseBracketIsLeftAlone() {
        assertNull(InlineAssist.assistEdit("안녕", "안녕[", 3))
    }

    @Test
    fun emptyTypedFieldGetsPlaceholderOnThatLine() {
        val body = "#출처:URL"
        val placeholder = InlineAssist.valuePlaceholders(body).single()
        assertEquals(body.length, placeholder.at)
        assertTrue(placeholder.text.contains("https://example.com"))
    }

    @Test
    fun eachEmptyFieldLineGetsItsExample() {
        val body = """
            @시음 글렌
            #도수:백분율
            #가격:통화(원)
            #노트:텍스트 있음
        """.trimIndent()
        val placeholders = InlineAssist.valuePlaceholders(body)
        assertEquals(2, placeholders.size)
        assertTrue(placeholders[0].text.contains("40%"))
        assertTrue(placeholders[1].text.contains("18000"))
    }

    @Test
    fun filledValueHasNoLinePlaceholder() {
        val body = "#도수:백분율 40%"
        assertTrue(InlineAssist.valuePlaceholders(body).isEmpty())
    }

    @Test
    fun unclosedListShowsClosingBracketAtLineEnd() {
        val body = "#노즈:리스트 [복숭아, 자두"
        val placeholder = InlineAssist.valuePlaceholders(body).single()
        assertEquals(body.length, placeholder.at)
        assertEquals("]", placeholder.text)
    }

    @Test
    fun closedListHasNoClosingPlaceholder() {
        val body = "#노즈:리스트 [복숭아, 자두]"
        assertTrue(InlineAssist.valuePlaceholders(body).isEmpty())
    }

    @Test
    fun listOpenKeepsCloseAtTheEnd() {
        val before = "#노즈:리스트 "
        val after = "#노즈:리스트 ["
        val stuck = InlineAssist.assistEdit(before, after, after.length)!!
        assertEquals("#노즈:리스트 []", stuck.text)
        assertEquals(stuck.text.length - 1, stuck.cursor)
    }

    @Test
    fun listCloseMovesToTheEndAfterIme() {
        val before = "#노즈:리스트 []"
        val after = "#노즈:리스트 []복숭아"
        val stuck = InlineAssist.assistEdit(before, after, after.length)!!
        assertEquals("#노즈:리스트 [복숭아]", stuck.text)
        assertEquals(stuck.text.length - 1, stuck.cursor)
    }

    @Test
    fun `커서 줄이 @조각이면 그 조각을 돌려준다`() {
        org.junit.Assert.assertEquals("시", InlineAssist.atKeyword("앞\n@시", 4))
        org.junit.Assert.assertEquals("", InlineAssist.atKeyword("@", 1))
        org.junit.Assert.assertEquals(null, InlineAssist.atKeyword("@시음 글", 5))
        org.junit.Assert.assertEquals(null, InlineAssist.atKeyword("메일 a@b", 6))
        org.junit.Assert.assertEquals("시음", InlineAssist.atKeyword("@시음\n다음", 3))
        // 글자로 시작하지 않아도 돌려준다(화면이 빨간 안내를 보인다)
        org.junit.Assert.assertEquals("1", InlineAssist.atKeyword("@1", 2))
    }

    @Test
    fun `블록 안의 #키 줄 끝에 흐린 콜론을 보인다`() {
        val body = "@시음 글렌\n#바틀\n#노즈:리스트 [a]\n본문 #태그\n"
        org.junit.Assert.assertEquals(
            listOf(InlineAssist.ValuePlaceholder(body.indexOf("#바틀") + 3, ":")),
            InlineAssist.keyColonPlaceholders(body),
        )
        // 블록 밖 해시태그에는 없다
        org.junit.Assert.assertTrue(InlineAssist.keyColonPlaceholders("오늘 #맑음").isEmpty())
    }

    @Test
    fun `열린 블록 안에서 # 뒤가 글자가 아니면 안내한다`() {
        org.junit.Assert.assertTrue(InlineAssist.needsKeyAfterHash("@시음 글렌\n#", 8))
        org.junit.Assert.assertTrue(InlineAssist.needsKeyAfterHash("@시음 글렌\n#a 1\n#1", 14))
        org.junit.Assert.assertFalse(InlineAssist.needsKeyAfterHash("@시음 글렌\n#바", 9))
        // 키 없이 콜론부터 쳐도 안내한다
        org.junit.Assert.assertTrue(InlineAssist.needsKeyAfterHash("@시음 글렌\n#:텍스트", 12))
        org.junit.Assert.assertTrue(InlineAssist.hint("@시음 글렌\n#:", 9).types.isEmpty())
        org.junit.Assert.assertTrue(InlineAssist.hint("@시음 글렌\n#바:", 10).types.isNotEmpty())
        // 블록 밖의 #는 본문
        org.junit.Assert.assertFalse(InlineAssist.needsKeyAfterHash("오늘\n#", 4))
    }

    @Test
    fun `인라인 블록을 쓰는 중이면 마지막 줄에 닫는 법을 보인다`() {
        val onEmpty = "@시음 글렌\n#a 1\n"
        org.junit.Assert.assertEquals(
            InlineAssist.ValuePlaceholder(onEmpty.length, InlineAssist.CLOSE_HINT),
            InlineAssist.closeHint(onEmpty),
        )
        val onField = "@시음 글렌\n#a 1"
        org.junit.Assert.assertEquals("\n" + InlineAssist.CLOSE_HINT, InlineAssist.closeHint(onField)?.text)
        // 블록 뒤에 다른 글을 치는 중, 닫힌 블록, 블록 없음
        org.junit.Assert.assertEquals(null, InlineAssist.closeHint("@시음 글렌\n#a 1\n오늘"))
        org.junit.Assert.assertEquals(null, InlineAssist.closeHint("@시음 글렌\n#a 1\n\n\n"))
        org.junit.Assert.assertEquals(null, InlineAssist.closeHint("그냥 글"))
    }

    @Test
    fun `없는 자료형은 치는 중이 아닐 때 알려 준다`() {
        val body = "@시음 글렌\n#바틀:잘못 값\n#점수:점수(5) 4"
        org.junit.Assert.assertEquals(listOf("잘못"), InlineAssist.unknownTypes(body, body.length))
        // 그 자료형을 치는 중이면 아직 알리지 않는다
        val typing = "@시음 글렌\n#바틀:잘"
        org.junit.Assert.assertTrue(InlineAssist.unknownTypes(typing, typing.length).isEmpty())
    }
}
