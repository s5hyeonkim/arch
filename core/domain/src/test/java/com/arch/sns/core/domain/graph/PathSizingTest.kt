package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos

class PathSizingTest {
    @Test
    fun sizesByWidth() {
        assertEquals(PathSizing.Size.Cover, PathSizing.sizeOf(320f))
        assertEquals(PathSizing.Size.Phone, PathSizing.sizeOf(360f))
        assertEquals(PathSizing.Size.Phone, PathSizing.sizeOf(412f))
        assertEquals(PathSizing.Size.Fold, PathSizing.sizeOf(673f))
        assertEquals(PathSizing.Size.Tablet, PathSizing.sizeOf(840f))
    }

    @Test
    fun phoneStaysAsBeforeAndWideScreensShowMore() {
        // 보통 폰(360dp): 예전 값 그대로(반지름 342, 각도 0.30, 2.6칸까지).
        val phone = PathSizing.of(360f, 760f)
        assertTrue(abs(phone.radius - 342f) < 0.5f)
        assertTrue(abs(phone.step - 0.30f) < 0.005f)
        assertTrue(abs(phone.reach - 2.6f) < 0.05f)
        assertEquals(3, phone.visible)
        assertEquals(560f, phone.barMax)
        assertEquals(8f, phone.chromePad)
        assertEquals(3, phone.recentCount)
        assertEquals(1f, phone.gap)
        // 폰도 궤도에 항목(짧게 ≤112). gap은 높이 760 < 820이라 1.
        assertTrue(phone.fieldsMaxH > 0f && phone.fieldsMaxH <= 112f)
        assertFalse(phone.wide)
        assertTrue(phone.tall)
        assertEquals(1f, phone.gap)
        // 접은 바깥 화면: 칸이 겹치지 않게 사이 100dp, Cover≈Phone(궤도·점만 다름)
        val cover = PathSizing.of(300f, 700f)
        assertEquals(100f, cover.spacing)
        assertTrue(cover.isCover)
        assertFalse(cover.wide)
        assertEquals(8f, cover.chromePad)
        assertEquals(3, cover.tableChipLimit)
        assertEquals(5, phone.tableChipLimit)
        // 편 폴더블과 태블릿: 칸 사이는 124dp에서 멈추고 보이는 칸이 늘어난다. 검색 90%, 최근 5.
        val fold = PathSizing.of(673f, 841f)
        val tablet = PathSizing.of(1280f, 800f)
        assertEquals(124f, fold.spacing)
        assertEquals(5, fold.visible)
        assertEquals(9, tablet.visible)
        assertEquals(673f * 0.9f, fold.barMax)
        assertEquals(8f, fold.chromePad)
        assertEquals(24f, tablet.chromePad)
        assertEquals(5, tablet.recentCount)
        assertTrue(fold.wide && !fold.isTablet)
        assertTrue(tablet.wide && tablet.isTablet)
        assertTrue(fold.fieldsMaxH > 0f && fold.fieldsMaxH <= 160f)
        assertTrue(tablet.fieldsMaxH > 0f && tablet.fieldsMaxH <= 200f)
        assertTrue(fold.gap > 1f)
        // 양 끝 칸이 80dp 넘게 떠오르지 않는다
        for (s in listOf(fold, tablet)) {
            val edge = (s.reach - 0.85f) * s.step
            assertTrue(s.radius * (1 - cos(edge)) <= 81f)
        }
    }

