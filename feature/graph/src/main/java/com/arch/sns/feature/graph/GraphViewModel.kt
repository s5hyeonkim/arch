package com.arch.sns.feature.graph

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphLayout
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.GraphWriteResult
import com.arch.sns.core.domain.graph.message
import com.arch.sns.core.domain.graph.ShareInfo
import com.arch.sns.core.domain.graph.ShareInvite
import com.arch.sns.core.domain.graph.SharePerson
import com.arch.sns.core.domain.graph.ShareRules
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 찾기(보기 전용): 단어 → @키워드 묶음 → #키 묶음 → 블록들. */
data class SearchState(val query: String = "", val keyword: String? = null, val place: String? = null)

/** 편집 칸 한 줄. kind는 서버 자료형 이름(text, items, number, percent, url, block, parent, 그 밖은 읽기만). */
data class EditRow(
    val key: String,
    val kind: String,
    val text: String = "",
    val targets: List<String> = emptyList(),
    /** 고치지 못하는 자료형이면 원래 칸(그대로 돌려보낸다). */
    val original: Map<String, Any?>? = null,
    /** 통화 칸의 통화 코드(2026-11-10). */
    val code: String = "KRW",
    /** 점수 칸의 만점. */
    val max: Int = 5,
    /** 테이블 칸의 크기와 키-값 쌍. */
    val rows: Int = 2,
    val cols: Int = 4,
    val pairs: List<Pair<String, String>> = emptyList(),
    /** 장소 칸에서 고른 장소(name, kakaoId, address, area, x, y, category). 이름만 적었으면 null. */
    val place: Map<String, Any?>? = null,
    /** 흐린 예시 글자(2026-11-15, 같은 기록 추가에서 지난 값). 숫자 칸을 비워 두면 이 값으로 저장한다. */
    val hint: String = "",
) {
    val isLink: Boolean get() = kind == "block" || kind == "parent"
    val editable: Boolean get() = isLink || kind == "money" || isExtraKind(kind) || kind in GraphWire.editableKinds
}

/**
 * 기록 사진 한 칸(2026-11-10). [local]은 고른 사진(미리보기), [path]는 올린 Storage 경로.
 * 올리는 중이면 path가 없고, 실패하면 [failed].
 */
data class PhotoSlot(val id: String, val local: String? = null, val path: String? = null, val failed: Boolean = false) {
    val uploading: Boolean get() = path == null && !failed
    /** 화면에 그릴 것: 고른 사진이 있으면 그것, 없으면 작은 사진. */
    val preview: String? get() = local ?: path?.let { com.arch.sns.core.domain.graph.GraphWire.thumbOf(it) }
}

data class EditDraft(
    val blockId: String,
    val isNew: Boolean,
    val keyword: String,
    val title: String,
    val rows: List<EditRow>,
    val active: Int? = null,
    /** 초점이 있는 칸 부분: 키(PART_KEY) 또는 값(PART_VALUE). 키·값 후보를 띄운다(2026-11-10). */
    val part: String? = null,
    val error: String? = null,
    val errorKey: String? = null,
    val saving: Boolean = false,
    val confirmDiscard: Boolean = false,
    val full: Boolean = false,
    /** 처음 모습(고쳤는지 보려고). */
    val initial: Pair<String, List<EditRow>>? = null,
    /** 기록 사진(3장까지, 첫 장이 대표, 2026-11-10). */
    val photos: List<PhotoSlot> = emptyList(),
    /** 종류·타이틀이나 상위를 바꿨고 같은 기록이 더 있으면 그 수(묻는 창, 2026-11-16 하나로 합침). */
    val sameAsk: Int? = null,
    /** 물음에 답한 것: true 다른 시간대의 같은 기록도 함께, false 이 기록만(같은 기록에서 빠진다). */
    val sameAll: Boolean? = null,
    /** 편집을 열 때의 사진 경로(바꿨을 때만 서버에 보낸다). */
    val initialPhotos: List<String> = emptyList(),
    /** 기록 편집에서 종류 색 줄을 펼쳤는가(2026-11-10). */
    val colorOpen: Boolean = false,
) {
    val dirty: Boolean get() = initial == null || initial.first != title || initial.second != rows || photoPaths != initialPhotos
    val photoPaths: List<String> get() = photos.mapNotNull { it.path }

    /** 저장을 막는 사진 문제(올리는 중, 실패). 없으면 null. */
    fun photoProblem(): String? = when {
        photos.any { it.uploading } -> "사진을 올리는 중이에요. 잠시 뒤 다시 눌러 주세요"
        photos.any { it.failed } -> "올리지 못한 사진이 있어요. 빼고 다시 저장해 주세요"
        else -> null
    }
}

/** 사진 칸 오류 자리(errorKey). */
internal const val PHOTOS_SLOT = "^photos"

/** 장소 자리(2026-11-11): 상위 아래 따로 한 줄. 장소 자료형, 키 이름 "장소". */
internal const val PLACE_KEY = "장소"
internal val EditRow.isPlaceSlot: Boolean get() = kind == "place" && key.trim() == PLACE_KEY
internal fun placeSlot() = EditRow(PLACE_KEY, "place")
/** 비워 둔 장소 자리(저장할 때 뺀다). */
internal val EditRow.isEmptyPlaceSlot: Boolean get() = isPlaceSlot && text.isBlank() && place == null

/** 장소 자리를 늘 하나 둔다(상위 바로 뒤). */
internal fun withPlaceSlot(rows: List<EditRow>): List<EditRow> {
    if (rows.any { it.isPlaceSlot }) return rows
    val at = rows.indexOfLast { it.kind == "parent" } + 1
    return rows.take(at) + placeSlot() + rows.drop(at)
}

/**
 * 장소를 고르면 항목의 "이름"과 "주소"를 채운다(2026-11-11). 같은 키 항목이 있으면 값만 바꾸고(텍스트로),
 * 없으면 빈 항목 줄을 먼저 쓰고, 그것도 없으면 새 줄을 더한다.
 */
internal fun fillFromPlace(rows: List<EditRow>, i: Int, slot: EditRow): List<EditRow> {
    var out = rows.mapIndexed { j, r -> if (j == i) slot else r }
    val p = slot.place ?: return out
    fun upsert(key: String, value: String) {
        if (value.isBlank()) return
        val k = out.indexOfFirst { it.key.trim() == key && !it.isLink && !it.isPlaceSlot }
        out = when {
            k >= 0 -> out.mapIndexed { j, r -> if (j == k) r.copy(kind = "text", text = value, original = null) else r }
            else -> {
                val blank = out.indexOfFirst { it.kind == "text" && it.key.isBlank() && it.text.isBlank() }
                if (blank >= 0) out.mapIndexed { j, r -> if (j == blank) r.copy(key = key, text = value) else r } else out + EditRow(key, "text", text = value)
            }
        }
    }
    upsert("이름", (p["name"] as? String).orEmpty())
    upsert("주소", (p["address"] as? String).orEmpty())
    return out
}

