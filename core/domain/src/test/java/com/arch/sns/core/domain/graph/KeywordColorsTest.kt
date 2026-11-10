package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordColorsTest {
    @Test
    fun chosenColorWinsElseHash() {
        assertEquals(3, KeywordColors.indexOf("독서", mapOf("독서" to 3)))
        assertEquals(KeywordColors.hashIndex("요리"), KeywordColors.indexOf("요리", mapOf("독서" to 3)))
        assertEquals(KeywordColors.hashIndex("요리"), KeywordColors.indexOf("요리", mapOf("요리" to 42))) // 범위 밖은 무시
        assertTrue(KeywordColors.hashIndex("아무거나") in 0 until KeywordColors.SIZE)
    }

    @Test
    fun suggestPicksLeastUsed() {
        val assigned = (0 until 9).associate { "k$it" to it } // 0~8을 하나씩 씀
        assertEquals(9, KeywordColors.suggest(assigned.keys, assigned))
        assertEquals(0, KeywordColors.suggest(emptyList(), emptyMap()))
        val twice = assigned + ("k9" to 9) + ("x" to 0)
        assertEquals(1, KeywordColors.suggest(twice.keys, twice))
    }
}
