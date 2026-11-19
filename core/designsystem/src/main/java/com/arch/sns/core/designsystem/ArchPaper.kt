package com.arch.sns.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Compose 트리에서 읽는 종이 색. [ArchTheme]이 제공한다. 생성자·비컴포즈는 [ArchPaper]. */
val LocalArchPaper = staticCompositionLocalOf { ArchPaperLight }

/**
 * 종이(시트·카드·편집) 색(2026-11-18). [ArchTheme]이 다크 여부를 맞춘다.
 * 연결 화면 밤하늘 캔버스([ArchColors.sky])와 별개 — 그 위에 얹는 밝은/어두운 판.
 */
@Immutable
data class ArchPaperColors(
    val bg: Color,
    val white: Color,
    val ink: Color,
    val sub: Color,
    val line: Color,
    val chip: Color,
    val accent: Color,
    val accentInk: Color,
    val error: Color,
    val parentTag: Color,
    val parentInk: Color,
    val faint: Color,
    val boxLine: Color,
    /** 입력칸·카드 테두리. */
    val border: Color,
    /** 옅은 하늘색 칸(자료형 칩, 링크 칩, 아이콘 원). 글자는 [accentInk]. */
    val accentSoft: Color,
    /** 옅은 빨강 칸(필수, 회차만 지우기). 글자는 [error]. */
    val dangerSoft: Color,
    /** [ink]로 채운 칸 위 글자·✓(체크 상자, 알림). */
    val onInk: Color,
    /** 분류 색으로 채운 칸 위 글자(표 머리, 고른 분류 칩). 분류 색은 두 모드가 같아 늘 진한 먹색. */
    val onKeyword: Color,
)

val ArchPaperLight = ArchPaperColors(
    bg = ArchColors.paper,
    white = Color(0xFFFFFFFF),
    ink = ArchColors.ink,
    sub = Color(0xFF6B6862),
    line = Color(0xFFEFEDE9),
    chip = Color(0xFFEFEDE9),
    accent = ArchColors.accent,
    accentInk = ArchColors.accentInk,
    error = Color(0xFFD64545),
    parentTag = Color(0xFFF6EEDF),
    parentInk = Color(0xFF6B4A1D),
    faint = Color(0xFF76726C),
    boxLine = Color(0xFFB9B4AC),
    border = Color(0xFFE3E0DB),
    accentSoft = Color(0xFFEEF4F8),
    dangerSoft = Color(0xFFFBE9E7),
    onInk = ArchColors.paper,
    onKeyword = ArchColors.ink,
)

/** 어두운 종이: 밤하늘보다 한 단 밝은 판 + 별빛 글자. */
val ArchPaperDark = ArchPaperColors(
    bg = Color(0xFF161D32),
    white = Color(0xFF1C243C),
    ink = ArchColors.starlight,
    sub = ArchColors.mist,
    line = Color(0xFF2A334C),
    chip = Color(0xFF24304A),
    // 다크(2026-11-18 다시): 브랜드 하늘색 짝을 그대로 뒤집는다(새 색을 만들지 않음).
    // 채움은 브랜드 진한 하늘색, 글자는 브랜드 하늘색(대비 7.2:1).
    accent = ArchColors.accentInk,
    accentInk = ArchColors.accent,
    // 빨강도 브랜드 채도(50% 안팎)에 맞춰 차분하게(예전 FF8A80은 채도 100%).
    error = Color(0xFFE8908A),
    parentTag = Color(0xFF3A3220),
    parentInk = Color(0xFFE8D4A8),
    faint = Color(0xFF8B96B0),
    boxLine = Color(0xFF5A6580),
    border = Color(0xFF2E3852),
    accentSoft = Color(0xFF1F2E45),
    dangerSoft = Color(0xFF3A2026),
    onInk = Color(0xFF161D32),
    onKeyword = ArchColors.ink,
)

/**
 * 지금 테마의 종이 색. Compose 밖·생성자에서도 읽을 수 있게 상태로 둔다.
 * [ArchTheme]만 [dark]를 바꾼다.
 */
object ArchPaper {
    var dark by mutableStateOf(false)
        internal set
    val colors: ArchPaperColors get() = if (dark) ArchPaperDark else ArchPaperLight

    val bg get() = colors.bg
    val white get() = colors.white
    val ink get() = colors.ink
    val sub get() = colors.sub
    val line get() = colors.line
    val chip get() = colors.chip
    val accent get() = colors.accent
    val accentInk get() = colors.accentInk
    val error get() = colors.error
    val parentTag get() = colors.parentTag
    val parentInk get() = colors.parentInk
    val faint get() = colors.faint
    val boxLine get() = colors.boxLine
    val border get() = colors.border
    val accentSoft get() = colors.accentSoft
    val dangerSoft get() = colors.dangerSoft
    val onInk get() = colors.onInk
    val onKeyword get() = colors.onKeyword
}