/**
 * 연결 화면 탭 하나(2026-11-11): 묶음(은하) 하나 또는 따로 떨어진 기록들. [key]는 묶음 핵(최상위 부모) 기록 id, 따로는 [FIELD_TAB].
 * 이름은 정한 이름([custom]) 또는 핵의 타이틀([auto]). 자동 이름끼리 겹치면 "타이틀 · 분류".
 */
data class GraphTab(
    val key: String,
    val name: String,
    val keyword: String?,
    val count: Int,
    val auto: String = name,
    val custom: Boolean = false,
    /** 공유 묶음(2026-11-13): 함께하는 사람 수(주인 포함). 공유가 아니면 0. */
    val sharedWith: Int = 0,
    /** 남의 묶음이면 주인 아이디(내가 멤버). 내 묶음이면 null. */
    val owner: String? = null,
)

internal const val FIELD_TAB = "^field"

/** 상위도 하위도 없는 기록들(들판)의 화면 이름(2026-11-12, 예전 "따로"). */
internal const val HOLO = "홀로"

/** 묶음별 탭(큰 묶음부터, 따로는 맨 뒤). [names]는 정한 묶음 이름(핵 id → 이름). */
fun tabsOf(
    graph: ConnectionGraph,
    names: Map<String, String> = emptyMap(),
    shares: Map<String, ShareInfo> = emptyMap(),
    people: Map<String, SharePerson> = emptyMap(),
): List<GraphTab> {
    val raw = graph.galaxies.map { g ->
        if (g.isField) GraphTab(FIELD_TAB, HOLO, null, graph.records(g).size)
        else {
            // 기본 이름은 최상위 부모(핵)의 타이틀(2026-11-11). 남의 공유 묶음은 주인이 정한 이름(2026-11-13).
            val head = g.core ?: g.blocks.first()
            val share = shares[head.shareId ?: head.id]?.takeIf { !it.ended }
            val auto = if (!head.mine) share?.name?.takeIf { it.isNotBlank() } ?: head.title else head.title
            val custom = names[head.id]?.trim()?.takeIf { it.isNotEmpty() }
            GraphTab(
                head.id, custom ?: auto, head.keyword, graph.records(g).size, auto = auto, custom = custom != null,
                sharedWith = share?.memberCount?.takeIf { it > 1 } ?: 0,
                owner = if (head.mine) null else people[head.ownerId]?.handle ?: "",
            )
        }
    }
    val dup = raw.filter { !it.custom && it.key != FIELD_TAB }.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
    return raw.map { t -> if (!t.custom && t.name in dup && t.keyword != null) t.copy(name = "${t.name} · ${t.keyword}", auto = "${t.auto} · ${t.keyword}") else t }
        .sortedWith(compareBy<GraphTab> { it.key == FIELD_TAB }.thenByDescending { it.count })
}

/** 탭의 기록들. 탭이 가리키던 기록이 사라졌으면 null. */
internal fun tabBlocks(graph: ConnectionGraph, key: String): List<GraphBlock>? =
    // 같은 기록으로 접힌 기록도 넣는다(2026-11-15). 탭 화면도 그 기록의 하위 선과 ×N을 그려야 해서.
    if (key == FIELD_TAB) graph.galaxies.firstOrNull { it.isField }?.let { graph.records(it) }
    else graph.galaxies.firstOrNull { g -> !g.isField && g.blocks.any { it.id == key } }?.let { graph.records(it) }

/** 초대 결과. [ok]면 [text]는 보낸 아이디, 아니면 못 보낸 이유. */
data class InviteNote(val ok: Boolean, val text: String)

data class GraphUiState(
    val loading: Boolean = true,
    val graph: ConnectionGraph = ConnectionGraph(emptyList()),
    val layout: GraphLayout = GraphLayout(ConnectionGraph(emptyList())),
    /** 통계 페이지(2026-11-11): 연 기록 id와 처음 범위. */
    val stats: Pair<String, com.arch.sns.core.domain.graph.StatsScope>? = null,
    /** 묶음 이름(2026-11-11): 핵 기록 id → 이름. */
    val groupNames: Map<String, String> = emptyMap(),
    /** 통계에서 고른 항목 역할·요약 방법(2026-11-14, 계정에 저장). */
    val statsPrefs: com.arch.sns.core.domain.graph.stats.StatsPrefs = com.arch.sns.core.domain.graph.stats.StatsPrefs(),
    /** 고른 탭(2026-11-11). null이면 전체. */
    val tab: String? = null,
    /** 고른 탭의 배치(그 묶음만). */
    val tabLayout: GraphLayout? = null,
    /** 원자 길 찾기(2026-11-16): 가운데 기록 묶음의 대표 id. null이면 처음 화면(내 기록). */
    val pathCur: String? = null,
    /** 가운데 묶음에서 고른 회차 id. null이면 가장 최근 회차. */
    val pathInst: String? = null,
    /** 길 찾기에서 찾는 말. null이면 찾지 않는 중. */
    val pathQuery: String? = null,
    /** 전체 지도(예전 우주 보기)를 열었나. 지도에서 점을 누르면 닫고 길 찾기의 그 기록으로. */
    val mapOpen: Boolean = false,
    /** 원자 보기의 핵 블록 id. 새 블록이면 [EditDraft.blockId]. 길 찾기에서는 편집할 때만 쓴다. */
    val focus: String? = null,
    val history: List<String> = emptyList(),
    val search: SearchState? = null,
    val edit: EditDraft? = null,
    val sheet: String? = null,
    val rotating: Boolean = true,
    val hideOthers: Boolean = false,
    /** 우주 보기의 전체 화면(상단 바까지 가림). */
    val universeImmersive: Boolean = false,
    /** 원자 보기의 전체 화면. 원자 보기는 처음부터 전체 화면이고(2026-11-15), 끄면 앱을 쓰는 동안 꺼진 채로. */
    val atomImmersive: Boolean = true,
    /** 위치 보기로 이 블록 가까이 확대해 달라는 요청(화면이 처리하고 지운다). */
    val locate: String? = null,
    val toast: String? = null,
    /** 지울지 묻는 블록 id(2026-11-10). */
    val confirmDelete: String? = null,
    /** 편집을 서버 문제로 저장하지 못했을 때 알림 창 글(2026-11-10). */
    val alert: String? = null,
    /** 기록 시간 바꾸기 창을 연 기록 id(시간 줄에서 꾹 눌러, 2026-11-11). */
    val editTime: String? = null,
    val error: String? = null,
    /** 방금 만든 블록(서버 목록에 들어오기 전까지 원자 보기에 쓴다). */
    val pending: GraphBlock? = null,
    /** 공유 묶음(2026-11-13): 내 uid, 내가 든 공유(rootId → 정보), 받은 초대, 사람들. */
    val myUid: String = "",
    val shares: Map<String, ShareInfo> = emptyMap(),
    val invites: List<ShareInvite> = emptyList(),
    val people: Map<String, SharePerson> = emptyMap(),
    /** 연 공유 시트(묶음 핵 id). */
    val shareSheet: String? = null,
    val shareBusy: Boolean = false,
    /** 관심사 예시를 넣는 중(2026-11-16). */
    val seeding: Boolean = false,
    /** 목록 보기(2026-11-16): 우주 그림 대신 최근 고친 순 목록. */
    val listView: Boolean = false,
    /** 아래 "기록하거나 찾기" 입력줄을 숨겼는가(2026-11-16). 오른쪽 위 돋보기 버튼으로 켜고 끈다. */
    val omniHidden: Boolean = false,
    /** 방금 넣은 예시의 맨 위 기록(처음 고른 관심사). 예시 안내의 "예시 보기"가 연다. */
    val sampleFirst: String? = null,
    /** 공유 시트 안의 초대 결과(2026-11-14): 보냈으면 초록 칸, 못 보냈으면 빨간 글씨. */
    val inviteNote: InviteNote? = null,
) {
    /** 길 찾기의 고른 회차(없으면 가장 최근). */
    val pathInstBlock: GraphBlock?
        get() = pathInst?.let { graph.byId[it] } ?: pathCur?.let { graph.byId[it] }

    /** 지금 화면이 전체 화면인가: 원자 보기면 [atomImmersive], 아니면 [universeImmersive]. */
    val immersive: Boolean get() = if (focus != null) atomImmersive else universeImmersive

    /** 지금 그리는 배치: 탭을 골랐으면 그 묶음만, 아니면 전체. */
    val shown: GraphLayout get() = tabLayout ?: layout
    val tabs: List<GraphTab> get() = tabsOf(graph, groupNames, shares, people)

    /** 이 기록을 고칠 수 있나(공유 묶음 권한, 2026-11-13). */
    fun canEdit(b: GraphBlock): Boolean = ShareRules.canEdit(b, myUid, shares)

    /** 이 기록 아래에 하위 기록을 더할 수 있나. */
    fun canAddUnder(b: GraphBlock): Boolean = ShareRules.canAddUnder(b, myUid, shares)

    /** 남이 쓴 기록이면 그 사람 아이디(원자 보기·시트의 "○○ 씀"). */
    fun writerOf(b: GraphBlock): String? = if (b.mine) null else people[b.ownerId]?.handle ?: ""

    /** 원자 보기의 핵: 저장된 블록, 방금 만든 블록, 또는 만드는 중인 새 블록. */
    val focusBlock: GraphBlock?
        get() {
            val id = focus ?: return null
            graph.byId[id]?.let { return it }
            pending?.takeIf { it.id == id }?.let { return it }
            val d = edit?.takeIf { it.blockId == id && it.isNew } ?: return null
            return GraphBlock(id = id, keyword = d.keyword, title = d.title)
        }
}