    @Test
    fun galaxyTabS9AndZFold8() {
        // 갤럭시 탭 S9(11형, 2560x1600, 800x1280dp)
        val tabPortrait = PathSizing.of(800f, 1280f)
        val tabLandscape = PathSizing.of(1280f, 800f)
        assertEquals(PathSizing.Size.Fold, tabPortrait.size)
        assertEquals(5, tabPortrait.visible)
        // 세로로 길어 세로 간격과 항목 구역을 더 쓴다(2026-11-17)
        assertTrue(tabPortrait.tall)
        assertEquals(1.35f, tabPortrait.gap)
        assertEquals(128f, tabPortrait.sideTop(), 0.01f)
        assertEquals(80f, tabLandscape.sideTop(), 0.01f)
        assertEquals(260f, tabPortrait.fieldsMaxH)
        assertFalse(tabLandscape.tall)
        assertEquals(1f, tabLandscape.gap)
        assertTrue(PathSizing.of(900f, 1400f).fieldsMaxH > 200f)
        assertEquals(PathSizing.Size.Tablet, tabLandscape.size)
        assertEquals(9, tabLandscape.visible)
        // 갤럭시 Z 폴드8(안 7.6형 1848x2448, 바깥 1248x1972. 밀도 2.625로 어림한 dp)
        val foldMain = PathSizing.of(704f, 933f)
        val foldMainLandscape = PathSizing.of(933f, 704f)
        val foldCover = PathSizing.of(475f, 751f)
        assertEquals(PathSizing.Size.Fold, foldMain.size)
        assertEquals(5, foldMain.visible)
        assertEquals(PathSizing.Size.Tablet, foldMainLandscape.size)
        assertEquals(7, foldMainLandscape.visible)
        assertEquals(PathSizing.Size.Phone, foldCover.size)
        assertEquals(3, foldCover.visible)
    }

    @Test
    fun rotationSwapsSizeClassAndChromePad() {
        // 탭 S9: 세로 Fold(8dp) ↔ 가로 Tablet(24dp). 회전하면 of(w,h)만 다시 부르면 된다.
        val portrait = PathSizing.of(800f, 1280f)
        val landscape = PathSizing.of(1280f, 800f)
        assertEquals(PathSizing.Size.Fold, portrait.size)
        assertEquals(PathSizing.Size.Tablet, landscape.size)
        assertEquals(8f, portrait.chromePad)
        assertEquals(24f, landscape.chromePad)
        assertEquals(8, portrait.lineDots)
        assertEquals(12, landscape.lineDots)
        assertTrue(portrait.fieldsMaxH > landscape.fieldsMaxH)
        // 폰 가로: 폭은 Fold 대역이어도 짧은 변 < WIDE_MIN → 옆 배치 안 함(2026-11-17).
        val phonePort = PathSizing.of(360f, 760f)
        val phoneLand = PathSizing.of(760f, 360f)
        assertEquals(PathSizing.Size.Phone, phonePort.size)
        assertEquals(PathSizing.Size.Fold, phoneLand.size) // 760은 Fold 대역(궤도 칸·점)
        assertFalse(phonePort.wide)
        assertFalse(phoneLand.wide)
        assertTrue(phoneLand.fieldsMaxH > 0f && phoneLand.fieldsMaxH <= 112f)
        assertTrue(landscape.wide && landscape.dualPane)
        assertTrue(portrait.wide && !portrait.dualPane)
    }

    @Test
    fun wideNeedsShortSideAtLeastWideMin() {
        // 짧은 변 599 → Fold여도 wide false. 600 → true.
        assertFalse(PathSizing.of(700f, 599f).wide)
        assertTrue(PathSizing.of(700f, 600f).wide)
        assertFalse(PathSizing.of(800f, 400f).wide) // short + 짧은 변 부족
    }

    @Test
    fun shortHeightUsesVirtualLayoutHeight() {
        // 실제 높이 400 → short, 배치는 600. 검색 숨김은 UI.
        val short = PathSizing.of(800f, 400f)
        assertTrue(short.short)
        assertEquals(600f, short.layoutHeight)
        assertEquals(PathSizing.Size.Fold, short.size)
        val tallEnough = PathSizing.of(800f, 500f)
        assertFalse(tallEnough.short)
        assertEquals(500f, tallEnough.layoutHeight)
    }

    @Test
    fun lineDotsPerSize() {
        // lineDots는 화면 크기 표기용(줄 배치는 고정 길이·점만 나눔, 2026-11-18).
        assertEquals(4, PathSizing.of(320f, 700f).lineDots)
        assertEquals(7, PathSizing.of(400f, 800f).lineDots)
        assertEquals(8, PathSizing.of(704f, 933f).lineDots)
        assertEquals(8, PathSizing.of(800f, 1280f).lineDots)
        assertEquals(12, PathSizing.of(900f, 1280f).lineDots)
    }

