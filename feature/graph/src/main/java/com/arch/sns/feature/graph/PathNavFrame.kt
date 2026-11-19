package com.arch.sns.feature.graph

/**
 * 길 찾기 뒤로 가기용 한 장(2026-11-19).
 * 트리 상위가 아니라 **직전 화면 상태**를 되돌린다(보기·지도·찾기·경로).
 */
data class PathNavFrame(
    val pathCur: String? = null,
    val pathInst: String? = null,
    val pathQuery: String? = null,
    val pathSearchEverywhere: Boolean = false,
    val mapOpen: Boolean = false,
    val pathTable: Boolean = false,
    val pathTimeline: Boolean = false,
    val pathMap: Boolean = false,
    val pathTableFull: Boolean = false,
    val omniHidden: Boolean = false,
    val tab: String? = null,
)

fun GraphUiState.toNavFrame() = PathNavFrame(
    pathCur = pathCur,
    pathInst = pathInst,
    pathQuery = pathQuery,
    pathSearchEverywhere = pathSearchEverywhere,
    mapOpen = mapOpen,
    pathTable = pathTable,
    pathTimeline = pathTimeline,
    pathMap = pathMap,
    pathTableFull = pathTableFull,
    omniHidden = omniHidden,
    tab = tab,
)

fun GraphUiState.sameNavAs(f: PathNavFrame): Boolean =
    pathCur == f.pathCur &&
        pathInst == f.pathInst &&
        pathQuery == f.pathQuery &&
        pathSearchEverywhere == f.pathSearchEverywhere &&
        mapOpen == f.mapOpen &&
        pathTable == f.pathTable &&
        pathTimeline == f.pathTimeline &&
        pathMap == f.pathMap &&
        pathTableFull == f.pathTableFull &&
        omniHidden == f.omniHidden &&
        tab == f.tab
