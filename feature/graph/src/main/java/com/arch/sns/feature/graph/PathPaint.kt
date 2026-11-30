package com.arch.sns.feature.graph

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.arch.sns.core.designsystem.ArchColors

/**
 * 길 찾기 화면(궤도·표·타임라인·달력·장소)의 바탕과 글자 색(2026-11-30).
 * 기본 스킨은 밤하늘(라이트·다크 같음). 다이어리는 **종이**: 라이트는 크림 종이(시안), 다크는 어두운 종이.
 * [PathView]가 스킨과 다크 여부로 [current]를 정하고, 화면을 떠나면 밤하늘로 되돌린다.
 * [GraphColors.label]·[GraphColors.muted]·[Glass]가 여기를 읽어, 화면 파일은 그대로 두고 색만 바뀐다.
 */
@Immutable
data class PathPalette(
    val paper: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    /** 글자(먹 / 별빛). */
    val label: Color,
    /** 흐린 글자(연필 / 안개). */
    val muted: Color,
    /** 옅은 칸·선을 그릴 바탕 색(알파를 곱해 씀). 밤하늘은 별빛, 종이는 먹. */
    val glass: Color,
    /** 손글씨 잉크(파란 펜). */
    val hand: Color,
    /** 줄 공책 가로줄. */
    val rule: Color,
    /** 줄 공책 왼쪽 여백선. */
    val margin: Color,
    /** 뜬 칸(알약 펼치기·메뉴) 바탕. */
    val panel: Color,
    /** 강조 글자(`더 보기`, 고른 칩, 상위 3위). 밤하늘은 옅은 하늘색, 종이는 진한 하늘색. */
    val accentText: Color,
)

object PathPaint {
    val Sky = PathPalette(
        paper = false,
        bgTop = ArchColors.skyEdge,
        bgBottom = ArchColors.skyGlow,
        label = ArchColors.starlight,
        muted = ArchColors.mist,
        glass = ArchColors.starlight,
        hand = ArchColors.skyLine,
        rule = ArchColors.starlight.copy(alpha = 0.10f),
        margin = Color(0xFFD97757).copy(alpha = 0.35f),
        panel = ArchColors.panelSolid,
        accentText = ArchColors.accent,
    )

    /** 다이어리 라이트: 시안 D 시리즈의 크림 종이. */
    val PaperLight = PathPalette(
        paper = true,
        bgTop = Color(0xFFFBF9F6),
        bgBottom = Color(0xFFF6F2EA),
        label = Color(0xFF1B1C1A),
        muted = Color(0xFF76726C),
        glass = Color(0xFF1B1C1A),
        hand = Color(0xFF1D4A63),
        rule = Color(0xFF1D4A63).copy(alpha = 0.13f),
        margin = Color(0xFFD97757).copy(alpha = 0.35f),
        panel = Color(0xFFFFFFFF),
        accentText = ArchColors.accentInk,
    )

    /** 다이어리 다크: 어두운 종이(밤하늘 대신 갈색빛 회색 종이). */
    val PaperDark = PathPalette(
        paper = true,
        bgTop = Color(0xFF23211D),
        bgBottom = Color(0xFF1D1B18),
        label = Color(0xFFECE6DA),
        muted = Color(0xFFA39C90),
        glass = Color(0xFFECE6DA),
        hand = Color(0xFF9CC6DE),
        rule = Color(0xFF9CC6DE).copy(alpha = 0.12f),
        margin = Color(0xFFD97757).copy(alpha = 0.40f),
        panel = Color(0xFF2E2B26),
        accentText = Color(0xFF9CC6DE),
    )

    var current: PathPalette by mutableStateOf(Sky)
}
