package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordBodyTest {
    @Test
    fun cleanKeepsLineBreaksAndSquashesBlankRuns() {
        assertEquals("첫 줄\n둘째 줄\n\n셋째", RecordBody.clean("  첫 줄\r\n둘째 줄\n\n\n\n셋째  "))
        assertNull(RecordBody.clean(" \n "))
        assertNull(RecordBody.clean(null))
    }

    @Test
    fun cleanCutsAtMax() {
        assertEquals(RecordBody.MAX, RecordBody.clean("가".repeat(RecordBody.MAX + 3))!!.length)
        assertEquals(RecordBody.MAX, RecordBody.length(RecordBody.limit("가".repeat(RecordBody.MAX + 1))))
    }
}
