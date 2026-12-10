package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphLayout
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.RecordPath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 원자 길 찾기·전체 지도 동작. [GraphViewModel]이 상태·repo를 넘긴다. */
internal class GraphPathSession(
    private val repo: GraphRepository,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<GraphUiState>,
) {
    /** 스택이 너무 길어지지 않게(2026-11-19). */
    private val navMax = 40

    private fun GraphUiState.pushNav(): GraphUiState {
        val frame = toNavFrame()
        val top = navStack.lastOrNull()
        if (top != null && sameNavAs(top)) return this
        return copy(navStack = (navStack + frame).takeLast(navMax))
    }

    /** [frame] 자리로. 스택·앞으로 스택은 건드리지 않는다. */
    private fun GraphUiState.applyFrame(frame: PathNavFrame): GraphUiState {
        val list = frame.tab?.let { tabBlocks(graph, it) }
        val tabLayout = if (frame.tab != null && !list.isNullOrEmpty()) GraphLayout(ConnectionGraph(list)) else null
        return copy(
            pathCur = frame.pathCur,
            pathInst = frame.pathInst,
            pathQuery = frame.pathQuery,
            pathSearchEverywhere = frame.pathSearchEverywhere,
            mapOpen = frame.mapOpen,
            pathTable = frame.pathTable,
            pathTimeline = frame.pathTimeline,
            pathCalendar = frame.pathCalendar,
            pathMap = frame.pathMap,
            pathStats = frame.pathStats,
            pathTableFull = frame.pathTableFull,
            pathTableAll = frame.pathTableAll,
            omniHidden = frame.omniHidden,
            tab = frame.tab.takeIf { tabLayout != null },
            tabLayout = tabLayout,
            // 지도로 되돌리면 보던 점을 다시 밝힘.
            locate = if (frame.mapOpen) frame.pathInst ?: frame.pathCur else null,
            focus = null,
            history = emptyList(),
            // 링크 이동으로 쌓인 상세도 되돌림(2026-11-20).
            sheet = frame.sheet,
            sheetPage = frame.sheetPage,
            sheetFromPeek = frame.sheetFromPeek,
        )
    }

    private fun GraphUiState.restore(frame: PathNavFrame): GraphUiState =
        applyFrame(frame).copy(navStack = navStack.dropLast(1))

    fun go(id: String) = state.update { s ->
        val b = s.graph.byId[id] ?: return@update s
        val rep = s.graph.repOf(b.id)
        val next = s.copy(
            pathCur = rep,
            pathInst = b.id.takeIf { it != rep },
            pathQuery = null,
            pathSearchEverywhere = false,
            mapOpen = false,
            focus = null,
            history = emptyList(),
            sheet = null,
            tab = null,
            tabLayout = null,
        )
        // 같은 자리면 스택만 건드리지 않음(회차만 바뀌는 경우 등).
        if (s.sameNavAs(next.toNavFrame())) next.copy(navStack = s.navStack)
        else next.copy(navStack = s.pushNav().navStack, navForward = emptyList())
    }

    fun pathHome() = jump(null)

    /**
     * 트리 점프(crumbs·집·상위)(2026-11-19).
     * 지금 자리를 스택에 쌓지 않고, 목적지에 맞게 스택을 잘라 **뒤로가기가 다시 하위로 내려가지 않게** 한다.
     * [id] null이면 처음 화면.
     */
    fun jump(id: String?) = state.update { s ->
        if (id == null) {
            if (s.pathCur == null && s.pathInst == null && s.pathQuery == null && !s.mapOpen && !s.pathTableFull && !s.pathTableAll) return@update s
            return@update s.copy(
                pathCur = null,
                pathInst = null,
                pathQuery = null,
                pathSearchEverywhere = false,
                mapOpen = false,
                pathTableFull = false,
                pathTableAll = false,
                tab = null,
                tabLayout = null,
                locate = null,
                focus = null,
                history = emptyList(),
                sheet = null,
                sheetPage = false,
                sheetFromPeek = false,
                navStack = emptyList(),
                navForward = emptyList(),
            )
        }
        val b = s.graph.byId[id] ?: return@update s
        val rep = s.graph.repOf(b.id)
        val already = s.pathCur == rep && s.pathInst == b.id.takeIf { it != rep } && !s.mapOpen && s.pathQuery == null && !s.pathTableFull && !s.pathTableAll
        if (already) return@update s
        // 목적지가 스택에 있으면 그 이전만 남김(그 프레임=목적지에 들어가기 전). 없으면 비움.
        val idx = s.navStack.indexOfLast { it.pathCur == rep && !it.mapOpen }
        val stack = if (idx >= 0) s.navStack.take(idx) else emptyList()
        s.copy(
            pathCur = rep,
            pathInst = b.id.takeIf { it != rep },
            pathQuery = null,
            pathSearchEverywhere = false,
            mapOpen = false,
            // 표 전체보기는 자리를 옮기면 끔(스택만 자르면 full이 남아 뒤로가기가 막힘, 2026-11-19).
            pathTableFull = false,
            pathTableAll = false,
            tab = null,
            tabLayout = null,
            locate = null,
            focus = null,
            history = emptyList(),
            sheet = null,
            sheetPage = false,
            sheetFromPeek = false,
            navStack = stack,
            navForward = emptyList(),
        )
    }

    fun pathUp() {
        val s = state.value
        val inst = s.pathInstBlock ?: return pathHome()
        val parent = s.graph.parentOf(inst)
        if (parent != null) jump(parent.id) else pathHome()
    }

    fun moveChild(parentKey: String, list: List<RecordPath.Group>, from: Int, to: Int) {
        if (from == to) return
        val keys = RecordPath.moved(list, from, to)
        state.update { it.copy(childOrders = it.childOrders + (parentKey to keys)) }
        scope.launch { repo.setChildOrder(parentKey, keys) }
    }

    fun pickInstance(id: String) = state.update { s ->
        s.copy(pathInst = id.takeIf { it != s.pathCur }, pathTableAll = false)
    }

    /** 표 회차 「전체」(2026-11-20): 모든 회차 직속 하위를 한 표에. */
    fun pickTableAll() = state.update { s ->
        if (!s.pathTable || s.pathTableAll) s else s.copy(pathTableAll = true)
    }

    fun pathSearch(text: String) = state.update {
        it.copy(
            pathQuery = text.takeIf { t -> t.isNotBlank() },
            // 말을 바꾸면 다시 지금 기록 아래부터(2026-11-16).
            pathSearchEverywhere = false,
        )
    }

    /** 찾기 범위를 전체로(가운데 기록이 있을 때만). */
    fun pathSearchEverywhere() = state.update { it.copy(pathSearchEverywhere = true) }

    /**
     * 뒤로 가기(2026-11-19): **직전 상태**로. 빠져나온 자리는 [navForward]에 쌓는다(2026-11-20).
     * 1) 찾기 말처럼 스택에 안 쌓인 겹침을 먼저 닫고
     * 2) 스택이 있으면 팝
     * 3) 없을 때만 예전 규칙(지도·표전체·상위).
     */
    fun pathBack(): Boolean {
        val s = state.value
        val cur = s.toNavFrame()
        fun done(next: GraphUiState): Boolean {
            state.update { next.copy(navForward = (listOf(cur) + it.navForward).take(navMax)) }
            return true
        }
        // 시네마·찾기는 스택에 안 넣으므로 먼저 닫아 “한 단계”로(2026-11-23).
        if (s.pathTournament) {
            closeTournament()
            return true
        }
        if (s.pathCinema) {
            state.update { it.copy(pathCinema = false) }
            return true
        }
        if (s.pathQuery != null) {
            return done(s.copy(pathQuery = null, pathSearchEverywhere = false))
        }
        // 표 전체보기는 뒤로 한 번에 끔. 스택에 들어가기 전 프레임이 있으면 같이 팝(2026-11-19).
        if (s.pathTableFull) {
            val top = s.navStack.lastOrNull()
            return if (top != null && !top.pathTableFull) done(s.restore(top))
            else done(s.copy(pathTableFull = false))
        }
        val top = s.navStack.lastOrNull()
        if (top != null) return done(s.restore(top))
        when {
            s.mapOpen -> return done(s.copy(mapOpen = false, focus = null, history = emptyList()))
            s.pathCur != null -> {
                // 스택이 비었을 때 상위·처음(점프와 같되 앞으로 가기는 남김).
                val inst = s.pathInstBlock
                val parent = inst?.let { s.graph.parentOf(it) }
                return if (parent != null) {
                    val rep = s.graph.repOf(parent.id)
                    done(
                        s.copy(
                            pathCur = rep,
                            pathInst = parent.id.takeIf { it != rep },
                            pathQuery = null,
                            pathSearchEverywhere = false,
                            mapOpen = false,
                            pathTableFull = false,
                            pathTableAll = false,
                            tab = null,
                            tabLayout = null,
                            locate = null,
                            focus = null,
                            history = emptyList(),
                            sheet = null,
                            sheetPage = false,
                            sheetFromPeek = false,
                            navStack = emptyList(),
                        ),
                    )
                } else {
                    done(
                        s.copy(
                            pathCur = null,
                            pathInst = null,
                            pathQuery = null,
                            pathSearchEverywhere = false,
                            mapOpen = false,
                            pathTableFull = false,
                            pathTableAll = false,
                            tab = null,
                            tabLayout = null,
                            locate = null,
                            focus = null,
                            history = emptyList(),
                            sheet = null,
                            sheetPage = false,
                            sheetFromPeek = false,
                            navStack = emptyList(),
                        ),
                    )
                }
            }
            else -> return false
        }
    }

    /** 앞으로 가기(2026-11-20): [navForward] 맨 앞 자리로. 지금 자리는 뒤로 스택에. */
    fun pathForward(): Boolean {
        val s = state.value
        val frame = s.navForward.firstOrNull() ?: return false
        state.update { cur ->
            cur.pushNav().applyFrame(frame).copy(navForward = cur.navForward.drop(1))
        }
        return true
    }

    fun openMap() = state.update { s ->
        // 보던 기록이 든 묶음 탭을 연다(2026-11-16). 없으면 전체.
        val id = s.pathInstBlock?.id
        val key = id?.let { bid ->
            s.tabs.firstOrNull { t -> t.key != FIELD_TAB && tabBlocks(s.graph, t.key)?.any { it.id == bid } == true }?.key
        }
        val list = key?.let { tabBlocks(s.graph, it) }
        s.pushNav().copy(
            mapOpen = true,
            tab = key?.takeIf { !list.isNullOrEmpty() },
            tabLayout = if (key != null && !list.isNullOrEmpty()) GraphLayout(ConnectionGraph(list)) else null,
            locate = id,
            focus = null,
            history = emptyList(),
            navForward = emptyList(),
        )
    }

    fun focusToPath() {
        val s = state.value
        val f = s.focus ?: return
        if (s.edit != null || s.mapOpen) return
        go(f)
    }

    /**
     * 기록 상세(2026-11-18).
     * [page] true=전체(가운데 원자), false=절반 엿보기(타임라인·장소).
     * null=이미 열려 있으면 높이 유지(아카이브 넘기기), 없으면 전체.
     */
    fun openSheet(id: String, page: Boolean? = null) = state.update {
        if (it.edit != null) it
        else {
            val full = page ?: if (it.sheet != null) it.sheetPage else true
            // page=false로 연 엿보기만 sheetFromPeek. 아카이브 넘기기(page=null)는 유지.
            val fromPeek = when (page) {
                false -> true
                true -> false
                null -> if (it.sheet != null) it.sheetFromPeek else false
            }
            it.copy(sheet = id, sheetPage = full, sheetFromPeek = fromPeek)
        }
    }
    fun closeSheet() = state.update { it.copy(sheet = null, sheetPage = false, sheetFromPeek = false) }
    fun setSheetPage(full: Boolean) = state.update { it.copy(sheetPage = full) }

    fun locate(id: String) = state.update { s ->
        val key = s.tabs.firstOrNull { t -> tabBlocks(s.graph, t.key)?.any { it.id == id } == true }?.key
        val list = key?.let { tabBlocks(s.graph, it) }
        val inTab = when {
            key == null || list.isNullOrEmpty() -> s
            s.tab == key && s.tabLayout != null -> s
            else -> s.copy(tab = key, tabLayout = GraphLayout(ConnectionGraph(list)))
        }
        inTab.copy(locate = id, focus = null, history = emptyList(), sheet = null, hideOthers = false)
    }

    fun located() = state.update { it.copy(locate = null) }

    /**
     * 보기 전환(2026-11-19·24).
     * [PathMode.Atlas]면 전체 지도. 그 밖이면 지도를 닫고 길 찾기 보기로.
     * [record] false면 스택에 안 쌓음(장소·표가 없어 궤도로 강제 전환할 때).
     */
    fun setView(mode: PathMode, record: Boolean = true) {
        if (mode == PathMode.Atlas) {
            if (!state.value.mapOpen) openMap()
            return
        }
        state.update { s ->
            // 지도에서 다른 보기로: 들어가기 전 자리로 되돌린 뒤 고른 보기를 덮어씀.
            val base = if (s.mapOpen) {
                val top = s.navStack.lastOrNull()
                if (top != null && !top.mapOpen) s.restore(top)
                else s.copy(mapOpen = false, locate = null, tab = null, tabLayout = null, focus = null, history = emptyList())
            } else s
            val next = base.copy(
                mapOpen = false,
                pathTable = mode == PathMode.Table,
                pathTimeline = mode == PathMode.Timeline,
                pathCalendar = mode == PathMode.Calendar,
                pathMap = mode == PathMode.Map,
                pathStats = mode == PathMode.Stats,
                omniHidden = mode != PathMode.Orbit,
                pathTableFull = if (mode == PathMode.Table) base.pathTableFull else false,
                pathTableAll = if (mode == PathMode.Table) base.pathTableAll else false,
                timelineFocusDay = null,
            )
            when {
                base.sameNavAs(next.toNavFrame()) -> next.copy(navStack = base.navStack)
                !record -> next.copy(navStack = base.navStack)
                else -> next.copy(navStack = base.pushNav().navStack, navForward = emptyList())
            }
        }
    }

    fun setTableFull(on: Boolean) = state.update { s ->
        if (!s.pathTable || s.pathTableFull == on) s
        else s.pushNav().copy(pathTableFull = on, navForward = emptyList())
    }

    /** 타임라인 최근순 ↔ 오래된순(2026-11-23). 스택에 안 쌓음. */
    fun setTimelineNewestFirst(on: Boolean) = state.update { s ->
        if (s.pathTimelineNewestFirst == on) s else s.copy(pathTimelineNewestFirst = on)
    }

    /**
     * 달력에서 날을 두 번 눌러 타임라인으로(2026-11-23).
     * [epochDay]로 스크롤한 뒤 [clearTimelineFocus]로 비운다.
     */
    fun openTimelineAt(epochDay: Long) = state.update { s ->
        val next = s.copy(
            pathTable = false,
            pathTimeline = true,
            pathCalendar = false,
            pathMap = false,
            pathStats = false,
            omniHidden = true,
            pathTableFull = false,
            pathTableAll = false,
            timelineFocusDay = epochDay,
            // 달력에서 넘어오면 시간순(오래된 것부터, 12-10). 그날이 위에서부터 그 순서대로 이어 보이게.
            pathTimelineNewestFirst = false,
        )
        when {
            s.sameNavAs(next.toNavFrame()) -> next.copy(navStack = s.navStack)
            else -> next.copy(navStack = s.pushNav().navStack, navForward = emptyList())
        }
    }

    fun clearTimelineFocus() = state.update { it.copy(timelineFocusDay = null) }

    /** 시네마 열기/닫기(2026-11-23). 스택에 안 쌓음. */
    fun openCinema() = state.update { it.copy(pathCinema = true) }
    fun closeCinema() = state.update { it.copy(pathCinema = false) }

    /** 토너먼트 열기/닫기(2026-12-04). 스택에 안 쌓음. 카드는 열 때 한 번에 넣는다. */
    fun openTournament(cards: List<com.arch.sns.core.domain.graph.RecordTournament.Card>) =
        state.update { it.copy(pathTournament = true, tournamentCards = cards) }

    fun closeTournament() = state.update { it.copy(pathTournament = false, tournamentCards = emptyList()) }
}
