package com.arch.sns.core.domain.graph

import kotlin.math.max
import kotlin.math.min

/**
 * 길 찾기 화면 크기 대응(2026-11-17, 명세 "화면 크기").
 * 화면 **폭·높이(dp)**로 한 번에 정한다. 회전·접기·펼치기로 폭/높이가 바뀌면 [of]를 다시 호출하면 된다(화면은 그리기만).
 *
 * | 크기 | 폭 | 예 |
 * | Cover | 340dp 미만 | 폴더블을 접은 바깥 화면(궤도·점 수만 좁게, 그 밖은 Phone과 같음) |
 * | Phone | 340~599dp | 보통 폰 |
 * | Fold | 600~839dp | 폴더블을 편 화면, 작은 태블릿 세로 |
 * | Tablet | 840dp 이상 | 태블릿, 폴더블 가로 |
 *
 * 세로로 긴 화면([tall]: 높이/폭 ≥ 1.45)이면 [gap]·[fieldsMaxH]를 더 쓴다.
 * 세로가 아주 짧으면([short]: 실제 높이 &lt; 480) [layoutHeight]를 600으로 두고 화면은 위아래로 민다.
 * [wide](옆 배치)는 Fold·Tablet이어도 **짧은 변 ≥ [WIDE_MIN]**일 때만(폰 가로는 폭만 Fold여도 옆 배치 안 함).
 * 세로 자리(원자·항목·궤도·표)는 [Vert] 상수와 [Spec] 헬퍼만 쓴다(화면은 그리기만).
 */
object PathSizing {
    enum class Size { Cover, Phone, Fold, Tablet }

    /** 짧은 화면 판별·가상 높이(dp). */
    const val SHORT_H = 480f
    const val SHORT_LAYOUT_H = 600f
    /** 옆 배치(wide)·항목 밴드: 짧은 변이 이 값 이상일 때만. */
    const val WIDE_MIN = 600f

