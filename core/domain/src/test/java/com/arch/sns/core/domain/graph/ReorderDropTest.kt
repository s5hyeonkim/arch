package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReorderDropTest {
    @Test
    fun indexByDeltaEqualSlots() {
        assertEquals(2, ReorderDrop.indexByDelta(0, 100f, 50f, 5))
        assertEquals(0, ReorderDrop.indexByDelta(2, -120f, 50f, 5))
        assertEquals(4, ReorderDrop.indexByDelta(3, 80f, 50f, 5))
        assertEquals(1, ReorderDrop.indexByDelta(1, 10f, 50f, 5)) // 반 칸 미만
    }

    @Test
    fun nestIndexWhenOverAnotherSlot() {
        // 칸 폭 50: from 0에서 100 끌면 index 2 위(정확히), 75면 사이(1.5)라 넣기 아님.
        assertEquals(2, ReorderDrop.nestIndex(0, 100f, 50f, 5))
        assertEquals(-1, ReorderDrop.nestIndex(0, 75f, 50f, 5))
        assertEquals(0, ReorderDrop.nestIndex(2, -100f, 50f, 5))
        assertEquals(-1, ReorderDrop.nestIndex(1, 5f, 50f, 5)) // 자기 칸
        assertEquals(-1, ReorderDrop.nestIndex(0, 100f, 50f, 1))
    }

    @Test
    fun gapSlotsVacatesBetween() {
        assertEquals(0, ReorderDrop.gapSlots(1, 1, 0))
        assertEquals(0, ReorderDrop.gapSlots(1, 3, 1))
        assertEquals(-1, ReorderDrop.gapSlots(1, 3, 2))
        assertEquals(-1, ReorderDrop.gapSlots(1, 3, 3))
        assertEquals(0, ReorderDrop.gapSlots(1, 3, 4))
        assertEquals(1, ReorderDrop.gapSlots(3, 1, 2))
        assertEquals(1, ReorderDrop.gapSlots(3, 1, 1))
    }

    @Test
    fun nearestIndexEvenInGaps() {
        // 줄 0: 0–40, 줄 1: 60–100 (사이 20 틈). 틈 한가운데(50) → 둘 중 가까운 쪽.
        val starts = floatArrayOf(0f, 60f)
        val ends = floatArrayOf(40f, 100f)
        assertEquals(0, ReorderDrop.nearestIndex(20f, starts, ends))
        assertEquals(1, ReorderDrop.nearestIndex(80f, starts, ends))
        assertEquals(0, ReorderDrop.nearestIndex(45f, starts, ends))
        assertEquals(1, ReorderDrop.nearestIndex(55f, starts, ends))
        assertEquals(-1, ReorderDrop.nearestIndex(0f, floatArrayOf(), floatArrayOf()))
    }

    @Test
    fun insertBeforeHalf() {
        assertTrue(ReorderDrop.insertBefore(10f, 0f, 40f))
        assertFalse(ReorderDrop.insertBefore(30f, 0f, 40f))
    }

    @Test
    fun moveKeepsOthersInOrder() {
        val l = listOf("상위", "거리", "시간", "장소", "컨디션")
        assertEquals(listOf("상위", "시간", "장소", "거리", "컨디션"), ReorderDrop.move(l, 1, 3))
        assertEquals(listOf("상위", "컨디션", "거리", "시간", "장소"), ReorderDrop.move(l, 4, 1))
        assertEquals(l, ReorderDrop.move(l, 2, 2))
        assertEquals(l, ReorderDrop.move(l, 2, 9))
    }
}