class GraphViewModel(private val repo: GraphRepository) : ViewModel() {
    private val _state = MutableStateFlow(GraphUiState())
    val state: StateFlow<GraphUiState> = _state.asStateFlow()

    init {
        // 종류 색(2026-11-10): 고른 색을 화면 전체 색표에 넣는다.
        viewModelScope.launch { repo.observeKeywordColors().catch { }.collect { GraphColors.assigned = it } }
        viewModelScope.launch { repo.observeGroupNames().catch { }.collect { names -> _state.update { it.copy(groupNames = names) } } }
        viewModelScope.launch { repo.observeStatsPrefs().catch { }.collect { p -> _state.update { it.copy(statsPrefs = p) } } }
        _state.update { it.copy(myUid = repo.myUid) }
        // 내 기록 + 공유 묶음의 남의 기록(2026-11-13). 공유가 늦게 와도 내 기록은 먼저 그린다.
        viewModelScope.launch {
            combine(repo.observeMine(), repo.observeShared().onStart { emit(emptyList()) }.catch { emit(emptyList()) }) { mine, shared ->
                val ids = mine.map { it.id }.toSet()
                mine + shared.filter { it.id !in ids }
            }
                .catch { e -> _state.update { it.copy(loading = false, error = "기록을 불러오지 못했어요") } }
                .collect { blocks ->
                    onBlocks(blocks)
                    loadPeople(blocks.filter { !it.mine }.map { it.ownerId })
                }
        }
        viewModelScope.launch {
            repo.observeShares().catch { emit(emptyList()) }.collect { list ->
                _state.update { it.copy(shares = list.associateBy { s -> s.rootId }) }
                loadPeople(list.flatMap { it.members.keys + it.pending.keys })
            }
        }
        viewModelScope.launch { repo.observeInvites().catch { emit(emptyList()) }.collect { list -> _state.update { it.copy(invites = list) } } }
    }

    /** 아직 모르는 사람만 읽어 둔다. */
    private fun loadPeople(uids: Collection<String>) {
        val missing = uids.filter { it.isNotBlank() && it !in _state.value.people }.distinct()
        if (missing.isEmpty()) return
        viewModelScope.launch {
            val found = repo.people(missing)
            if (found.isNotEmpty()) _state.update { it.copy(people = it.people + found) }
        }
    }

    // ---------- 공유 묶음(2026-11-13) ----------

    fun openShare(rootId: String) = _state.update { it.copy(shareSheet = rootId, inviteNote = null) }
    fun closeShare() = _state.update { it.copy(shareSheet = null, inviteNote = null) }
    fun clearInviteNote() = _state.update { if (it.inviteNote == null) it else it.copy(inviteNote = null) }

    private fun shareCall(function: String, payload: Map<String, Any?>, done: String, after: (GraphUiState) -> GraphUiState = { it }) {
        if (_state.value.shareBusy) return
        _state.update { it.copy(shareBusy = true) }
        viewModelScope.launch {
            when (val r = repo.share(function, payload)) {
                is GraphWriteResult.Ok -> _state.update { after(it.copy(shareBusy = false, toast = done)) }
                is GraphWriteResult.Err -> _state.update { it.copy(shareBusy = false, alert = r.message()) }
            }
        }
    }

    /** 초대 보내기. 결과는 안내(시트 뒤에 가려진다) 대신 시트 안 [inviteNote]로. */
    fun invite(rootId: String, handle: String, role: String, onSent: () -> Unit = {}) {
        val h = ShareRules.handle(handle)
        if (h.isEmpty() || _state.value.shareBusy) return
        _state.update { it.copy(shareBusy = true, inviteNote = null) }
        viewModelScope.launch {
            when (val r = repo.share("inviteToShare", mapOf("rootId" to rootId, "handle" to h, "role" to role))) {
                is GraphWriteResult.Ok -> { _state.update { it.copy(shareBusy = false, inviteNote = InviteNote(true, h)) }; onSent() }
                is GraphWriteResult.Err -> _state.update { it.copy(shareBusy = false, inviteNote = InviteNote(false, r.message())) }
            }
        }
    }

    fun respondInvite(rootId: String, accept: Boolean) =
        shareCall("respondShare", mapOf("rootId" to rootId, "accept" to accept), if (accept) "함께 기록해요" else "초대를 거절했어요")

