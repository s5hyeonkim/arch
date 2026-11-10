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
    fun `명세 예시를 시음 블록과 그 안의 방문 링크로 읽는다`() {
        val body = """
            @시음 글렌그란트 15년
            #바틀명:텍스트 글렌그란트 15년
            #노즈:리스트 [복숭아, 자두, 사과]
            @방문 메이저바
            #도수:백분율 40%
            #점수:점수(5) 4.5
        """.trimIndent() + "\n"
        val segments = Grammar.parse(body)
        val block = segments.single() as Segment.Block
        assertEquals("시음", block.keyword)
        assertEquals("글렌그란트 15년", block.title)
        assertEquals(4, block.fields.size)
        assertEquals(RawField("점수", "점수(5)", "4.5"), block.fields[3])
        assertEquals(Close.Open, block.close)
        assertEquals(listOf(Segment.Link("방문", "메이저바", line = 3)), block.links)
    }

    @Test
    fun `엔터를 치기 전의 @ 줄은 링크가 아니다`() {
        val segments = Grammar.parse("@시음 글렌\n#a 1\n@방문 메이저")
        val block = segments[0] as Segment.Block
        assertEquals(Close.Open, block.close)
        assertTrue(block.links.isEmpty())
        // 쓰는 중인 @ 줄은 새 블록도 열지 않는다
        assertEquals(Segment.Text("@방문 메이저"), segments[1])
        assertEquals(2, segments.size)
    }

    @Test
    fun `콜론 링크 문법은 없다`() {
        assertTrue(Grammar.parse("@시음:링크 글렌\n").all { it is Segment.Text })
    }

    @Test
    fun `닫힌 블록 다음의 @ 줄은 새 블록을 연다`() {
        val two = blocks("@시음 글렌\n#a 1\n\n\n@방문 X\n")
        assertEquals(listOf(Close.BlankLines, Close.Open), two.map { it.close })
        assertEquals(listOf("시음", "방문"), two.map { it.keyword })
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
    fun `일반 문장 줄에서 엔터를 치면 닫히고 그 줄은 본문으로 남는다`() {
        val segments = Grammar.parse("첫 문단\n@시음 글렌\n#도수 40\n오늘은 비가 왔다\n")
        assertEquals(Segment.Text("첫 문단"), segments[0])
        assertEquals(Close.PlainLine, (segments[1] as Segment.Block).close)
        assertEquals(Segment.Text("오늘은 비가 왔다\n"), segments[2])
    }

    @Test
    fun `일반 문장 줄을 치는 중에는 닫히지 않는다`() {
        val segments = Grammar.parse("@시음 글렌\n#도수 40\n오늘은 비가")
        val b = segments[0] as Segment.Block
        assertEquals(Close.Open, b.close)
        assertEquals(1, b.fields.size)
        assertEquals(2, b.endLine)
        assertEquals(Segment.Text("오늘은 비가"), segments[1])
    }

    @Test
    fun `열린 블록 안의 새 @ 줄은 앞 블록을 닫지 않고 링크가 된다`() {
        val b = blocks("@시음 글렌\n#도수 40\n@요리 파스타\n#시간:숫자 20").single()
        assertEquals(Close.Open, b.close)
        assertEquals(listOf("도수", "시간"), b.fields.map { it.key })
        assertEquals(listOf(Segment.Link("요리", "파스타", line = 2)), b.links)
    }

    @Test
    fun `기호 뒤가 글자가 아니거나 역슬래시면 문법이 아니다`() {
        val segments = Grammar.parse("#1 순위\n@ 공백\n\\@시음 그대로\n이메일 a@b.com")
        assertTrue(segments.all { it is Segment.Text })
        assertEquals("@시음 그대로", Grammar.unescape("\\@시음 그대로"))
    }

    @Test
    fun `블록 안에서 # 뒤가 숫자면 칸이 아니라 일반 문장이라 블록이 닫힌다`() {
        val b = blocks("@시음 글렌\n#도수 40\n#1 추천\n")
        assertEquals(Close.PlainLine, b.single().close)
    }

    @Test
    fun `자료형을 생략하면 typeLabel이 없고, 값 안의 콜론은 값으로 남는다`() {
        val f = blocks("@방문 메이저바\n#시간 10:30\n#가격:통화(원) 18,000").single().fields
        assertEquals(RawField("시간", null, "10:30"), f[0])
        assertEquals(RawField("가격", "통화(원)", "18,000"), f[1])
    }

    @Test
    fun `인라인 상위 자료형을 읽고 발행 규칙에 통과한다`() {
        val b = blocks("@방문 메이저바\n#여행:상위 @여행 스코틀랜드\n#메모:텍스트 한 줄").single()
        assertEquals(RawField("여행", "상위", "@여행 스코틀랜드"), b.fields[0])
        val ok = BlockRules.check(BlockDraft(b.keyword, b.title, b.fields), emptyList()) as BlockCheck.Ok
        assertEquals(FieldType.Parent, ok.fields.first { it.key == "여행" }.type)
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
    fun `보여 줄 본문에서는 자료형을 뺀다`() {
        val body = """
            메모
            #가격:통화(원) 85,000
            #노즈:리스트 [복숭아, 자두]
            #메모 남긴 말
            \@그냥
        """.trimIndent()
        assertEquals(
            """
                메모
                #가격 85,000
                #노즈 [복숭아, 자두]
                #메모 남긴 말
                @그냥
            """.trimIndent(),
            Grammar.display(body),
        )
    }

    @Test
    fun `값을 글자로 되돌리면 다시 같은 값으로 읽힌다`() {
        val cases = listOf(
            FieldType.Items to "[복숭아, 잼, 자두]",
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
