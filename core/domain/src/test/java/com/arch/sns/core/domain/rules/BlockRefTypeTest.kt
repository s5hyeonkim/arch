package com.arch.sns.core.domain.rules

import com.arch.sns.core.domain.composer.Composer
import com.arch.sns.core.domain.composer.ComposerEvent
import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 기록·상위 자료형(명세, 2026-11-06 / 2026-11-10). */
class BlockRefTypeTest {
    @Test
    fun parsesTheLabel() {
        assertEquals(FieldType.BlockRef, FieldType.parse("블록"))
        assertEquals("기록", FieldType.BlockRef.label) // 화면 이름은 기록(2026-11-10), "블록"도 읽는다
        assertEquals(FieldType.BlockRef, FieldType.parse("기록"))
        assertEquals(FieldType.Parent, FieldType.parse("상위"))
        assertEquals("상위", FieldType.Parent.label)
    }

    @Test
    fun parentValueIsLikeBlockRef() {
        val parsed = Values.parse(FieldType.Parent, " @여행 스코틀랜드 ")
        assertEquals(ValueResult.Ok(FieldValue.BlockRef("@여행 스코틀랜드")), parsed)
        assertEquals("@여행 집", Values.format(FieldType.Parent, FieldValue.BlockRef("@여행 집", blockId = "b1")))
    }

    @Test
    fun typedTextIsAnUnverifiedRef() {
        val parsed = Values.parse(FieldType.BlockRef, " @방문 글렌그란트 증류소 ")
        assertEquals(ValueResult.Ok(FieldValue.BlockRef("@방문 글렌그란트 증류소")), parsed)
        assertFalse(((parsed as ValueResult.Ok).value as FieldValue.BlockRef).verified)
        assertEquals("@방문 집", Values.format(FieldType.BlockRef, FieldValue.BlockRef("@방문 집", blockId = "b1")))
        assertTrue(Values.parse(FieldType.BlockRef, "a\nb") is ValueResult.Error)
    }

    @Test
    fun pickingRemembersTheBlockByLabel() {
        val ref = FieldValue.BlockRef("@방문 집", blockId = "b1", keyword = "방문", title = "집")
        val next = Composer.reduce(ComposerState(), ComposerEvent.PickBlockRef(ref)).state
        assertEquals(ref, next.blockRefs["@방문 집"])
    }
}
