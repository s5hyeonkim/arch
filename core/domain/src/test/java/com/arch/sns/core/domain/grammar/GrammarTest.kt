package com.arch.sns.core.domain.grammar

import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.rules.BlockCheck
import com.arch.sns.core.domain.rules.BlockDraft
import com.arch.sns.core.domain.rules.BlockRules
import com.arch.sns.core.domain.rules.RawField
import com.arch.sns.core.domain.rules.ValueResult
import com.arch.sns.core.domain.rules.Values
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GrammarTest {

    private fun blocks(body: String) = Grammar.parse(body).filterIsInstance<Segment.Block>()

    @Test
    fun `명세 예시를 시음 블록과 방문 링크로 읽는다`() {
        val body = """
            @시음 글렌그란트 15년
            #바틀명:텍스트 글렌그란트 15년
            #노즈:리스트 [복숭아], [자두], [사과]
            #도수:백분율 40%
            #점수:점수(5) 4.5
            @방문:링크 메이저바
        """.trimIndent()
        val segments = Grammar.parse(body)
        val block = segments[0] as Segment.Block
        assertEquals("시음", block.keyword)
        assertEquals("글렌그란트 15년", block.title)
        assertEquals(4, block.fields.size)
        assertEquals(RawField("점수", "점수(5)", "4.5"), block.fields[3])
        assertEquals(Close.NextAt, block.close)
        assertEquals(Segment.Link("방문", "메이저바", line = 5), segments[1])
    }

    @Test
    fun `빈 줄 두 번이면 닫히고, 빈 줄 하나로는 닫히지 않는다`() {
        val one = blocks("@시음 글렌\n#도수 40\n\n#점수:점수(5) 4")
        assertEquals(Close.Open, one.single().close)
        assertEquals(2, one.single().fields.size)

        val two = blocks("@시음 글렌\n#도수 40\n\n\n이어지는 본문")
        assertEquals(Close.BlankLines, two.single().close)
    }

    @Test
    fun `일반 문장 줄이 오면 닫히고 그 줄은 본문으로 남는다`() {
        val segments = Grammar.parse("첫 문단\n@시음 글렌\n#도수 40\n오늘은 비가 왔다")
        assertEquals(Segment.Text("첫 문단"), segments[0])
        assertEquals(Close.PlainLine, (segments[1] as Segment.Block).close)
        assertEquals(Segment.Text("오늘은 비가 왔다"), segments[2])
    }

    @Test
    fun `새 @ 줄이 오면 앞 블록이 닫힌다`() {
        val two = blocks("@시음 글렌\n#도수 40\n@요리 파스타\n#시간:숫자 20")
        assertEquals(listOf(Close.NextAt, Close.Open), two.map { it.close })
        assertEquals(listOf("시음", "요리"), two.map { it.keyword })
    }

    @Test
    fun `기호 뒤가 글자가 아니거나 역슬래시면 문법이 아니다`() {
        val segments = Grammar.parse("#1 순위\n@ 공백\n\\@시음 그대로\n이메일 a@b.com")
        assertTrue(segments.all { it is Segment.Text })
        assertEquals("@시음 그대로", Grammar.unescape("\\@시음 그대로"))
    }

    @Test
    fun `블록 안에서 # 뒤가 숫자면 칸이 아니라 일반 문장이라 블록이 닫힌다`() {
        val b = blocks("@시음 글렌\n#도수 40\n#1 추천")
        assertEquals(Close.PlainLine, b.single().close)
    }

    @Test
    fun `자료형을 생략하면 typeLabel이 없고, 값 안의 콜론은 값으로 남는다`() {
        val f = blocks("@방문 메이저바\n#시간 10:30\n#가격:통화(원) 18,000").single().fields
        assertEquals(RawField("시간", null, "10:30"), f[0])
        assertEquals(RawField("가격", "통화(원)", "18,000"), f[1])
    }

    @Test
    fun `테이블 자료형의 괄호 안 공백을 자료형으로 읽는다`() {
        val f = blocks("@시음 글렌\n#정보:테이블(2*2) 산지=(스페이사이드), 숙성=(15년)").single().fields
        assertEquals("테이블(2*2)", f.single().typeLabel)
        assertEquals("산지=(스페이사이드), 숙성=(15년)", f.single().raw)
    }

    @Test
    fun `키가 빈 줄은 키 없는 칸으로 읽혀 발행 때 버려진다`() {
        val b = blocks("@시음 글렌\n#:텍스트 버릴 값\n#도수 40").single()
        val ok = BlockRules.check(BlockDraft(b.keyword, b.title, b.fields), emptyList()) as BlockCheck.Ok
        assertEquals(listOf("도수"), ok.fields.map { it.key })
    }

    @Test
    fun `양식 줄을 만들고, 블록을 다시 문법으로 펼친다`() {
        val lines = Grammar.templateLines(listOf(TemplateField("노즈", FieldType.Items), TemplateField("점수", FieldType.Score(5))))
        assertEquals(listOf("#노즈:리스트 ", "#점수:점수(5) "), lines)
        val text = Grammar.render("시음", "글렌", listOf(RawField("노즈", "리스트", "[복숭아]"), RawField("메모", null, "")))
        assertEquals("@시음 글렌\n#노즈:리스트 [복숭아]\n#메모", text)
        assertEquals(2, blocks(text).single().fields.size)
    }

    @Test
    fun `값을 글자로 되돌리면 다시 같은 값으로 읽힌다`() {
        val cases = listOf(
            FieldType.Items to "[복숭아, 잼], [자두]",
            FieldType.Percent to "46.3%",
            FieldType.Score(5) to "4.5",
            FieldType.Currency(com.arch.sns.core.domain.model.CurrencyCode.USD) to "12.50",
            FieldType.Currency(com.arch.sns.core.domain.model.CurrencyCode.KRW) to "18,000",
            FieldType.Table(2, 2) to "a=(1,000), b=(2)",
        )
        for ((type, raw) in cases) {
            val value = (Values.parse(type, raw) as ValueResult.Ok).value
            val again = (Values.parse(type, Values.format(type, value)) as ValueResult.Ok).value
            assertEquals("$type $raw", value, again)
        }
    }
}
