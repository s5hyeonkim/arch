package com.arch.sns.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CrashReportsTest {
    @Test
    fun headlineSkipsHeaderAndKeepsShortName() {
        val t = "2026-12-01T01:00  thread=main\njava.lang.IllegalStateException: 값이 없어요\n\tat com.arch.X.y(X.kt:3)"
        assertEquals(CrashReports.Headline("IllegalStateException", "값이 없어요"), CrashReports.headline(t))
        assertEquals(CrashReports.Headline("NullPointerException", ""), CrashReports.headline("h thread=x\njava.lang.NullPointerException\n\tat a"))
        assertEquals("알 수 없는 오류", CrashReports.headline("").name)
    }
}