    @Test
    fun verticalHelpersMatchFormerPathViewConstants() {
        val phone = PathSizing.of(360f, 760f)
        val atomY = phone.atomY()
        assertEquals(760f * PathSizing.Vert.ATOM_Y_FRAC, atomY, 0.01f)
        assertEquals(PathSizing.Vert.SIDE_TOP + PathSizing.Vert.MID_NO_LINE, phone.midTop(sideLine = false), 0.01f)
        assertEquals(atomY + PathSizing.Vert.BAND_NO_LINE, phone.bandTop(atomY, belowLine = false), 0.01f)
        assertEquals(atomY + PathSizing.Vert.PHONE_TIMELINE, phone.phoneTimelineY(atomY), 0.01f)
        assertEquals(atomY + PathSizing.Vert.BAND_BELOW_LINE, phone.bandTop(atomY, belowLine = true), 0.01f)
        assertEquals(maxOf(760f * 0.56f, 300f), phone.itemY(home = true, hasQuery = false, wide = false, belowLine = false, atomY = atomY), 0.01f)
        assertEquals(atomY + 232f, phone.itemY(home = false, hasQuery = false, wide = false, belowLine = false, atomY = atomY), 0.01f)
        assertEquals(atomY + PathSizing.Vert.ITEM_BELOW_LINE, phone.itemY(home = false, hasQuery = false, wide = false, belowLine = true, atomY = atomY), 0.01f)
        // 측정값이 있으면 바닥과 상관없이 측정값(항목이 늘면 궤도만 내려감).
        assertEquals(500f, phone.itemY(home = false, hasQuery = false, wide = false, belowLine = false, atomY = atomY, measuredClear = 500f), 0.01f)
        assertEquals(200f, phone.itemY(home = false, hasQuery = false, wide = false, belowLine = false, atomY = atomY, measuredClear = 200f), 0.01f)
        // 궤도 clear: 여유 + 칸 UI 위 + 옆 칸 호 상승(가운데만 비우면 링크와 겹침).
        val clear = phone.orbitClearance()
        assertTrue(clear > PathSizing.Vert.ORBIT_GAP + PathSizing.Vert.ORBIT_SLOT_ABOVE)
        assertTrue(clear > 120f)
        assertEquals(102f, phone.tableTop(home = true, hasQuery = false), 0.01f)
        assertEquals(68f, phone.tableTop(home = false, hasQuery = false), 0.01f)
        assertEquals(56f, phone.tableTop(home = true, hasQuery = false, tableImmersive = true), 0.01f)
        assertEquals(56f, phone.tableTop(home = false, hasQuery = false, tableImmersive = true), 0.01f)
        // 찾기 머리는 전체 화면이어도 자리를 비움.
        assertEquals(
            phone.queryHeadY() + PathSizing.Vert.TABLE_QUERY_EXTRA,
            phone.tableTop(home = false, hasQuery = true, tableImmersive = true),
            0.01f,
        )
        assertEquals(112f, phone.tableBottom(omniHidden = false), 0.01f)
        assertEquals(36f, phone.tableBottom(omniHidden = true), 0.01f)
        val fold = PathSizing.of(800f, 1280f)
        assertEquals(fold.sideTop() + PathSizing.Vert.MID_SIDE_LINE * fold.gap, fold.midTop(sideLine = true), 0.01f)
        assertEquals(14f, phone.searchBottom(tableOn = true), 0.01f)
        assertEquals(28f, phone.searchBottom(tableOn = false), 0.01f)
    }

