package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 관심사 예시 CSV(`docs/samples/` = 앱 assets)가 가져오기에서 막히지 않는지(2026-11-19). */
class SampleCsvTest {
    private fun dir(): java.io.File? = listOf("docs/samples", "../../docs/samples").map { java.io.File(it) }.firstOrNull { it.isDirectory }

    @Test
    fun everySampleImports() {
        val d = dir() ?: return
        val files = d.listFiles { f -> f.name.endsWith(".csv") }.orEmpty()
        assertTrue(files.size >= 6)
        for (f in files) {
            val s = CsvImport.read(f.readText().removePrefix("﻿"))
            assertNull(f.name, s.error)
            assertEquals(f.name, 0, s.problems.size)
            assertTrue(f.name, s.rows.isNotEmpty())
        }
    }

    @Test
    fun travelAndHomeHaveChoiceColumns() {
        val d = dir() ?: return
        val travel = CsvImport.read(java.io.File(d, "travel.csv").readText().removePrefix("﻿"))
        assertEquals("choices", travel.fields.first { it.key == "테마" }.kind)
        val home = CsvImport.read(java.io.File(d, "home.csv").readText().removePrefix("﻿"))
        assertEquals("choice", home.fields.first { it.key == "구분" }.kind)
    }
}