    fun cancelInvite(rootId: String, uid: String) = shareCall("cancelShareInvite", mapOf("rootId" to rootId, "uid" to uid), "초대를 취소했어요")
    fun setShareRole(rootId: String, uid: String, role: String) = shareCall("setShareRole", mapOf("rootId" to rootId, "uid" to uid, "role" to role), "역할을 바꿨어요")
    fun removeMember(rootId: String, uid: String) = shareCall("removeShareMember", mapOf("rootId" to rootId, "uid" to uid), "내보냈어요")
    fun leaveShare(rootId: String) = shareCall("leaveShare", mapOf("rootId" to rootId), "기록 모음에서 나왔어요") {
        it.copy(shareSheet = null, tab = if (it.tab == rootId) null else it.tab, tabLayout = if (it.tab == rootId) null else it.tabLayout)
    }
    fun endShare(rootId: String) = shareCall("endShare", mapOf("rootId" to rootId), "공유를 끝냈어요") { it.copy(shareSheet = null) }

    /**
     * 은하는 화면을 열 때 계산한다(명세). 블록이 새로 생기거나 사라지면 배치를 다시 하고,
     * 칸이나 링크만 바뀌면 배치는 그대로 두고 내용만 바꾼다.
     */
    private fun onBlocks(blocks: List<GraphBlock>) {
        _state.update { s ->
            val graph = ConnectionGraph(blocks)
            // 배치에는 같은 기록의 대표만 있어서(2026-11-15) 배치가 가진 그래프의 기록과 비교한다.
            val sameIds = !s.loading && s.layout.graph.blocks.map { it.id }.toSet() == blocks.map { it.id }.toSet()
            val layout = if (sameIds) s.layout else GraphLayout(graph)
            val pending = s.pending?.takeIf { p -> blocks.none { it.id == p.id } }
            // 탭(2026-11-11): 고른 묶음이 남아 있으면 그 배치도 다시(기록 수가 같으면 그대로), 사라졌으면 전체로.
            val tabList = s.tab?.let { tabBlocks(graph, it) }
            val tab = s.tab?.takeIf { tabList != null && (it != FIELD_TAB || tabList.isNotEmpty()) }
            val tabLayout = if (tab == null) null else {
                val same = s.tabLayout != null && s.tabLayout.graph.blocks.map { it.id }.toSet() == tabList!!.map { it.id }.toSet()
                if (same) s.tabLayout else GraphLayout(ConnectionGraph(tabList!!))
            }
            s.copy(loading = false, graph = graph, layout = layout, pending = pending, tab = tab, tabLayout = tabLayout)
        }
    }

    /** 통계 설정 바꾸기(2026-11-14): 화면에 바로 반영하고 계정에 저장. */
    fun saveStatsPrefs(prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs) {
        _state.update { it.copy(statsPrefs = prefs) }
        viewModelScope.launch { repo.saveStatsPrefs(prefs) }
    }

    /** 묶음 이름 바꾸기(2026-11-11). 비우면 자동 이름(핵의 타이틀)으로. */
    fun renameGroup(coreId: String, name: String?) {
        val clean = name?.trim()?.take(20)?.ifEmpty { null }
        _state.update { s -> s.copy(groupNames = if (clean == null) s.groupNames - coreId else s.groupNames + (coreId to clean)) }
        viewModelScope.launch { repo.setGroupName(coreId, clean) }
    }

    /**
     * 묶음의 기록 모두 지우기(2026-11-12, 묶음 목록에서 밀어 [삭제]). 아래(하위)부터 하나씩 지운다.
     * 하나라도 실패하면 멈추고 알린다. 지운 묶음을 보고 있었으면 전체로, 정한 묶음 이름도 지운다.
     */
    /** 하위까지 모두 지우기(2026-11-16, 꾹 누르기 휴지통): 이 기록과 그 아래 기록. 서버는 deleteGroup(subtree). */
    fun deleteTree(id: String) {
        val s0 = _state.value
        val b = s0.graph.byId[id] ?: return
        val list = com.arch.sns.core.domain.graph.RecordPath.subtree(s0.graph, b)
        _state.update { it.copy(confirmDelete = null, toast = "지우는 중…") }
        viewModelScope.launch {
            when (val r = repo.deleteGroup(id, list.map { it.id }, subtree = true)) {
                is GraphWriteResult.Ok -> _state.update { it.copy(focus = null, history = emptyList(), sheet = null, edit = null, toast = "기록 ${list.size}개를 지웠어요") }
                is GraphWriteResult.Err -> _state.update { it.copy(toast = "다 지우지 못했어요: ${r.message()}. 다시 지우면 남은 것만 지워요") }
            }
        }
    }

    fun deleteGroup(coreId: String) {
        val s0 = _state.value
        // 남의 공유 묶음은 지우지 않는다(나가기만, 2026-11-13).
        if (s0.graph.byId[coreId]?.mine == false) { _state.update { it.copy(toast = "주인만 이 기록 모음을 지울 수 있어요") }; return }
        val list = tabBlocks(s0.graph, coreId)?.takeIf { coreId != FIELD_TAB } ?: return
        val ordered = list.sortedByDescending { s0.graph.ancestors(it).size }
        _state.update { it.copy(toast = "기록 모음을 지우는 중…") }
        viewModelScope.launch {
            // 서버 모드는 deleteGroup 함수 한 번(2026-11-12), 기기 모드는 하나씩.
            when (val r = repo.deleteGroup(coreId, ordered.map { it.id })) {
                is GraphWriteResult.Ok -> {
                    if (s0.groupNames.containsKey(coreId)) repo.setGroupName(coreId, null)
                    _state.update { it.copy(tab = if (it.tab == coreId) null else it.tab, tabLayout = if (it.tab == coreId) null else it.tabLayout, focus = null, history = emptyList(), sheet = null, toast = "기록 ${ordered.size}개를 지웠어요") }
                }
                is GraphWriteResult.Err -> _state.update { it.copy(toast = "기록 모음을 다 지우지 못했어요: ${r.message()}. 다시 지우면 남은 것만 지워요") }
            }
        }
    }

    /** 통계 페이지 열기·닫기(2026-11-11). */
    fun openStats(id: String, scope: com.arch.sns.core.domain.graph.StatsScope) = _state.update { it.copy(stats = id to scope, sheet = null) }
    fun closeStats() = _state.update { it.copy(stats = null) }

    /** 탭 고르기(2026-11-11). null이면 전체. 같은 탭을 다시 누르면 전체로. */
    fun showToast(text: String) = _state.update { it.copy(toast = text) }

    /** 이 기록이 든 묶음 탭을 연다(CSV 가져오기 뒤, 2026-11-13). 아직 목록에 없으면 false. */
    fun selectGroupOf(blockId: String): Boolean {
        val s = _state.value
        if (s.graph.blocks.none { it.id == blockId }) return false
        val tab = s.tabs.firstOrNull { t -> t.key != FIELD_TAB && tabBlocks(s.graph, t.key)?.any { it.id == blockId } == true } ?: return true
        if (s.tab != tab.key) selectTab(tab.key)
        return true
    }

