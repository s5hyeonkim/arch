package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OptionColorsTest {
    private val ink = "#1B1C1A"
    private val darkInk = "#E7ECF7"
    private val darkBg = "#161D32"

    @Test
    fun palette_inkReadable() {
        OptionColors.palette.forEach { assertTrue(it, OptionColors.contrast(it, ink) >= 4.5) }
    }

    @Test
    fun picked_inkReadable_everyHueAndDepth() {
        for (h in 0 until 360 step 15) for (d in listOf(0.0, 0.5, 1.0)) {
            val c = OptionColors.fromHueDepth(h.toDouble(), d)
            assertTrue("$h $d $c", OptionColors.contrast(c, ink) >= 4.5)
        }
    }

    @Test
    fun dark_readableAndCalm() {
        (OptionColors.palette + OptionColors.fromHueDepth(200.0, 1.0)).forEach {
            val dk = OptionColors.dark(it)
            assertTrue("$it $dk", OptionColors.contrast(dk, darkInk) >= 4.5)
            assertTrue("$it $dk", OptionColors.contrast(dk, darkBg) < 2.5)
        }
    }

    @Test
    fun harmony_nearBaseHue_andReadable() {
        val base = "#9CCBEA" // 하늘
        val (bh, _) = OptionColors.hueDepthOf(base)
        for (i in 0 until 8) {
            val c = OptionColors.harmony(base, i)
            val (h, _) = OptionColors.hueDepthOf(c)
            val diff = kotlin.math.abs(((h - bh + 540) % 360) - 180)
            assertTrue("$i $c", diff <= 115)
            assertTrue(OptionColors.contrast(c, ink) >= 4.5)
        }
        assertEquals(OptionColors.defaultFor(2), OptionColors.harmony("#888888", 2))
        assertEquals(OptionColors.defaultFor(1), OptionColors.harmony(null, 1))
    }

    @Test
    fun hueDepth_roundTrip() {
        val c = OptionColors.fromHueDepth(120.0, 0.6)
        val (h, d) = OptionColors.hueDepthOf(c)
        assertTrue(kotlin.math.abs(h - 120.0) < 4)
        assertTrue(kotlin.math.abs(d - 0.6) < 0.05)
    }

    @Test
    fun wire_colorsKeptOnlyForOptions() {
        val f = GraphWire.choiceField("테마", listOf("궁궐", "시장"), multi = true, colors = mapOf("궁궐" to "#d9d2f0", "없는" to "#F4C7C3", "시장" to "red"))
        assertEquals(mapOf("궁궐" to "#D9D2F0"), GraphWire.optionColorsOf(f))
        assertEquals("#D9D2F0", GraphWire.optionColor(f, "궁궐", 0))
        assertEquals(OptionColors.defaultFor(1), GraphWire.optionColor(f, "시장", 1))
    }
}