    /**
     * 세로 자리 상수(dp). PathView·표·검색은 이 값과 [Spec] 헬퍼만 쓴다(2026-11-17).
     */
    object Vert {
        /** Fold·Tablet 원자 위 여백(예전 96의 70% — 위 공간 30% 축소, 2026-11-17). */
        const val SIDE_TOP = 67.2f
        /** Fold·Tablet 원자 위 여백은 화면 높이의 10%(최소 [SIDE_TOP], 2026-11-19). 큰 세로 화면에서 내용이 위로 몰리지 않게. */
        const val SIDE_TOP_FRAC = 0.10f
        /**
         * 항목·링크 아래끝과 궤도 UI 사이 빈 여유(dp).
         * 실제 itemY는 [Spec.orbitClearance](= 이 값 + 옆 칸 호 상승 + 칸 UI 위쪽).
         */
        /** 링크 아래~궤도 UI 빈 여유(조금 줄임, 2026-11-17). */
        const val ORBIT_GAP = 16f
        /** 궤도 칸(구슬·제목)이 호 점보다 위로 뻗는 대략 높이(dp). */
        const val ORBIT_SLOT_ABOVE = 52f
        /** 궤도 칸(구슬 아래 반·제목·요약)이 호 점보다 아래로 뻗는 대략 높이(dp, 2026-11-19). */
        const val ORBIT_SLOT_BELOW = 76f
        /** 궤도를 띠 쪽으로 당길 때 남기는 최소 여유(구슬·제목 위쪽만, 2026-11-19). */
        const val ORBIT_MIN_CLEAR = ORBIT_SLOT_ABOVE + 6f
        /** 처음 화면 최근 기록 줄 위쪽. 머리(위 18dp + 두 줄 약 50dp) 아래 12dp 안팎(2026-11-19, 92→80). */
        const val RECENT_TOP = 80f
        /** 폰 원자 자리 비율(예전 0.24의 70% — 위 공간 30% 축소, 2026-11-17). */
        const val ATOM_Y_FRAC = 0.168f
        const val HOME_ITEM_Y_FRAC = 0.56f
        const val HOME_ITEM_Y_MIN = 300f
        const val QUERY_ITEM_Y_FRAC = 0.5f
        /** 찾기 타겟(🔍·검색어) 세로 자리. 조금 위로(2026-11-23: 0.26→0.18). */
        const val QUERY_HEAD_FRAC = 0.18f
        /** 원자/시간 줄 → 항목(+5, 2026-11-17). 시간 줄이 있으면 +5 더(2026-11-18). */
        const val MID_SIDE_LINE = 158f
        const val MID_NO_LINE = 201f
        /** 시간 줄 → 항목(+5). 원자→타임라인 30% 축소 반영(2026-11-17). +5 더(2026-11-18). */
        const val BAND_BELOW_LINE = 191.2f
        const val BAND_NO_LINE = 155f
        /** 항목 ↔ 링크 띠 간격(dp). wide / 폰. */
        const val BAND_GAP_WIDE = 20f
        const val BAND_GAP_PHONE = 15f
        const val ITEM_WIDE = 300f
        /** 시간 줄 있을 때 궤도 바닥값(원자→타임라인 30% 축소, 2026-11-17). */
        const val ITEM_BELOW_LINE = 283.2f
        const val ITEM_PHONE = 232f
        /** 폰 원자→회차 줄(예전 156의 70%, 2026-11-17). */
        const val PHONE_TIMELINE = 109.2f
        const val PHONE_ATOM_NUDGE = 46f
        /**
         * 처음 화면 표·타임라인·장소 위쪽. 머리(`기록 N  이번 주 N`) 아래 끝이 약 68dp라
         * 간격 68 → 34dp로 반(2026-11-19, 136→102).
         */
        const val TABLE_TOP_HOME = 102f
        /** crumbs·도구 줄(위 12 + 36 = 48) 아래 표 칩까지 20dp(2026-11-18: 40에서 절반으로). */
        const val TABLE_TOP_PATH = 68f
        /** 표 전용 전체 화면: 도구 줄만(위 12 + 누르는 영역 36 + 여유). */
        const val TABLE_TOP_IMMERSIVE = 56f
        const val TABLE_QUERY_EXTRA = 96f
        /**
         * 표·타임라인 아래 여백(검색 보일 때). 검색창 50 + 아래 14 + 틈 ~48.
         * 2026-11-23: 83→112 — 스크롤이 아래 찾기와 겹치지 않게.
         */
        const val TABLE_BOTTOM_OMNI = 112f
        /** 손잡이만(검색 숨김). 얇은 막대 28 + 아래 8(2026-11-23: 찾기 버튼 72→36). */
        const val TABLE_BOTTOM_HANDLE = 36f
        const val TABLE_TOP_TABLET_EXTRA = 10f
        /** 검색줄 아래 여백: 표·타임라인 14, 궤도 28. */
        const val SEARCH_BOTTOM_TABLE = 14f
        const val SEARCH_BOTTOM_ORBIT = 28f
        /** 표 모드에서 바깥 탭으로 검색 숨길 때 위·아래 뚫린 여백. */
        const val OMNI_DISMISS_TOP = 56f
        const val OMNI_DISMISS_BOTTOM = 140f
        const val TOOL_HIT = 36f
        const val TOOL_GAP = 4f
    }

    /**
     * [spacing] 하위 줄 칸 사이(dp), [radius] 궤도 반지름(dp), [step] 칸 사이 각도(rad), [reach] 가운데에서 몇 칸까지 그리나,
     * [visible] 온전히 보이는 칸 수(홀수), [barMax] 입력줄·최근 기록·칩의 최대 폭(dp),
     * [chromePad] crumbs 왼쪽·도구 버튼 오른쪽·표 좌우 공통 여백(dp). Tablet만 더 넓다.
     * [pageMax] 통계·새 기록 본문의 최대 폭(dp), [recentCount] 첫 화면 최근 기록 칸 수,
     * [gap] 원자와 시간 줄·하위 줄 사이 거리 배율, [fieldsMaxH] 궤도 항목 구역 최대 높이(dp; wide는 더 큼, 폰·Cover ≤112),
     * [lineDots] 회차 줄에 한 화면에 그리는 점 수, [tall] 세로로 긴 화면 여부,
     * [short] 실제 높이가 [SHORT_H] 미만, [layoutHeight] 배치에 쓰는 높이([short]면 [SHORT_LAYOUT_H]),
     * [wide] Fold·Tablet이고 짧은 변 ≥ [WIDE_MIN](옆 시간 줄·항목 밴드·큰 crumbs).
     */
    /** 회차 줄 배치([Spec.dotRow]). 모두 dp. */
    data class DotRow(val gap: Float, val start: Float, val length: Float, val content: Float, val scrolls: Boolean)

