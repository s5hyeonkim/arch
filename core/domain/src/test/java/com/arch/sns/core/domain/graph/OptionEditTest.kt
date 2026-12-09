package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Test

class OptionEditTest {
    private val rows = listOf(
        OptionEdit.Row("도호쿠", "동북", "#C6E6E1"),
        OptionEdit.Row("간토", "간토", "#F4C7C3"),
        OptionEdit.Row(null, "  규슈  ", "#CDE3EF"),
        OptionEdit.Row(null, "", "#CDE3EF"),
    )

    @Test
    fun renamesValueAndDropsRemovedOption() {
        val f = GraphWire.choiceField("지방", listOf("도호쿠", "간토", "주부"), value = "도호쿠")
        val out = OptionEdit.apply(f, rows)
        assertEquals(listOf("동북", "간토", "규슈"), GraphWire.optionsOf(out))
        assertEquals("동북", out["value"])
        assertEquals("#CDE3EF", GraphWire.optionColorsOf(out)["규슈"])
        val gone = OptionEdit.apply(GraphWire.choiceField("지방", listOf("도호쿠", "주부"), value = "주부"), rows)
        assertEquals(null, gone["value"])
    }

    @Test
    fun multiChoiceKeepsOnlyKeptAndRenamed() {
        val f = GraphWire.choiceField("동행", listOf("도호쿠", "간토", "주부"), multi = true, value = listOf("간토", "주부", "도호쿠"))
        assertEquals(listOf("간토", "동북"), OptionEdit.apply(f, rows)["value"])
    }
}