    @Test
    fun forPathPaneKeepsWideFieldsWhenPaneNarrow() {
        // 태블릿 가로 화면 + 두 칸 왼쪽(~640 미만으로 좁아진 경우에도 항목 유지).
        val screen = PathSizing.of(1280f, 800f)
        assertTrue(screen.wide)
        assertTrue(screen.fieldsMaxH > 0f)
        val pane = PathSizing.of(500f, 800f) // Phone 대역, wide false(항목은 짧게)
        assertFalse(pane.wide)
        assertTrue(pane.fieldsMaxH > 0f && pane.fieldsMaxH <= 112f)
        val merged = screen.forPathPane(pane)
        assertTrue(merged.wide)
        assertEquals(screen.fieldsMaxH, merged.fieldsMaxH)
        assertEquals(pane.radius, merged.radius, 0.01f) // 궤도는 칸 폭
        assertEquals(screen.chromePad, merged.chromePad, 0.01f)
    }

    @Test
    fun shortOmniHiddenPolicy() {
        val s = PathSizing.of(360f, 400f)
        // short 진입 → 숨김
        assertEquals(true, s.omniHiddenForShortChange(wasShort = false, nowShort = true, tableOrTimeline = false))
        // short 유지 → 그대로
        assertEquals(null, s.omniHiddenForShortChange(wasShort = true, nowShort = true, tableOrTimeline = false))
        // short 해제·궤도 → 다시 열기
        assertEquals(false, s.omniHiddenForShortChange(wasShort = true, nowShort = false, tableOrTimeline = false))
        // short 해제·표 → 표가 숨긴 상태 유지
        assertEquals(null, s.omniHiddenForShortChange(wasShort = true, nowShort = false, tableOrTimeline = true))
        // short 아닌 채로 유지
        assertEquals(null, s.omniHiddenForShortChange(wasShort = false, nowShort = false, tableOrTimeline = false))
    }

    @Test
    fun dotWindowShowsAtMostLineDots() {
        val phone = PathSizing.of(400f, 800f) // 7
        assertEquals(0 until 5, phone.dotWindow(5, 2))
        // 12개, 지금이 맨 끝: 최근 7개.
        assertEquals(5 until 12, phone.dotWindow(12, 11))
        // 지금이 앞쪽이면 지금이 들어가게(가운데쯤).
        assertEquals(0 until 7, phone.dotWindow(12, 1))
        assertEquals(1 until 8, phone.dotWindow(12, 4))
        // 넘긴 자리부터(지금이 빠져도 됨), 범위 밖은 끝으로.
        assertEquals(0 until 7, phone.dotWindow(12, 11, start = 0))
        assertEquals(5 until 12, phone.dotWindow(12, 0, start = 99))
    }

    @Test
    fun dotRowFixedLengthDividesDots() {
        // 줄 길이 고정(폭 − 양 끝 28), 점만 나눔. 밀기·최대 간격 없음.
        val phone = PathSizing.of(360f, 760f)
        val w = 344f
        val usable = w - 2 * PathSizing.DOT_INSET // 288
        val three = phone.dotRow(3, w)
        assertEquals(usable / 2, three.gap, 0.01f)
        assertEquals(usable, three.length, 0.01f)
        assertEquals(PathSizing.DOT_INSET, three.start, 0.01f)
        assertEquals(false, three.scrolls)
        val two = phone.dotRow(2, w)
        assertEquals(usable, two.gap, 0.01f)
        assertEquals(usable, two.length, 0.01f)
        val many = phone.dotRow(9, w)
        assertEquals(usable / 8, many.gap, 0.01f)
        assertEquals(usable, many.length, 0.01f)
        assertEquals(w, many.content, 0.01f)
        assertEquals(false, many.scrolls)
        assertEquals(0f, phone.dotRow(1, w).length, 0.01f)
    }

    @Test
    fun orbitFloorGap_searchOrHandle() {
        val tab = PathSizing.of(1280f, 664f)
        org.junit.Assert.assertEquals(112f + PathSizing.Vert.ORBIT_SLOT_BELOW, tab.orbitFloorGap(omniHidden = false), 0.01f)
        org.junit.Assert.assertEquals(36f + PathSizing.Vert.ORBIT_SLOT_BELOW, tab.orbitFloorGap(omniHidden = true), 0.01f)
    }
}
