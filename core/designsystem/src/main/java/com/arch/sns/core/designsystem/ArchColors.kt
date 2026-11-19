package com.arch.sns.core.designsystem

import androidx.compose.ui.graphics.Color

/**
 * 아치 브랜드 색(2026-11-12). 첫 화면·가입(밤하늘)·연결 화면(캔버스와 그 위 시트)이 이 값을 함께 쓴다.
 * 강조색은 하늘색 하나. 금빛은 별자리의 큰 별(첫 기록)에만.
 * 밤하늘 위 유리·선·스크림·메달은 여기(2026-11-18) — 화면 파일에 `Color(0x…)`를 두지 않는다.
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
    /** 캔버스 궤도·전자 궤도 선. */
    val skyLine = Color(0xFFC8D4F0)
    /** 빈 분류 칸 대체색. */
    val skyFallback = Color(0xFFC9D2EA)

    // 밤하늘 위 UI(로그인·공유·통계·맵 탭·오버레이)
    /** 반투명 입력·유리 칸. */
    val glass = Color(0x14FFFFFF)
    /** 포커스된 입력 칸. */
    val glassFocus = Color(0x22FFFFFF)
    val glassTop = Color(0x17FFFFFF)
    val glassBottom = Color(0x0AFFFFFF)
    val glassBorder = Color(0x24FFFFFF)
    val glassHairline = Color(0x1AFFFFFF)
    /** 별빛 20% 테두리·핸들. */
    val starFaint = Color(0x33E7ECF7)
    /** 모달 스크림. */
    val scrim = Color(0x99050812)
    /** 연결 화면 위 안내 오버레이. */
    val overlay = Color(0xB30A0E1C)
    /** 맵 탭·드롭다운 판. */
    val panel = Color(0xE6121A2E)
    val panelSolid = Color(0xF0121A2E)
    /** 어두운 바탕 위 성공·확인. */
    val ok = Color(0xFF8BE3B0)
    /** 통계 상승 점. */
    val rise = Color(0xFFF0A882)
    val medalGold = Color(0xFFD4A53C)
    val medalSilver = Color(0xFFA9B0B8)
    val medalBronze = Color(0xFFB8794A)
    /** 우주 보기 태그 종이(밤하늘 위 미색). */
    val tagCream = Color(0xFFFFFDF8)
    val tagFold = Color(0xFFE2DBCE)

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
