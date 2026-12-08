package com.arch.sns.feature.graph

/**
 * 길 찾기 뒤로 가기용 한 장(2026-11-19).
 * 트리 상위가 아니라 **직전 화면 상태**를 되돌린다(보기·지도·찾기·경로·상세).
 */
data class PathNavFrame(
    val pathCur: String? = null,
    val pathInst: String? = null,
    val pathQuery: String? = null,
    val pathSearchEverywhere: Boolean = false,
    val mapOpen: Boolean = false,
    val pathTable: Boolean = false,
    val pathTimeline: Boolean = false,
    val pathCalendar: Boolean = false,
    val pathMap: Boolean = false,
    val pathStats: Boolean = false,
    val pathTableFull: Boolean = false,
    val pathTableAll: Boolean = false,
    val omniHidden: Boolean = false,
    val tab: String? = null,
    /** 상세 시트(2026-11-20): 링크 이동 뒤 뒤로/앞으로에 상세도 되돌린다. */
    val sheet: String? = null,
    val sheetPage: Boolean = false,
    val sheetFromPeek: Boolean = false,
)

fun GraphUiState.toNavFrame() = PathNavFrame(
    pathCur = pathCur,
    pathInst = pathInst,
    pathQuery = pathQuery,
    pathSearchEverywhere = pathSearchEverywhere,
    mapOpen = mapOpen,
    pathTable = pathTable,
    pathTimeline = pathTimeline,
    pathCalendar = pathCalendar,
    pathMap = pathMap,
    pathStats = pathStats,
    pathTableFull = pathTableFull,
    pathTableAll = pathTableAll,
    omniHidden = omniHidden,
    tab = tab,
    sheet = sheet,
    sheetPage = sheetPage,
    sheetFromPeek = sheetFromPeek,
)

fun GraphUiState.sameNavAs(f: PathNavFrame): Boolean =
    pathCur == f.pathCur &&
        pathInst == f.pathInst &&
        pathQuery == f.pathQuery &&
        pathSearchEverywhere == f.pathSearchEverywhere &&
        mapOpen == f.mapOpen &&
        pathTable == f.pathTable &&
        pathTimeline == f.pathTimeline &&
        pathCalendar == f.pathCalendar &&
        pathMap == f.pathMap &&
        pathStats == f.pathStats &&
        pathTableFull == f.pathTableFull &&
        pathTableAll == f.pathTableAll &&
        omniHidden == f.omniHidden &&
        tab == f.tab &&
        sheet == f.sheet &&
        sheetPage == f.sheetPage &&
        sheetFromPeek == f.sheetFromPeek