    fun selectTab(key: String?) = _state.update { s ->
        val k = key?.takeIf { it != s.tab }
        val list = k?.let { tabBlocks(s.graph, it) }
        if (k == null || list.isNullOrEmpty()) s.copy(tab = null, tabLayout = null)
        else s.copy(tab = k, tabLayout = GraphLayout(ConnectionGraph(list)))
    }

    fun open(id: String) = _state.update { s ->
        if (s.edit != null) return@update s
        val hist = if (s.focus != null && s.focus != id) s.history + s.focus else s.history
        s.copy(focus = id, history = hist, sheet = null)
    }

    fun back() = _state.update { s ->
        if (s.edit != null || s.history.isEmpty()) s else s.copy(focus = s.history.last(), history = s.history.dropLast(1))
    }

    fun askDelete(id: String) = _state.update { s ->
        val b = s.graph.byId[id]
        if (b != null && !s.canEdit(b)) s.copy(toast = "내가 쓴 기록만 지울 수 있어요") else s.copy(confirmDelete = id)
    }
    fun cancelDelete() = _state.update { it.copy(confirmDelete = null) }

    /** 블록 지우기: 서버가 하위의 상위를 떼고 링크를 글자로 남긴다. 지우면 원자 보기를 닫는다. */
    fun deleteBlock() {
        val id = _state.value.confirmDelete ?: return
        _state.update { it.copy(confirmDelete = null) }
        viewModelScope.launch {
            when (val r = repo.delete(id)) {
                is GraphWriteResult.Ok -> _state.update { it.copy(focus = null, history = emptyList(), sheet = null, edit = null, hideOthers = false, toast = "기록을 지웠어요") }
                is GraphWriteResult.Err -> _state.update { it.copy(toast = r.message()) }
            }
        }
    }

    fun closeFocus() = _state.update { it.copy(focus = null, history = emptyList(), sheet = null, edit = null, hideOthers = false) }

    fun toggleRotate() = _state.update { it.copy(rotating = !it.rotating, toast = if (it.rotating) "회전 중지!" else "회전 시작!") }

    /** 관심사 예시 넣기(2026-11-16). 넣고 나면 기록이 흘러 들어오고 예시 안내가 뜬다. */
    fun seedSamples(sets: List<String>, done: () -> Unit) {
        if (sets.isEmpty() || _state.value.seeding) return
        _state.update { it.copy(seeding = true) }
        viewModelScope.launch {
            when (val r = repo.seedSamples(sets)) {
                is GraphWriteResult.Ok -> { _state.update { it.copy(seeding = false, sampleFirst = r.blockId.ifEmpty { null }) }; done() }
                is GraphWriteResult.Err -> _state.update { it.copy(seeding = false, toast = "예시 기록을 넣지 못했어요") }
            }
        }
    }

    fun toggleList() = _state.update { it.copy(listView = !it.listView) }
    fun toggleOmni() = _state.update { it.copy(omniHidden = !it.omniHidden) }

    fun toggleImmersive() = _state.update { if (it.focus != null) it.copy(atomImmersive = !it.atomImmersive) else it.copy(universeImmersive = !it.universeImmersive) }
    fun toggleHide() = _state.update { it.copy(hideOthers = !it.hideOthers, toast = if (it.hideOthers) "연관 기록 켜짐" else "연관 기록 꺼짐") }

    // ---- 원자 길 찾기(2026-11-16) ----

    /** 그 기록이 가운데인 화면으로(경로까지). 같은 기록의 다른 회차면 그 회차를 고른다. 지도와 원자 보기는 닫는다. */
    fun go(id: String) = _state.update { s ->
        val b = s.graph.byId[id] ?: return@update s
        val rep = s.graph.repOf(b.id)
        s.copy(pathCur = rep, pathInst = b.id.takeIf { it != rep }, pathQuery = null, mapOpen = false, focus = null, history = emptyList(), sheet = null, tab = null, tabLayout = null)
    }

    /** 처음 화면(내 기록). */
    fun pathHome() = _state.update { it.copy(pathCur = null, pathInst = null, pathQuery = null) }

    /** 한 단계 위: 고른 회차의 상위(그 회차를 고른 채로). 맨 위면 처음 화면. */
    fun pathUp() {
        val s = _state.value
        val inst = s.pathInstBlock ?: return pathHome()
        val parent = s.graph.parentOf(inst)
        if (parent != null) go(parent.id) else pathHome()
    }

    fun pickInstance(id: String) = _state.update { s -> s.copy(pathInst = id.takeIf { it != s.pathCur }) }

    fun pathSearch(text: String) = _state.update { it.copy(pathQuery = text.takeIf { t -> t.isNotBlank() }) }

    /** 안드로이드 뒤로 가기. 처리했으면 true(처음 화면이면 false라 앱이 처리한다). */
    fun pathBack(): Boolean {
        val s = _state.value
        when {
            s.mapOpen -> _state.update { it.copy(mapOpen = false, focus = null, history = emptyList()) }
            s.pathQuery != null -> _state.update { it.copy(pathQuery = null) }
            s.pathCur != null -> pathUp()
            else -> return false
        }
        return true
    }

    /** 전체 지도: 지금 가운데 기록 자리로 가서 확대해 연다(처음 화면이면 전체). */
    fun openMap() = _state.update { s ->
        s.copy(mapOpen = true, tab = null, tabLayout = null, listView = false, search = null, locate = s.pathInstBlock?.id, focus = null, history = emptyList())
    }

    /** 원자 보기는 편집할 때만(2026-11-16). 편집이 끝났거나 다른 곳에서 열려고 하면 길 찾기의 그 기록으로 옮긴다. */
    fun focusToPath() {
        val s = _state.value
        val f = s.focus ?: return
        if (s.edit != null || s.mapOpen) return
        go(f)
    }

    fun openSheet(id: String) = _state.update { if (it.edit != null) it else it.copy(sheet = id) }
    fun closeSheet() = _state.update { it.copy(sheet = null) }

    /** 위치 보기: 그 기록이 든 묶음 탭(홀로 포함)으로 옮겨 그 안에서 찾아 보인다(2026-11-14, 전에는 지금 탭 그대로). */
    fun locate(id: String) = _state.update { s ->
        val key = s.tabs.firstOrNull { t -> tabBlocks(s.graph, t.key)?.any { it.id == id } == true }?.key
        val list = key?.let { tabBlocks(s.graph, it) }
        val inTab = when {
            key == null || list.isNullOrEmpty() -> s
            s.tab == key && s.tabLayout != null -> s
            else -> s.copy(tab = key, tabLayout = GraphLayout(ConnectionGraph(list)))
        }
        inTab.copy(locate = id, focus = null, history = emptyList(), sheet = null, search = null, hideOthers = false)
    }
    fun located() = _state.update { it.copy(locate = null) }
    fun toastShown() = _state.update { it.copy(toast = null) }

