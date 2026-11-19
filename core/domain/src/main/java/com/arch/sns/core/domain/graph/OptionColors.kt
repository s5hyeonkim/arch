package com.arch.sns.core.domain.graph

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 선택 칸 옵션 색(2026-11-18, docs/spec/scope-fields.md "옵션 색").
 * 저장은 밝은 화면 색 `#RRGGBB` 하나. 다크 화면 색은 같은 색상에서 밝기·진하기만 낮춰 만든다.
 * 직접 고르기는 색상(0~360)과 진하기(0~1)만 받고, 밝기는 칩 글자(잉크)가 읽히는 범위로 묶는다.
 */
object OptionColors {
    /** 기본 팔레트 8색(분홍, 살구, 베이지, 민트, 하늘, 라벤더, 연분홍, 회색). */
    val palette = listOf("#F4C7C3", "#F6D9A8", "#EBDFCC", "#C6E6E1", "#CDE3EF", "#D9D2F0", "#F2D4E4", "#E3E0DB")

    /** 진하기 0 → 가장 연하게, 1 → 가장 진하게. 밝기(L)는 이 범위만 쓴다(잉크 글자 4.5:1 이상). */
    const val L_LIGHT = 0.92
    const val L_DEEP = 0.72

    private val hex = Regex("^#[0-9A-Fa-f]{6}$")

    fun valid(c: String?): Boolean = c != null && hex.matches(c)

    /** 옵션 i의 기본 색: 칸 안에서 겹치지 않게 팔레트를 돈다. */
    fun defaultFor(index: Int): String = palette[((index % palette.size) + palette.size) % palette.size]

    private val harmonyOffsets = listOf(0.0, 24.0, -24.0, 48.0, -48.0, 72.0, -72.0, 96.0)
    private val harmonyLights = listOf(0.84, 0.88, 0.80)

    /**
     * 새 옵션의 처음 색(2026-11-18): 기록 분류 색 [base]의 색상 둘레에서 고른다(이웃 색상 ±24°씩, 낮은 채도).
     * 주변(분류 칩·종이)과 어울리게. [base]가 무채색이거나 틀리면 기본 팔레트 차례.
     */
    fun harmony(base: String?, index: Int): String {
        val rgb = base?.let { parse(it) } ?: return defaultFor(index)
        val (h, s, _) = rgbToHsl(rgb)
        if (s < 0.12) return defaultFor(index)
        val i = ((index % harmonyOffsets.size) + harmonyOffsets.size) % harmonyOffsets.size
        // 진하기는 낮게(채도 0.42), 밝기만 세 단계로 번갈아 칩끼리 구분.
        val hue = ((h + harmonyOffsets[i]) % 360 + 360) % 360
        return toHex(hslToRgb(hue, 0.42, harmonyLights[i % harmonyLights.size]))
    }

    /** 직접 고르기 → 저장 색. [hue] 0~360, [depth] 0~1. */
    fun fromHueDepth(hue: Double, depth: Double): String {
        val d = depth.coerceIn(0.0, 1.0)
        val l = L_LIGHT - (L_LIGHT - L_DEEP) * d
        val s = 0.45 + 0.35 * d
        return toHex(hslToRgb(((hue % 360) + 360) % 360, s, l))
    }

    /** 저장 색 → (색상, 진하기). 막대 손잡이 자리. 무채색이면 색상 0. */
    fun hueDepthOf(c: String): Pair<Double, Double> {
        val (h, _, l) = rgbToHsl(parse(c) ?: return 0.0 to 0.0)
        val depth = ((L_LIGHT - l) / (L_LIGHT - L_DEEP)).coerceIn(0.0, 1.0)
        return h to depth
    }

    /** 다크 화면용: 같은 색상, 밝기 0.30·진하기 0.30 안팎. */
    fun dark(c: String): String {
        val rgb = parse(c) ?: return "#3A3F4E"
        val (h, s, _) = rgbToHsl(rgb)
        return toHex(hslToRgb(h, (s * 0.6).coerceIn(0.12, 0.38), 0.30))
    }

    /** WCAG 상대 밝기 대비. 칩 글자 확인용. */
    fun contrast(a: String, b: String): Double {
        val la = luminance(parse(a) ?: return 1.0)
        val lb = luminance(parse(b) ?: return 1.0)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun parse(c: String): Triple<Double, Double, Double>? {
        if (!valid(c)) return null
        val v = c.substring(1).toInt(16)
        return Triple(((v shr 16) and 255) / 255.0, ((v shr 8) and 255) / 255.0, (v and 255) / 255.0)
    }

    private fun toHex(rgb: Triple<Double, Double, Double>): String {
        fun b(x: Double) = (x.coerceIn(0.0, 1.0) * 255).roundToInt()
        return "#%02X%02X%02X".format(b(rgb.first), b(rgb.second), b(rgb.third))
    }

    private fun luminance(rgb: Triple<Double, Double, Double>): Double {
        fun ch(x: Double) = if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
        return 0.2126 * ch(rgb.first) + 0.7152 * ch(rgb.second) + 0.0722 * ch(rgb.third)
    }

    private fun hslToRgb(h: Double, s: Double, l: Double): Triple<Double, Double, Double> {
        val c = (1 - abs(2 * l - 1)) * s
        val x = c * (1 - abs((h / 60) % 2 - 1))
        val m = l - c / 2
        val (r, g, b) = when {
            h < 60 -> Triple(c, x, 0.0)
            h < 120 -> Triple(x, c, 0.0)
            h < 180 -> Triple(0.0, c, x)
            h < 240 -> Triple(0.0, x, c)
            h < 300 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        return Triple(r + m, g + m, b + m)
    }

    private fun rgbToHsl(rgb: Triple<Double, Double, Double>): Triple<Double, Double, Double> {
        val (r, g, b) = rgb
        val mx = maxOf(r, g, b)
        val mn = minOf(r, g, b)
        val l = (mx + mn) / 2
        if (mx == mn) return Triple(0.0, 0.0, l)
        val d = mx - mn
        val s = if (l > 0.5) d / (2 - mx - mn) else d / (mx + mn)
        val h = when (mx) {
            r -> ((g - b) / d + (if (g < b) 6 else 0)) * 60
            g -> ((b - r) / d + 2) * 60
            else -> ((r - g) / d + 4) * 60
        }
        return Triple(h, s, l)
    }
}
