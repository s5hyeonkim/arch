package com.arch.sns.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily

/**
 * 스킨의 **토큰·슬롯**(2026-11-23).
 * - 토큰: 같은 뼈대에 넣는 색·글꼴·장식 여부
 * - 슬롯: 그 자리에 그릴 부품 종류(점 vs 도장…). 화면 파일은 복제하지 않는다
 * - 글꼴·도장·스티커 팩 id는 샵 [UiShop]에서 옴
 * id·기본 보기는 domain [com.arch.sns.core.domain.graph.UiSkin].
 */
@Immutable
data class ArchSkinTokens(
    val idWire: String,
    /** 값·메모에 손글씨 결(다이어리). 글꼴은 [handFamily]. */
    val handValues: Boolean,
    val handFamily: FontFamily,
    val titleFamily: FontFamily,
    /** 달력·타임라인 점 모눈 종이 바탕. */
    val dottedPaper: Boolean,
    val dayMark: DayMarkSlot,
    val periodMark: PeriodMarkSlot,
    val cover: CoverSlot,
    val fieldValue: FieldValueSlot,
    /** 타임라인 모양(2026-11-30). 다이어리는 목차 쪽. */
    val timeline: TimelineSlot = TimelineSlot.Rail,
    /** 기록 안(가운데 기록 + 하위)의 모양(2026-11-30). 다이어리는 한 쪽. */
    val orbit: OrbitSlot = OrbitSlot.Atom,
    /** 길 찾기 바탕을 종이로(2026-11-30, 다이어리). 라이트 크림·다크 어두운 종이. */
    val paperBackground: Boolean = false,
    /** 샵 도장 팩 id(`diary-stamp-basic`…). */
    val stampPackId: String = "diary-stamp-basic",
    /** 샵 스티커 팩 id. 표시만(편집기는 나중). */
    val stickerPackId: String = "diary-sticker-basic",
) {
    /** 궤도·표·장소·통계는 장식을 거의 안 입힘(빽빽한 정보). */
    val decoratesDenseViews: Boolean get() = false

    /** 인장 등 유료 자리 팩이면 true(결제는 나중, 보유 시에만 들어옴). */
    val stampIsSeal: Boolean get() = stampPackId == "diary-stamp-seal"
}

/** 날짜 칸 안(슬롯). */
enum class DayMarkSlot { DotTitle, Stamp }

/** 기간 표시(슬롯). */
enum class PeriodMarkSlot { Bar, Tape }

/** 대표 사진(슬롯). */
enum class CoverSlot { Round, Polaroid }

/** 항목 값(슬롯). */
enum class FieldValueSlot { Default, Hand }

/** 타임라인(슬롯, 2026-11-30): 시각 | 선과 점 | 줄 / 목차 쪽(`No.004  타이틀 ······ 06:40`). */
enum class TimelineSlot { Rail, Toc }

/** 기록 안(슬롯, 2026-11-30): 가운데 원자 + 궤도 / 줄 공책 한 쪽(하위 리스트). */
enum class OrbitSlot { Atom, Page }

val LocalArchSkin = staticCompositionLocalOf { ArchSkin.Default }

/** 샵에서 고른 글꼴·토큰 팩(도메인 UiShop과 맞춤). */
data class ArchSkinDecor(
    val handFontId: String = "noto-sans",
    val titleFontId: String = "noto-serif",
    val stampPackId: String = "diary-stamp-basic",
    val stickerPackId: String = "diary-sticker-basic",
)

object ArchSkin {
    val Default = ArchSkinTokens(
        idWire = "default",
        handValues = false,
        handFamily = SansFamily,
        titleFamily = SerifFamily,
        dottedPaper = false,
        dayMark = DayMarkSlot.DotTitle,
        periodMark = PeriodMarkSlot.Bar,
        cover = CoverSlot.Round,
        fieldValue = FieldValueSlot.Default,
    )

    val Diary = ArchSkinTokens(
        idWire = "diary",
        handValues = true,
        handFamily = GaeguFamily,
        titleFamily = GowunBatangFamily,
        dottedPaper = true,
        dayMark = DayMarkSlot.Stamp,
        periodMark = PeriodMarkSlot.Tape,
        cover = CoverSlot.Polaroid,
        fieldValue = FieldValueSlot.Hand,
        timeline = TimelineSlot.Toc,
        orbit = OrbitSlot.Page,
        paperBackground = true,
    )

    fun ofWire(wire: String?, decor: ArchSkinDecor = ArchSkinDecor()): ArchSkinTokens {
        val base = when (wire?.trim()?.lowercase()) {
            "diary" -> Diary
            else -> Default
        }
        // 샵에서 글꼴을 따로 고르지 않았으면(기본 id) 스킨 자체 글꼴(다이어리: 개구·고운바탕, 2026-11-30).
        val pickedHand = decor.handFontId.trim().lowercase().let { it.isNotEmpty() && it != "noto-sans" }
        val pickedTitle = decor.titleFontId.trim().lowercase().let { it.isNotEmpty() && it != "noto-serif" }
        return base.copy(
            handFamily = if (pickedHand) ShopFonts.hand(decor.handFontId) else base.handFamily,
            titleFamily = if (pickedTitle) ShopFonts.title(decor.titleFontId) else base.titleFamily,
            stampPackId = decor.stampPackId,
            stickerPackId = decor.stickerPackId,
        )
    }
}