    // ---- 찾기 ----
    fun startSearch() = _state.update { it.copy(search = SearchState()) }
    fun query(text: String) = _state.update { it.copy(search = SearchState(query = text)) }
    fun pickGroup(name: String) = _state.update { s ->
        val q = s.search ?: return@update s
        s.copy(search = if (q.keyword == null) q.copy(keyword = name.removePrefix("@")) else q.copy(place = name))
    }
    fun searchBack(level: Int) = _state.update { s ->
        val q = s.search ?: return@update s
        s.copy(search = if (level == 0) q.copy(keyword = null, place = null) else q.copy(place = null))
    }
    fun closeSearch() = _state.update { it.copy(search = null) }

    // ---- 편집 ----
    /** 편집 열기. [full]이면 처음부터 전체 화면(기록 시트가 전체 화면일 때 편집을 누름, 2026-11-10). */
    fun startEdit(upFirst: Boolean = false, full: Boolean = false) = _state.update { s ->
        val id = s.focus ?: return@update s
        val b = s.graph.byId[id] ?: return@update s
        // 공유 묶음(2026-11-13): 고칠 권한이 없으면 편집을 열지 않는다.
        if (!s.canEdit(b)) return@update s.copy(toast = if (s.shares[b.shareId]?.roleOf(s.myUid) == com.arch.sns.core.domain.graph.ShareRole.VIEWER) "보기 권한이라 고칠 수 없어요" else "내가 쓴 기록만 고칠 수 있어요")
        var rows = rowsOf(b)
        // 상위 자리는 늘 하나(새 기록과 같게, 2026-11-10). 비워 두면 저장하지 않는다.
        if (rows.none { it.kind == "parent" }) rows = listOf(EditRow("", "parent")) + rows
        rows = withPlaceSlot(rows)
        val active = if (upFirst) rows.indexOfFirst { it.kind == "parent" } else null
        s.copy(
            sheet = null,
            edit = EditDraft(
                b.id, false, b.keyword, b.title, rows, active = active, full = full, initial = b.title to rows,
                photos = b.photos.map { PhotoSlot(id = it, path = it) }, initialPhotos = b.photos,
            ),
        )
    }

    /** 블록 만들기(상단 바 +) 또는 하위 블록 추가(parent가 있으면). */
    fun startNew(parentId: String? = null) = _state.update { s ->
        if (s.edit != null) return@update s
        val parent = parentId?.let { s.graph.byId[it] }
        val keyword = parent?.let { p -> s.graph.children[p.id]?.firstOrNull()?.keyword ?: p.keyword }.orEmpty()
        val rows = if (parent != null) listOf(EditRow(parent.keyword, "parent", targets = listOf(parent.id))) else listOf(EditRow("", "parent"))
        val id = repo.newBlockId()
        val hist = if (s.focus != null) s.history + s.focus else s.history
        s.copy(focus = id, history = hist, sheet = null, search = null, edit = EditDraft(id, true, keyword, "", rows))
    }

    fun editKeyword(v: String) = updateEdit { it.copy(keyword = v.removePrefix("@"), error = null) }
    fun editTitle(v: String) = updateEdit { it.copy(title = v, error = null) }
    fun editKey(i: Int, v: String) = updateRow(i) { it.copy(key = v) }
    fun editText(i: Int, v: String) = updateRow(i) { it.copy(text = v) }
    fun editRow(i: Int, v: EditRow) = updateRow(i) { v }
    /** 자료형 바꾸기(자료형 고르기 판, 2026-11-10). 링크 자료형은 여기서 바꾸지 않는다. */
    fun editKind(i: Int, kind: String) = updateRow(i) { if (it.isLink) it else it.copy(kind = kind, original = null) }
    /** 종류 색 바꾸기(원자 보기 카드의 종류 점, 2026-11-10). */
    fun setKeywordColor(keyword: String, index: Int) {
        GraphColors.assigned = GraphColors.assigned + (keyword to index)
        viewModelScope.launch { repo.setKeywordColor(keyword, index) }
    }

    fun dismissAlert() = _state.update { it.copy(alert = null) }

    /** 기록 시간 바꾸기(2026-11-11): 같은 기록 시간 줄의 점을 꾹 누르면 창을 연다. */
    // 편집 중에도 연다(2026-11-16, 기록 시간 바꾸기는 편집 안에 있다).
    fun askTime(id: String) = _state.update { it.copy(editTime = id) }
    fun cancelTime() = _state.update { it.copy(editTime = null) }
    fun saveTime(id: String, at: Long) {
        _state.update { it.copy(editTime = null) }
        viewModelScope.launch {
            when (val r = repo.setRecordedAt(id, at)) {
                is GraphWriteResult.Ok -> _state.update { it.copy(toast = "기록 시간을 바꿨어요") }
                is GraphWriteResult.Err -> _state.update { it.copy(alert = r.message()) }
            }
        }
    }

    /** 기록 편집 양식의 동작(새 기록 화면과 같은 양식, 2026-11-10). 종류는 고치지 않는다. */
    internal val form: RecordForm = object : RecordForm {
        override fun setTitle(v: String) = editTitle(v)
        // 종류도 고칠 수 있다(2026-11-14). 저장할 때 같은 기록이 더 있으면 함께 바꿀지 묻는다.
        override fun setKeyword(v: String) = updateEdit { it.copy(keyword = v.trim().removePrefix("@"), error = null, errorKey = null) }
        override fun setKey(i: Int, v: String) = editKey(i, v)
        override fun setText(i: Int, v: String) = editText(i, v)
        override fun setRow(i: Int, value: EditRow) = editRow(i, value)
        override fun setKind(i: Int, kind: String) = editKind(i, kind)
        override fun setCode(i: Int, code: String) = updateRow(i) { it.copy(code = code) }
        override fun focus(i: Int?, part: String?) = focusRow(i, part)
        override fun addRow() = this@GraphViewModel.addRow("text")
        override fun addLink() = this@GraphViewModel.addRow("block")
        override fun removeRow(i: Int) = this@GraphViewModel.removeRow(i)
        override fun pick(i: Int, id: String) = pickTarget(i, id)
        override fun unpick(i: Int, id: String) = removeTarget(i, id)
        override fun setPlace(i: Int, value: EditRow) = updateEdit { it.copy(rows = fillFromPlace(it.rows, i, value), error = null, errorKey = null) }
        override fun addPhotos(locals: List<String>) {
            val d = _state.value.edit ?: return
            val added = newPhotoSlots(d.photos, locals)
            if (added.isEmpty()) return
            updateEdit { it.copy(photos = it.photos + added, error = null, errorKey = null) }
            for (slot in added) viewModelScope.launch {
                val path = repo.uploadPhoto(d.blockId, slot.local!!)
                updateEdit { e -> e.copy(photos = e.photos.map { if (it.id == slot.id) it.copy(path = path, failed = path == null) else it }) }
            }
        }
        override fun removePhoto(id: String) = updateEdit { it.copy(photos = it.photos.filterNot { p -> p.id == id }, error = null, errorKey = null) }
        override fun makeCover(id: String) = updateEdit { it.copy(photos = coverFirst(it.photos, id)) }
        // 종류 색(2026-11-10): 편집에서도 바꾼다. 이 종류의 모든 기록에 바로 적용(저장과 따로).
        override fun openColor() = updateEdit { it.copy(colorOpen = !it.colorOpen) }
        override fun setNewColor(i: Int) {
            val d = _state.value.edit ?: return
            setKeywordColor(d.keyword, i)
            updateEdit { it.copy(colorOpen = false) }
        }
    }