    /** 회차 줄 양 끝 여백(날짜 글자 반 폭). 줄 길이는 고정, 점만 나눈다(2026-11-18). */
    const val DOT_INSET = 28f

    data class Spec(
        val size: Size,
        val spacing: Float,
        val radius: Float,
        val step: Float,
        val reach: Float,
        val visible: Int,
        val barMax: Float,
        val chromePad: Float,
        val pageMax: Float,
        val recentCount: Int,
        val gap: Float,
        val fieldsMaxH: Float,
        val lineDots: Int,
        val tall: Boolean,
        val short: Boolean,
        val layoutHeight: Float,
        /** Fold·Tablet + 짧은 변 ≥ [WIDE_MIN]. 폰 가로는 크기만 Fold여도 false. */
        val wide: Boolean,
    ) {
        val isTablet: Boolean get() = size == Size.Tablet

        val isCover: Boolean get() = size == Size.Cover

        /** 태블릿: 길 찾기와 상세를 나란히(두 칸). */
        val dualPane: Boolean get() = isTablet

        /** 표 분류 칩을 몇 개까지 펼칠지. Cover는 3, 그 밖은 5. */
        val tableChipLimit: Int get() = if (isCover) 3 else 5

        /** 가운데 원자 자리(위에서부터, [layoutHeight] 기준). */
        fun atomY(): Float = layoutHeight * Vert.ATOM_Y_FRAC

        /** Fold·Tablet: 항목·링크 구역 위쪽. [sideLine]이면 옆 시간 줄 높이만큼 더 낮춤. */
        fun midTop(sideLine: Boolean): Float =
            sideTop() + (if (sideLine) Vert.MID_SIDE_LINE else Vert.MID_NO_LINE) * gap

        /** Fold·Tablet 원자 위쪽: 높이의 10%, 최소 [Vert.SIDE_TOP]. 폰은 [Vert.SIDE_TOP] 그대로(폰은 [atomY]를 쓴다). */
        fun sideTop(): Float = if (wide) max(Vert.SIDE_TOP, layoutHeight * Vert.SIDE_TOP_FRAC) else Vert.SIDE_TOP

        /** 폰: 링크 쪽지 띠 위쪽. */
        fun bandTop(atomY: Float, belowLine: Boolean): Float =
            atomY + (if (belowLine) Vert.BAND_BELOW_LINE else Vert.BAND_NO_LINE) * gap

        /** 폰: 회차 줄 위쪽. */
        fun phoneTimelineY(atomY: Float): Float = atomY + Vert.PHONE_TIMELINE * gap

        /**
         * 궤도 가운데가 내려갈 수 있는 아래 한계까지 화면 바닥에서 띄울 거리(2026-11-19): 검색줄(또는 손잡이) + 궤도 칸 아래쪽.
         * 가로 태블릿처럼 낮은 화면에서 항목·링크 띠가 길면 궤도가 검색줄에 겹쳤다.
         */
        fun orbitFloorGap(omniHidden: Boolean): Float = tableBottom(omniHidden) + Vert.ORBIT_SLOT_BELOW

        /** 찾기 머리 위쪽. */
        fun queryHeadY(): Float = layoutHeight * Vert.QUERY_HEAD_FRAC

        /**
         * 항목·링크 구역 아래끝 → 궤도 칸 가운데까지.
         * 가운데 칸만 보면 부족하다: 옆 칸이 호를 따라 올라오고([radius]·[step]·[reach]),
         * 구슬·제목도 호 점 위에 있어서 링크·항목과 겹친다(2026-11-17).
         */
        fun orbitClearance(): Float {
            val ang = (reach * step).coerceAtMost(1.2f)
            val rise = radius * (1f - kotlin.math.cos(ang.toDouble()).toFloat())
            return Vert.ORBIT_GAP + Vert.ORBIT_SLOT_ABOVE + rise
        }

        /**
         * 하위 궤도 칸 가운데. UI는 기록 화면에서 SubcomposeLayout으로 띠 높이+clearance를 넘기고,
         * 처음·찾기·띠 비었을 때는 이 바닥값([measuredClear]=0).
         */
        fun itemY(
            home: Boolean,
            hasQuery: Boolean,
            wide: Boolean,
            belowLine: Boolean,
            atomY: Float,
            measuredClear: Float = 0f,
        ): Float {
            if (measuredClear > 0f) return measuredClear
            return when {
                home -> max(layoutHeight * Vert.HOME_ITEM_Y_FRAC, Vert.HOME_ITEM_Y_MIN)
                hasQuery -> layoutHeight * Vert.QUERY_ITEM_Y_FRAC
                wide -> atomY + Vert.ITEM_WIDE * gap
                belowLine -> atomY + Vert.ITEM_BELOW_LINE * gap
                else -> atomY + Vert.ITEM_PHONE * gap
            }
        }

        /**
         * 표·타임라인 위 여백.
         * [tableImmersive]: 표 모드 전체 화면 — 머리·경로를 숨기고 도구 줄만 남길 때.
         * 찾기 머리는 그대로 두므로 [hasQuery]면 일반 여백.
         */
        fun tableTop(home: Boolean, hasQuery: Boolean, tableImmersive: Boolean = false): Float = when {
            tableImmersive && !hasQuery -> Vert.TABLE_TOP_IMMERSIVE
            home -> Vert.TABLE_TOP_HOME
            hasQuery -> queryHeadY() + Vert.TABLE_QUERY_EXTRA
            else -> Vert.TABLE_TOP_PATH
        }

        /** 표·타임라인 아래 여백: 검색 보이면 [Vert.TABLE_BOTTOM_OMNI], 손잡이만이면 HANDLE. */
        fun tableBottom(omniHidden: Boolean): Float =
            if (omniHidden) Vert.TABLE_BOTTOM_HANDLE else Vert.TABLE_BOTTOM_OMNI

        /** 검색·손잡이 줄 아래 여백. */
        fun searchBottom(tableOn: Boolean): Float =
            if (tableOn) Vert.SEARCH_BOTTOM_TABLE else Vert.SEARCH_BOTTOM_ORBIT

        /**
         * short로 들어갈 때 검색을 숨기고, short가 풀리면 표/타임라인이 아닐 때만 다시 연다.
         * 반환: 적용할 omniHidden(null이면 바꾸지 않음).
         */
        fun omniHiddenForShortChange(
            wasShort: Boolean,
            nowShort: Boolean,
            tableOrTimeline: Boolean,
        ): Boolean? = when {
            !wasShort && nowShort -> true
            wasShort && !nowShort && !tableOrTimeline -> false
            else -> null
        }

        /**
         * 회차 줄 배치(2026-11-18). **줄 길이는 회차 수와 관계없이 고정**(양 끝 [DOT_INSET]을 뺀 폭).
         * 점만 그 위에 고르게 나눈다. 밀기·최대 간격 없음.
         * [width]는 줄 폭(dp). [DotRow.start] 첫 점 가운데 x, [DotRow.length] 첫~마지막 점(곧 고정 줄 길이).
         */
        /**
         * 회차 줄에 보일 회차 구간(2026-11-24). [count]가 [lineDots] 이하면 전부.
         * 넘으면 [lineDots]개만: [start]가 없으면 지금 회차([current])가 들어가게, 되도록 최근 쪽.
         * [start]가 있으면(‹ ›로 넘긴 뒤) 그 자리부터(지금 회차가 빠져도 됨).
         */
        fun dotWindow(count: Int, current: Int, start: Int? = null): IntRange {
            val max = lineDots.coerceAtLeast(1)
            if (count <= max) return 0 until count
            val last = count - max
            val s = when {
                start != null -> start.coerceIn(0, last)
                current < 0 -> last
                current >= last -> last
                else -> (current - max / 2).coerceIn(0, last)
            }
            return s until s + max
        }

        fun dotRow(count: Int, width: Float): DotRow {
            val n = count.coerceAtLeast(1)
            val length = (width - 2 * DOT_INSET).coerceAtLeast(0f)
            val start = DOT_INSET
            if (n == 1) return DotRow(gap = 0f, start = start, length = 0f, content = width, scrolls = false)
            val gap = length / (n - 1)
            return DotRow(gap, start, length, content = width, scrolls = false)
        }

        /**
         * 두 칸 등으로 길 찾기 칸만 좁아질 때: 궤도 수치([pane])는 칸 폭, **wide·항목·세로 배치**는 이(화면) Spec을 유지.
         * 안 그러면 왼쪽 칸 폭이 WIDE_MIN 아래로 떨어져 항목 밴드가 사라진다(2026-11-17).
         */
        fun forPathPane(pane: Spec): Spec = pane.copy(
            wide = wide,
            fieldsMaxH = fieldsMaxH,
            chromePad = chromePad,
            short = short,
            layoutHeight = layoutHeight,
            gap = gap,
            tall = tall,
            lineDots = lineDots,
            recentCount = recentCount,
            pageMax = pageMax,
        )
    }

