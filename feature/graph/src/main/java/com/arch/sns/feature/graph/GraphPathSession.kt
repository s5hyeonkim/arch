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

    private fun GraphUiState.restore(frame: PathNavFrame): GraphUiState {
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
            pathMap = frame.pathMap,
            pathTableFull = frame.pathTableFull,
            omniHidden = frame.omniHidden,
            tab = frame.tab.takeIf { tabLayout != null },
            tabLayout = tabLayout,
            // 지도로 되돌리면 보던 점을 다시 밝힘.
            locate = if (frame.mapOpen) frame.pathInst ?: frame.pathCur else null,
            focus = null,
            history = emptyList(),
            sheet = null,
            sheetPage = false,
            navStack = navStack.dropLast(1),
        )
    }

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
        else next.copy(navStack = s.pushNav().navStack)
    }

    fun pathHome() = jump(null)

    /**
     * 트리 점프(crumbs·집·상위)(2026-11-19).
     * 지금 자리를 스택에 쌓지 않고, 목적지에 맞게 스택을 잘라 **뒤로가기가 다시 하위로 내려가지 않게** 한다.
     * [id] null이면 처음 화면.
     */
    fun jump(id: String?) = state.update { s ->
        if (id == null) {
            if (s.pathCur == null && s.pathInst == null && s.pathQuery == null && !s.mapOpen && !s.pathTableFull) return@update s
            return@update s.copy(
                pathCur = null,
                pathInst = null,
                pathQuery = null,
                pathSearchEverywhere = false,
                mapOpen = false,
                pathTableFull = false,
                tab = null,
                tabLayout = null,
                locate = null,
                focus = null,
                history = emptyList(),
                sheet = null,
                sheetPage = false,
                sheetFromPeek = false,
                navStack = emptyList(),
            )
        }
        val b = s.graph.byId[id] ?: return@update s
        val rep = s.graph.repOf(b.id)
        val already = s.pathCur == rep && s.pathInst == b.id.takeIf { it != rep } && !s.mapOpen && s.pathQuery == null && !s.pathTableFull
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
            tab = null,
            tabLayout = null,
            locate = null,
            focus = null,
            history = emptyList(),
            sheet = null,
            sheetPage = false,
            sheetFromPeek = false,
            navStack = stack,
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

    fun pickInstance(id: String) = state.update { s -> s.copy(pathInst = id.takeIf { it != s.pathCur }) }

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
     * 뒤로 가기(2026-11-19): **직전 상태**로.
     * 1) 찾기 말처럼 스택에 안 쌓인 겹침을 먼저 닫고
     * 2) 스택이 있으면 팝
     * 3) 없을 때만 예전 규칙(지도·표전체·상위).
     */
    fun pathBack(): Boolean {
        val s = state.value
        // 찾기는 스택에 안 넣으므로, 팝하기 전에 먼저 닫아 “한 단계”로 느끼게 한다.
        if (s.pathQuery != null) {
            state.update { it.copy(pathQuery = null, pathSearchEverywhere = false) }
            return true
        }
        // 표 전체보기는 뒤로 한 번에 끔. 스택에 들어가기 전 프레임이 있으면 같이 팝(2026-11-19).
        if (s.pathTableFull) {
            val top = s.navStack.lastOrNull()
            if (top != null && !top.pathTableFull) state.update { it.restore(top) }
            else state.update { it.copy(pathTableFull = false) }
            return true
        }
        val top = s.navStack.lastOrNull()
        if (top != null) {
            state.update { it.restore(top) }
            return true
        }
        when {
            s.mapOpen -> state.update { it.copy(mapOpen = false, focus = null, history = emptyList()) }
            s.pathCur != null -> pathUp()
            else -> return false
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
     * 보기 전환(2026-11-19).
     * [record] false면 스택에 안 쌓음(장소·표가 없어 궤도로 강제 전환할 때).
     */
    fun setView(mode: PathMode, record: Boolean = true) = state.update { s ->
        val next = s.copy(
            pathTable = mode == PathMode.Table,
            pathTimeline = mode == PathMode.Timeline,
            pathMap = mode == PathMode.Map,
            omniHidden = mode != PathMode.Orbit,
            pathTableFull = if (mode == PathMode.Table) s.pathTableFull else false,
        )
        when {
            s.sameNavAs(next.toNavFrame()) -> next.copy(navStack = s.navStack)
            !record -> next.copy(navStack = s.navStack)
            else -> next.copy(navStack = s.pushNav().navStack)
        }
    }

    fun setTableFull(on: Boolean) = state.update { s ->
        if (!s.pathTable || s.pathTableFull == on) s
        else s.pushNav().copy(pathTableFull = on)
    }
}