    fun focusRow(i: Int?, part: String? = null) = updateEdit { it.copy(active = i, part = part) }
    fun addRow(kind: String) = updateEdit { d ->
        if (kind == "parent" && d.rows.any { it.kind == "parent" }) return@updateEdit d.copy(active = d.rows.indexOfFirst { it.kind == "parent" })
        val rows = if (kind == "parent") listOf(EditRow("", "parent")) + d.rows else d.rows + EditRow("", kind)
        d.copy(rows = rows, active = if (kind == "parent") 0 else rows.lastIndex)
    }
    fun removeRow(i: Int) = updateEdit { d -> if (d.rows.getOrNull(i)?.let { it.kind == "parent" || it.isPlaceSlot } == true) d else d.copy(rows = d.rows.filterIndexed { j, _ -> j != i }, active = null) }
    fun pickTarget(i: Int, blockId: String) = updateRow(i) { r ->
        val target = _state.value.graph.byId[blockId]
        val key = if (r.key.isBlank() && r.kind == "parent") target?.keyword.orEmpty() else r.key
        when {
            r.kind == "parent" -> r.copy(key = key, targets = listOf(blockId), text = "")
            r.targets.size >= 10 || blockId in r.targets -> r
            else -> r.copy(targets = r.targets + blockId, text = "")
        }
    }
    fun removeTarget(i: Int, blockId: String) = updateRow(i) { it.copy(targets = it.targets - blockId) }
    fun setFull(full: Boolean) = updateEdit { it.copy(full = full) }

    /** 닫기: 고친 게 있으면 묻는다. */
    fun requestCloseEdit() = _state.update { s ->
        val d = s.edit ?: return@update s
        if (d.dirty && (!d.isNew || d.title.isNotBlank() || d.rows.any { it.kind != "parent" && !it.isEmptyPlaceSlot })) s.copy(edit = d.copy(confirmDiscard = true)) else discard(s)
    }
    fun keepEditing() = updateEdit { it.copy(confirmDiscard = false) }
    fun discardEdit() = _state.update { discard(it) }

    private fun discard(s: GraphUiState): GraphUiState {
        val d = s.edit ?: return s
        return if (d.isNew) {
            val prev = s.history.lastOrNull()
            s.copy(edit = null, focus = prev, history = s.history.dropLast(1))
        } else s.copy(edit = null)
    }

    fun save() {
        val s = _state.value
        val raw = s.edit ?: return
        val slot = raw.rows.firstOrNull { it.kind == "parent" }
        if (slot != null && slot.targets.isEmpty() && slot.text.isNotBlank()) {
            updateEdit { it.copy(error = "상위 기록은 후보에서 골라 주세요", errorKey = PARENT_SLOT) }
            return
        }
        // 비운 상위 자리는 빼고, 관계 이름(키)이 비면 고른 기록의 종류를 쓴다.
        val d = raw.copy(rows = raw.rows.mapNotNull { r ->
            when {
                r.kind != "parent" -> r
                r.targets.isEmpty() -> null
                r.key.isBlank() -> r.copy(key = s.graph.byId[r.targets.first()]?.keyword ?: "상위")
                else -> r
            }
        })
        raw.photoProblem()?.let { m -> updateEdit { it.copy(error = m, errorKey = PHOTOS_SLOT) }; return }
        val problem = GraphDraftRules.problemOf(d)
        if (problem != null) {
            // 저장 못 하는 이유는 그 칸 밑에(2026-11-10). 칸이 정해지지 않은 문제는 상위 칸 문제뿐이다.
            updateEdit { it.copy(error = problem.second, errorKey = problem.first ?: PARENT_SLOT) }
            return
        }
        // 단계 한도(2026-11-14): 상위를 바꾸면 이 기록의 하위까지 함께 내려간다.
        val newParent = d.rows.firstOrNull { it.kind == "parent" }?.targets?.firstOrNull()
        val oldParent = if (d.isNew) null else s.graph.byId[d.blockId]?.parentId
        if ((d.isNew || newParent != oldParent) && com.arch.sns.core.domain.graph.GraphDepth.tooDeep(s.graph, d.blockId, newParent)) {
            val max = com.arch.sns.core.domain.graph.GraphDepth.MAX
            val withKids = !d.isNew && com.arch.sns.core.domain.graph.GraphDepth.heightOf(s.graph, d.blockId) > 1
            updateEdit { it.copy(error = if (withKids) "하위 기록까지 옮기면 ${max}단계를 넘어요" else "더 아래로는 만들 수 없어요(${max}단계까지)", errorKey = PARENT_SLOT) }
            return
        }
        val fields = d.rows.filterNot { it.isEmptyPlaceSlot }.mapNotNull { r -> wireOf(r, s.graph) }
        // 종류·타이틀 바꾸기(2026-11-14): 같은 기록이 더 있으면 먼저 묻는다.
        val orig = if (d.isNew) null else s.graph.byId[d.blockId]
        val renamed = orig != null && (d.keyword.trim() != orig.keyword || d.title.trim() != orig.title)
        // 같은 기록은 분류·타이틀·상위가 같은 것. 이름이나 상위를 바꿨고 같은 기록이 더 있으면 한 번만 묻는다(2026-11-16).
        val sameCount = if (orig == null) 0 else s.graph.recordCount(orig)
        val moved = orig != null && newParent != oldParent
        if ((renamed || moved) && sameCount > 1 && d.sameAll == null) {
            updateEdit { it.copy(sameAsk = sameCount) }
            return
        }
        val all = sameCount > 1 && d.sameAll == true
        val moveAll = moved && all
        val renameAll = all
        updateEdit { it.copy(saving = true, error = null, sameAsk = null) }
        viewModelScope.launch {
            val result = if (d.isNew) {
                repo.create(d.blockId, d.keyword.trim(), d.title.trim(), fields, photos = d.photoPaths)
            } else if ((renamed || moveAll) && orig != null) {
                // 칸·사진·상위는 예전 이름으로 먼저 저장하고, 같은 기록을 옮긴 뒤(moveSameRecords), 이름은 renameRecord가 함께 바꾼다.
                var r = repo.republish(d.blockId, orig.title, fields, d.photoPaths.takeIf { it != d.initialPhotos })
                if (r is GraphWriteResult.Ok && moveAll) r = repo.moveSame(d.blockId, oldParent)
                if (r is GraphWriteResult.Ok && renamed) r = repo.rename(d.blockId, d.keyword.trim(), d.title.trim(), all = renameAll)
                r
            } else {
                repo.republish(d.blockId, d.title.trim(), fields, d.photoPaths.takeIf { it != d.initialPhotos })
            }
            _state.update { st ->
                when (result) {
                    is GraphWriteResult.Ok -> st.copy(
                        edit = null,
                        focus = result.blockId,
                        pending = if (d.isNew) GraphWire.block(result.blockId, mapOf("keyword" to d.keyword.trim(), "title" to d.title.trim(), "fields" to fields), System.currentTimeMillis(), System.currentTimeMillis()) else st.pending,
                        toast = when {
                            !d.isNew -> "저장했어요"
                            d.rows.any { it.kind == "parent" && it.targets.isNotEmpty() } -> "하위 기록을 만들었어요"
                            else -> "기록을 만들었어요"
                        },
                    )
                    is GraphWriteResult.Err -> {
                        // 칸 문제면 그 칸 밑에, 서버 문제면 알림 창(2026-11-10).
                        val place = errorPlace(result, d)
                        if (place != null) st.copy(edit = st.edit?.copy(saving = false, error = result.message(), errorKey = place))
                        else st.copy(alert = result.message(), edit = st.edit?.copy(saving = false, error = null, errorKey = null))
                    }
                }
            }
        }
    }

