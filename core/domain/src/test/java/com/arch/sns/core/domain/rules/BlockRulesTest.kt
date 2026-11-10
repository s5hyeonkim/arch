package com.arch.sns.core.domain.rules

import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.model.TemplateField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockRulesTest {

    private val tasting = listOf(
        TemplateField("바틀명", FieldType.Text),
        TemplateField("노즈", FieldType.Items),
        TemplateField("도수", FieldType.Percent),
        TemplateField("점수", FieldType.Score(5)),
    )

    @Test
    fun `명세 예시의 시음 블록이 발행된다`() {
        val draft = BlockDraft(
            keyword = "시음",
            title = "글렌그란트 15년",
            fields = listOf(
                RawField("바틀명", "텍스트", "글렌그란트 15년"),
                RawField("노즈", "리스트", "[복숭아, 자두, 사과]"),
                RawField("도수", "백분율", "40%"),
                RawField("점수", "점수(5)", "4.5"),
            ),
        )
        val ok = BlockRules.check(draft, tasting) as BlockCheck.Ok
        assertEquals(4, ok.fields.size)
        assertEquals(FieldValue.Score(4.5), ok.fields.last().value)
    }

    @Test
    fun `자료형을 생략하면 양식을, 양식에 없으면 텍스트를 쓴다`() {
        val draft = BlockDraft("시음", "글렌", listOf(RawField("노즈", null, "[복숭아]"), RawField("메모", null, "좋음")))
        val ok = BlockRules.check(draft, tasting) as BlockCheck.Ok
        assertEquals(FieldType.Items, ok.fields[0].type)
        assertEquals(FieldType.Text, ok.fields[1].type)
    }

    @Test
    fun `같은 키를 다시 쓰면 마지막 줄이 이기고, 이름이 빈 줄은 버린다`() {
        val draft = BlockDraft("시음", "글렌", listOf(RawField("도수", null, "40"), RawField(" ", null, "x"), RawField("도수", null, "43")))
        val ok = BlockRules.check(draft, tasting) as BlockCheck.Ok
        assertEquals(listOf(FieldValue.Percent(43.0)), ok.fields.map { it.value })
    }

    @Test
    fun `키는 있고 값이 없으면 칸은 남기고 값만 비운다`() {
        val ok = BlockRules.check(BlockDraft("시음", "글렌", listOf(RawField("도수", null, ""))), tasting) as BlockCheck.Ok
        assertEquals(FieldValue.Empty, ok.fields.single().value)
    }

    @Test
    fun `타이틀이 없거나 값이 틀리면 발행하지 않는다`() {
        val bad = BlockRules.check(BlockDraft("시음", " ", listOf(RawField("점수", null, "6"))), tasting) as BlockCheck.Invalid
        assertEquals(listOf("title_missing", "out_of_range"), bad.problems.map { it.code })
    }

    @Test
    fun `키워드와 키 이름은 정규화해서 저장한다`() {
        val ok = BlockRules.check(BlockDraft(" Tasting ", "글렌", listOf(RawField("Nose", "리스트", "[peach]"))), emptyList()) as BlockCheck.Ok
        assertEquals("tasting", ok.keyword)
        assertEquals("nose", ok.fields.single().key)
    }

    @Test
    fun `글은 넷 중 하나라도 있어야 발행된다`() {
        assertEquals(listOf(PostProblem.Empty), PostRules.check(" ", "", 0, 0))
        assertTrue(PostRules.check("제목만", "", 0, 0).isEmpty())
        assertTrue(PostRules.check("", "", 10, 0).isEmpty())
        assertEquals(listOf(PostProblem.TooManyPhotos), PostRules.check("", "", 11, 0))
    }

    @Test
    fun `상위 칸은 하나만`() {
        val draft = BlockDraft(
            keyword = "방문",
            title = "메이저바",
            fields = listOf(
                RawField("여행", "상위", "@여행 스코틀랜드"),
                RawField("소속", "상위", "@여행 에딘버러"),
            ),
        )
        val bad = BlockRules.check(draft, emptyList()) as BlockCheck.Invalid
        assertTrue(bad.problems.any { it is BlockProblem.TooManyParents })
    }

    @Test
    fun `상위 한 칸은 통과한다`() {
        val ok = BlockRules.check(
            BlockDraft("방문", "메이저바", listOf(RawField("여행", "상위", "@여행 스코틀랜드"))),
            emptyList(),
        ) as BlockCheck.Ok
        assertEquals(FieldType.Parent, ok.fields.single().type)
    }
}