    fun sizeOf(widthDp: Float): Size = when {
        widthDp < 340f -> Size.Cover
        widthDp < 600f -> Size.Phone
        widthDp < 840f -> Size.Fold
        else -> Size.Tablet
    }

    /**
     * [heightDp]는 **실제** 화면 높이. 짧으면 [short]=true이고 배치는 [layoutHeight](=600) 기준으로 한다.
     */
    fun of(widthDp: Float, heightDp: Float): Spec {
        val w = max(widthDp, 240f)
        val rawH = max(heightDp, 1f)
        val short = rawH < SHORT_H
        val h = if (short) SHORT_LAYOUT_H else max(rawH, 240f)
        val size = sizeOf(w)
        // 칸 사이: 폰은 폭의 28.5%(360dp에서 103dp), 좁으면 100dp 아래로 줄이지 않고, 넓으면 124dp에서 멈춘다(칸이 늘어난다).
        val spacing = (w * 0.285f).coerceIn(100f, 124f)
        // 반지름: 폰은 폭의 95%. 넓은 화면은 양 끝 칸이 80dp 넘게 떠오르지 않게 더 크게(완만하게).
        val radius = max(w * 0.95f, w * w / 640f)
        val step = spacing / radius
        val half = w / 2f / spacing
        val reach = half + 0.85f
        // 양 끝에 반쯤 걸친 칸은 세지 않는다.
        val visible = (2 * ((half - 0.3f).toInt()) + 1).coerceAtLeast(1)
        // 세로로 긴 화면(세운 태블릿·폴더블, 회전해도 높이/폭으로 다시 판별). short면 layoutHeight 기준.
        val tall = h / w >= 1.45f
        // 세로 간격 배율 상한: 긴 화면도 1.35(2026-11-19, 1.6이면 태블릿 세로가 휑했다).
        val gap = if (h > 820f) min(h / 760f, if (tall) 1.35f else 1.3f) else 1f
        // Fold·Tablet 폭: 검색창 90%·최근 5. Cover·Phone: 검색 560·최근 3.
        val wideBand = size == Size.Fold || size == Size.Tablet
        // 옆 배치: 폭 클래스와 별도로 짧은 변이 충분할 때만(폰 가로 760×360 → size=Fold, wide=false).
        val wide = wideBand && min(w, rawH) >= WIDE_MIN
        val barMax = if (wideBand) w * 0.9f else 560f
        // crumbs 왼쪽 = 버튼 오른쪽 = 표 좌우. Tablet만 더 넓게.
        val chromePad = if (size == Size.Tablet) 24f else 8f
        val recentCount = if (wideBand) 5 else 3
        // 항목 구역: wide는 넓게, 폰·Cover·폰 가로(!wide)도 궤도에 짧게(2026-11-17).
        val fieldsMaxH = when {
            wide && size == Size.Tablet -> if (tall) min(h * 0.26f, 300f) else min(h * 0.22f, 200f)
            wide && size == Size.Fold -> if (tall) min(h * 0.22f, 260f) else min(h * 0.18f, 160f)
            else -> min(h * 0.14f, 112f)
        }
        // 회차 줄 한 번에 보이는 점 수(2026-11-24: 폰 7, 넘으면 ‹ ›로 넘김).
        val lineDots = when (size) {
            Size.Cover -> 4
            Size.Phone -> 7
            Size.Fold -> 8
            Size.Tablet -> 12
        }
        return Spec(
            size = size,
            spacing = spacing,
            radius = radius,
            step = step,
            reach = reach,
            visible = visible,
            barMax = barMax,
            chromePad = chromePad,
            pageMax = 640f,
            recentCount = recentCount,
            gap = gap,
            fieldsMaxH = fieldsMaxH,
            lineDots = lineDots,
            tall = tall,
            short = short,
            layoutHeight = h,
            wide = wide,
        )
    }
}