    /** 다른 시간대의 같은 기록도 함께 바꿀지 답하고 저장을 이어 간다. */
    fun saveSame(all: Boolean) {
        updateEdit { it.copy(sameAsk = null, sameAll = all) }
        save()
        updateEdit { it.copy(sameAll = null) }
    }

    fun cancelSame() = updateEdit { it.copy(sameAsk = null) }

    private fun updateEdit(f: (EditDraft) -> EditDraft) = _state.update { s -> s.edit?.let { s.copy(edit = f(it)) } ?: s }
    private fun updateRow(i: Int, f: (EditRow) -> EditRow) = updateEdit { d ->
        d.copy(rows = d.rows.mapIndexed { j, r -> if (j == i) f(r) else r }, error = null)
    }

    companion object {
        fun rowsOf(b: GraphBlock): List<EditRow> = b.wire.mapNotNull { f ->
            val key = f["key"] as? String ?: return@mapNotNull null
            when (val kind = GraphWire.kindOf(f)) {
                "parent" -> EditRow(key, kind, targets = listOfNotNull(b.parentId), text = if (b.parentId == null) GraphWire.refsOf(f["value"]).firstOrNull()?.get("label") as? String ?: "" else "")
                "block" -> {
                    val refs = GraphWire.refsOf(f["value"])
                    val ids = refs.mapNotNull { it["blockId"] as? String }
                    EditRow(key, kind, targets = ids, text = if (ids.isEmpty()) refs.firstOrNull()?.get("label") as? String ?: "" else "")
                }
                in GraphWire.editableKinds -> EditRow(key, kind, text = GraphWire.valueText(f).let { t -> if (kind == "percent") t.removeSuffix("%") else t })
                "score" -> EditRow(key, kind, text = (f["value"] as? Number)?.toDouble()?.let { d -> if (d == Math.floor(d)) d.toLong().toString() else d.toString() } ?: "", max = GraphWire.typeInt(f, "max") ?: 5)
                "place" -> {
                    @Suppress("UNCHECKED_CAST")
                    val v = f["value"] as? Map<String, Any?>
                    EditRow(key, kind, text = (v?.get("name") as? String).orEmpty(), place = v?.takeIf { it["kakaoId"] != null })
                }
                "table" -> EditRow(
                    key, kind,
                    rows = GraphWire.typeInt(f, "rows") ?: 2,
                    cols = GraphWire.typeInt(f, "cols") ?: 4,
                    pairs = (f["value"] as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.let { m -> (m["k"]?.toString() ?: "") to (m["v"]?.toString() ?: "") } }.orEmpty(),
                )
                "money" -> EditRow(key, kind, text = (f["value"] as? Number)?.toDouble()?.let { d -> if (d == Math.floor(d)) d.toLong().toString() else d.toString() } ?: "", code = GraphWire.moneyCode(f))
                else -> EditRow(key, kind, text = GraphWire.valueText(f), original = f)
            }
        }.let { rows -> rows.filter { it.kind == "parent" } + rows.filter { it.kind != "parent" } }

        /** 서버 오류가 가리키는 칸(errorKey). 칸으로 정할 수 없는 서버 문제면 null(알림 창, 2026-11-10). */
        fun errorPlace(r: GraphWriteResult.Err, d: EditDraft): String? = when {
            r.reason == "parent_cycle" || r.reason == "too_deep" -> PARENT_SLOT
            r.reason != "invalid_block" -> null
            r.problem == "parent_many" -> PARENT_SLOT
            r.problem?.startsWith("keyword_") == true || r.key == "@" -> "@"
            r.problem?.startsWith("title_") == true || r.key == "title" -> "title"
            r.key != null && d.rows.any { it.key.trim() == r.key } -> r.key
            else -> null
        }

        /** @see GraphDraftRules.problemOf */
        fun problemOf(d: EditDraft): Pair<String?, String>? = GraphDraftRules.problemOf(d)

        fun wireOf(r: EditRow, graph: ConnectionGraph): Map<String, Any?>? {
            val key = r.key.trim()
            return when (r.kind) {
                "parent" -> GraphWire.parentField(key, r.targets.firstOrNull()?.let { graph.byId[it] }, r.text)
                "block" -> GraphWire.linkField(key, r.targets.mapNotNull { graph.byId[it] }, r.text)
                "score" -> mapOf("key" to key, "type" to mapOf("kind" to "score", "max" to r.max), "value" to r.text.trim().toDoubleOrNull())
                "place" -> GraphWire.field(key, "place", r.place ?: r.text.trim().takeIf { it.isNotEmpty() }?.let { mapOf("name" to it) })
                "table" -> mapOf(
                    "key" to key,
                    "type" to mapOf("kind" to "table", "rows" to r.rows, "cols" to r.cols),
                    "value" to r.pairs.filter { it.first.isNotBlank() }.map { mapOf("k" to it.first.trim(), "v" to it.second.trim()) }.ifEmpty { null },
                )
                "money" -> GraphWire.moneyField(key, r.code, if (r.text.isBlank()) null else GraphWire.moneyFromText(r.code, r.text))
                // 체크(2026-11-13): 빈 글자도 아니요(false)로 저장.
                "check" -> GraphWire.field(key, "check", GraphWire.checkOf(r.text))
                in GraphWire.editableKinds -> GraphWire.field(key, r.kind, if (r.text.isBlank()) null else GraphWire.valueFromText(r.kind, r.text))
                else -> r.original?.let { it + ("key" to key) }
            }
        }
    }
}
