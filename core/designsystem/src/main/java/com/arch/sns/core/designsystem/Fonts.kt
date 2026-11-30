package com.arch.sns.core.designsystem

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont

/**
 * 글꼴: 제목·리드·블록 타이틀은 Noto Serif KR, 본문·칸·UI는 Noto Sans KR. 둘 다 SIL OFL.
 * 한글 글꼴은 굵기 하나에 수 MB라 앱에 넣지 않고, Google Play 서비스의 다운로드 가능한 글꼴로 받는다.
 * 받기 전이나 받지 못하면 시스템 글꼴로 그린다.
 */
private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

private fun family(name: String, vararg weights: FontWeight): FontFamily {
    val font = GoogleFont(name)
    return FontFamily(weights.map { Font(googleFont = font, fontProvider = provider, weight = it) })
}

/** 매거진 세리프: 제목(ExtraBold), 리드·블록 타이틀(SemiBold), 인용(Normal) */
val SerifFamily: FontFamily = family(
    "Noto Serif KR",
    FontWeight.Normal,
    FontWeight.SemiBold,
    FontWeight.ExtraBold,
)

/** 산세리프: 본문(Normal), 라벨(Medium), 강조(Bold) */
val SansFamily: FontFamily = family(
    "Noto Sans KR",
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.Bold,
)

/** 손글씨(다이어리 값·쪽지). Google Fonts Gaegu. */
val GaeguFamily: FontFamily = family(
    "Gaegu",
    FontWeight.Normal,
    FontWeight.Bold,
)

/** 명조(다이어리 타이틀). Google Fonts Gowun Batang. */
val GowunBatangFamily: FontFamily = family(
    "Gowun Batang",
    FontWeight.Normal,
    FontWeight.Bold,
)

/**
 * 샵 글꼴 id → [FontFamily](2026-11-23).
 * 유료·미등록 id는 기본으로 떨어진다.
 */
object ShopFonts {
    fun hand(id: String?): FontFamily = when (id?.trim()?.lowercase()) {
        "gaegu" -> GaeguFamily
        "premium-hand" -> GaeguFamily // 결제 전엔 Gaegu로 미리보기 자리만
        "noto-sans", null, "" -> SansFamily
        else -> SansFamily
    }

    fun title(id: String?): FontFamily = when (id?.trim()?.lowercase()) {
        "gowun-batang" -> GowunBatangFamily
        "noto-serif", null, "" -> SerifFamily
        else -> SerifFamily
    }
}
