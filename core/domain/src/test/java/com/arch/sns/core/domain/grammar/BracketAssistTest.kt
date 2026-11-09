package com.arch.sns.core.domain.grammar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BracketAssistTest {
    @Test
    fun openBracketInsertsClose() {
        val r = BracketAssist.onChanged("", "[", 1)!!
        assertEquals("[]", r.text)
        assertEquals(1, r.cursor)
    }

    @Test
    fun commaStaysInsideTheBrackets() {
        val before = "[복숭아"
        val after = "[복숭아,"
        assertNull(BracketAssist.onChanged(before, after, after.length))
    }

    @Test
    fun equalsInsertsParens() {
        val before = "가격"
        val after = "가격="
        val r = BracketAssist.onChanged(before, after, after.length)!!
        assertEquals("가격=()", r.text)
        assertEquals(after.length + 1, r.cursor)
    }

    @Test
    fun seedEmptyList() {
        val r = BracketAssist.seedList("")!!
        assertEquals("[]", r.text)
        assertEquals(1, r.cursor)
    }
}
