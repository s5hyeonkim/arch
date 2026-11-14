package com.arch.sns.core.designsystem

import androidx.compose.ui.graphics.Color

/**
 * 아치 브랜드 색(2026-11-12). 첫 화면·가입(밤하늘)·연결 화면(캔버스와 그 위 시트)이 이 값을 함께 쓴다.
 * 강조색은 하늘색 하나. 금빛은 별자리의 큰 별(첫 기록)에만.
 */
object ArchColors {
    // 밤하늘: 연결 화면 캔버스와 첫 화면·가입 화면 바탕
    val skyEdge = Color(0xFF0B1020)
    val sky = Color(0xFF0E1426)
    val skyGlow = Color(0xFF131B33)
    /** 첫 화면·가입 그라데이션 아래쪽(조금 더 밝은 남색). */
    val skyLift = Color(0xFF18213D)
    /** 어두운 바탕 위 글자·별. */
    val starlight = Color(0xFFE7ECF7)
    /** 어두운 바탕 위 흐린 글자. */
    val mist = Color(0xFF9AA6C4)

    // 종이: 시트·피드·프로필 바탕과 글자
    val paper = Color(0xFFFBF9F6)
    val ink = Color(0xFF1B1C1A)

    // 강조: 하늘색(밝은 바탕의 버튼·선택, 어두운 바탕의 주 버튼·포커스)
    val accent = Color(0xFFCDE3EF)
    val accentLight = Color(0xFFE6F1F7)
    val accentInk = Color(0xFF1D4A63)
    /** 어두운 바탕에서 하늘색 버튼 둘레에 번지는 빛. */
    val accentGlow = Color(0xFF8FC1DC)

    /** 별자리 큰 별만(첫 기록). */
    val starGold = Color(0xFFF2D58A)
}
