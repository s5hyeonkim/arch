package com.arch.sns.feature.graph

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphLayout
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.GraphWriteResult
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordClip
import com.arch.sns.core.domain.graph.message
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GraphViewModel(private val repo: GraphRepository) : ViewModel() {
    private val _state = MutableStateFlow(GraphUiState())
    val state: StateFlow<GraphUiState> = _state.asStateFlow()

    /**
     * init보다 먼저 둔다(2026-11-17). Main.immediate로 observe가 생성 중에 onBlocks를 부르면
     * 아래 칸이 아직 null이라 isEmpty NPE가 난다.
     */
    /** 마지막으로 받은 기록(지운 기록을 바로 숨기고 다시 그릴 때 쓴다). */
    private var lastBlocks: List<GraphBlock> = emptyList()

    /** 지우는 중이라 서버가 지우기 전에도 화면에서 바로 뺄 기록 id(2026-11-16). 서버에서 사라지면 목록에서도 뺀다. */
    private var hidden: Set<String> = emptySet()

    /** 하위 줄 상태 드롭: 서버·observe가 따라오기 전 바로 보여 줄 값(2026-11-17). */
    private var pendingStatus: Map<String, PlanStatus> = emptyMap()

    /** 표에서 고친 칸: 서버가 따라오기 전 바로 보여 줄 칸 목록과, 고칠 때의 서버 수정 시각(2026-11-17). 서버 시각이 바뀌면 뺀다. */
    private var pendingWire: Map<String, Pair<List<Map<String, Any?>>, Long>> = emptyMap()

    /** 바꾼 타이틀: 서버가 따라오기 전 바로 보여 준다(2026-11-17, 표에서 이름 바꾸기). 서버 값이 같아지면 뺀다. */
    private var pendingTitle: Map<String, String> = emptyMap()

    /** 바꾼 언제: 서버가 따라오기 전 바로 보여 준다(2026-11-17, 타임라인 끌기·언제 바꾸기). 서버 값이 같아지면 뺀다. */
    private var pendingTime: Map<String, Long> = emptyMap()
    /** 기간 끝(2026-11-30). -1이면 끝 없음(한때). */
    private var pendingEnd: Map<String, Long> = emptyMap()

    /** 표에서 막 만든 기록: 서버에서 들어오기 전 바로 보여 준다(2026-11-17). */
    private var pendingNew: Map<String, GraphBlock> = emptyMap()

    /** 서버(또는 기기)에서 기록 목록을 한 번이라도 받았나. */
    private var received = false

    /** 예전 예시 장소에 좌표를 채우는 중(한 번만, 2026-11-18). */
    private var placeFixStarted = false

    private val share = GraphShareSession(repo, viewModelScope, _state)
    private val path = GraphPathSession(repo, viewModelScope, _state)
    private val edit = GraphEditSession(
        repo, viewModelScope, _state,
        preview = { id, title, wire -> previewEdit(id, title, wire) },
        unpreview = { id -> pendingWire = pendingWire - id; pendingTitle = pendingTitle - id; onBlocks(lastBlocks) },
    )

    init {
        // 서버에 닿기 전 새 기록(2026-11-17, 새 기록 화면은 기다리지 않고 넘어온다). 알림은 앱 맨 위에서.
        // 서버에서 기록을 한 번이라도 받은 뒤에만(처음 빈 목록으로 그리면 "기록 없음"으로 보여 관심사 묻기가 뜬다).
        viewModelScope.launch { ServerTasks.optimistic.collect { if (received) onBlocks(lastBlocks) } }
        // 종류 색(2026-11-10): 고른 색을 화면 전체 색표에 넣는다.
        viewModelScope.launch { repo.observeKeywordColors().catch { }.collect { GraphColors.assigned = it } }
        viewModelScope.launch { repo.observeGroupNames().catch { }.collect { names -> _state.update { it.copy(groupNames = names) } } }
        viewModelScope.launch { repo.observeChildOrders().catch { }.collect { o -> _state.update { it.copy(childOrders = o) } } }
        viewModelScope.launch { repo.observeStatsPrefs().catch { }.collect { p -> _state.update { it.copy(statsPrefs = p) } } }
        viewModelScope.launch { repo.observeUiSkin().catch { }.collect { sk -> _state.update { it.copy(uiSkin = sk) } } }
        viewModelScope.launch { repo.observeShop().catch { }.collect { shop -> _state.update { it.copy(uiShop = shop) } } }
        viewModelScope.launch {
            repo.observeShopListings().catch { emit(emptyList()) }.collect { list ->
                _state.update { it.copy(shopListings = list) }
            }
        }
        viewModelScope.launch {
            repo.observeMyShopSubmissions().catch { emit(emptyList()) }.collect { list ->
                _state.update { it.copy(myShopSubmissions = list) }
            }
        }
        viewModelScope.launch {
            repo.observePendingShopSubmissions().catch { emit(emptyList()) }.collect { list ->
                _state.update { it.copy(pendingShopSubmissions = list) }
            }
        }
        _state.update {
            it.copy(
                myUid = repo.myUid,
                isShopOps = repo.myUid.isNotBlank() && repo.myUid in repo.shopOpsUids(),
            )
        }
        // 내 기록 + 공유 묶음의 남의 기록(2026-11-13). 공유가 늦게 와도 내 기록은 먼저 그린다.
        viewModelScope.launch {
            combine(repo.observeMine(), repo.observeShared().onStart { emit(emptyList()) }.catch { emit(emptyList()) }) { mine, shared ->
                val ids = mine.map { it.id }.toSet()
                mine + shared.filter { it.id !in ids }
            }
                .catch { e -> _state.update { it.copy(loading = false, error = "기록을 불러오지 못했어요") } }
                .collect { blocks ->
                    received = true
                    onBlocks(blocks)
                    fixSamplePlaces(blocks)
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

    // ---------- 공유 묶음 → GraphShareSession ----------
    fun openShare(rootId: String) { cinemaReturnAt = null; share.openShare(rootId) }
    fun closeShare() = share.closeShare()
    fun clearInviteNote() = share.clearInviteNote()
    fun invite(rootId: String, handle: String, role: String, onSent: () -> Unit = {}) = share.invite(rootId, handle, role, onSent)
    fun respondInvite(rootId: String, accept: Boolean) = share.respondInvite(rootId, accept)
    fun cancelInvite(rootId: String, uid: String) = share.cancelInvite(rootId, uid)
    fun setShareRole(rootId: String, uid: String, role: String) = share.setShareRole(rootId, uid, role)
    fun removeMember(rootId: String, uid: String) = share.removeMember(rootId, uid)
    fun leaveShare(rootId: String) = share.leaveShare(rootId)
    fun endShare(rootId: String) = share.endShare(rootId)

    fun deleteNoteShown() = _state.update { it.copy(deleteNote = null) }

    /**
     * 이미 넣은 여행·맛집 예시에 장소 좌표가 없으면 채운다(2026-11-18).
     * 서버 `seedSamples`를 다시 부르지 않아도 장소 보기를 바로 볼 수 있다.
     */
    private fun fixSamplePlaces(blocks: List<GraphBlock>) {
        if (placeFixStarted) return
        // CSV로 넣은 관심사 예시(장소=텍스트)도 맞춤. 고칠 게 없으면 다음에 다시 보지 않음.
        val targets = blocks.filter { SamplePlaceFix.needsFix(it) }
        if (targets.isEmpty()) return
        placeFixStarted = true
        // 화면에는 먼저 좌표를 넣고, 서버에는 이어서 저장.
        for (b in targets) {
            val wire = SamplePlaceFix.fixedWire(b) ?: continue
            pendingWire = pendingWire + (b.id to (wire to b.updatedAt))
        }
        onBlocks(lastBlocks)
        viewModelScope.launch {
            var n = 0
            for (b in targets) {
                val wire = SamplePlaceFix.fixedWire(b) ?: continue
                when (repo.republish(b.id, b.title, wire)) {
                    is GraphWriteResult.Ok -> n++
                    is GraphWriteResult.Err -> pendingWire = pendingWire - b.id
                }
            }
            if (n > 0) showToast("장소 보기용 좌표를 채웠어요")
            onBlocks(lastBlocks)
        }
    }

    private fun hide(ids: Collection<String>) {
        val set = ids.toSet()
        if (set.isEmpty()) return
        hidden = hidden + set
        // 지우기 직후 낙관적 새 기록이 다시 끼어들지 않게(2026-11-24).
        pendingNew = pendingNew - set
        ServerTasks.drop(set)
        onBlocks(lastBlocks)
    }

    private fun unhide(ids: Collection<String>) {
        hidden = hidden - ids.toSet()
        onBlocks(lastBlocks)
    }

    private fun onBlocks(incoming: List<GraphBlock>) {
        lastBlocks = incoming
        // 서버에서 이미 사라진 것은 숨김·낙관적 목록에서 뺀다.
        // (숨김만 풀고 pendingNew/optimistic을 남기면 지운 기록이 바로 다시 붙었다, 2026-11-24.)
        if (hidden.isNotEmpty()) {
            val gone = hidden.filter { h -> incoming.none { it.id == h } }.toSet()
            if (gone.isNotEmpty()) {
                pendingNew = pendingNew - gone
                ServerTasks.drop(gone)
                hidden = hidden - gone
            }
        }
        // 상태가 서버 값과 같아지면 대기 목록에서 뺀다.
        if (pendingStatus.isNotEmpty()) {
            pendingStatus = pendingStatus.filter { (id, st) -> incoming.find { it.id == id }?.planStatus != st }
        }
        val shown = if (pendingStatus.isEmpty()) incoming else incoming.map { b ->
            pendingStatus[b.id]?.let { b.copy(planStatus = it) } ?: b
        }
        // 표에서 고친 칸·만든 기록을 바로(2026-11-17). 숨긴(지우는 중) id는 다시 넣지 않는다.
        if (pendingNew.isNotEmpty()) {
            pendingNew = pendingNew.filterKeys { id -> id !in hidden && incoming.none { it.id == id } }
        }
        // 서버에서 그 기록의 수정 시각이 바뀌면 뺀다. 아직 서버에 없는(막 만든) 기록 것은 남긴다.
        if (pendingWire.isNotEmpty()) pendingWire = pendingWire.filter { (id, p) ->
            val now = incoming.find { it.id == id }
            if (now == null) id in pendingNew else now.updatedAt == p.second
        }
        if (pendingTime.isNotEmpty()) pendingTime = pendingTime.filter { (id, at) -> incoming.find { it.id == id }?.createdAt != at }
        if (pendingEnd.isNotEmpty()) pendingEnd = pendingEnd.filter { (id, e) -> incoming.find { it.id == id }?.let { (it.endAt ?: -1L) != e } ?: true }
        if (pendingTitle.isNotEmpty()) pendingTitle = pendingTitle.filter { (id, t) -> incoming.find { it.id == id }?.title.let { it == null && id in pendingNew || (it != null && it != t) } }
        val withWire: (GraphBlock) -> GraphBlock = { b00 ->
            val b0 = pendingTitle[b00.id]?.let { b00.copy(title = it) } ?: b00
            val b1 = pendingTime[b0.id]?.let { b0.copy(createdAt = it) } ?: b0
            val b = pendingEnd[b1.id]?.let { b1.copy(endAt = it.takeIf { e -> e >= 0 }) } ?: b1
            pendingWire[b.id]?.let { com.arch.sns.core.domain.graph.GraphWire.withWire(b, it.first) } ?: b
        }
        val edited = if (pendingWire.isEmpty() && pendingTime.isEmpty() && pendingEnd.isEmpty() && pendingTitle.isEmpty()) shown else shown.map(withWire)
        // 다른 화면에서 막 만든 기록(서버에 닿기 전). 서버에서 들어오면 뺀다.
        val outside = ServerTasks.optimistic.value
        if (outside.isNotEmpty()) {
            ServerTasks.drop(outside.keys.filter { id -> incoming.any { it.id == id } || id in hidden })
        }
        val early = outside.values.filter { b ->
            b.id !in hidden && incoming.none { it.id == b.id } && b.id !in pendingNew
        }
        val withNew0 = if (pendingNew.isEmpty()) edited else edited + pendingNew.values.map(withWire)
        val withNew = if (early.isEmpty()) withNew0 else withNew0 + early
        // 예시 `@국내여행 서울` 대표 사진(assets, 2026-11-18).
        val withPhoto = withNew.map(SamplePhotoFix::withPhoto)
        val blocks = if (hidden.isEmpty()) withPhoto else withPhoto.filter { it.id !in hidden }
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

    /**
     * 하위까지 지우기(2026-11-16, 2026-11-17 여러 회차).
     * [ids]는 고른 회차(같은 기록 여러 개일 수 있음). 각각 deleteGroup(subtree).
     */
    fun deleteTree(ids: List<String>) {
        val s0 = _state.value
        val roots = ids.mapNotNull { s0.graph.byId[it] }.ifEmpty { return }
        val list = roots.flatMap { com.arch.sns.core.domain.graph.RecordPath.subtree(s0.graph, it) }
            .distinctBy { it.id }
        val rootIds = roots.map { it.id }
        _state.update { it.copy(confirmDelete = null, deleteNote = DeleteNote(DeleteNote.Step.Running, "기록 ${list.size}개를 지우는 중")) }
        hide(list.map { it.id })
        viewModelScope.launch {
            var err: String? = null
            for (id in rootIds) {
                val sub = s0.graph.byId[id]?.let { com.arch.sns.core.domain.graph.RecordPath.subtree(s0.graph, it) } ?: continue
                when (val r = repo.deleteGroup(id, sub.map { it.id }, subtree = true)) {
                    is GraphWriteResult.Ok -> Unit
                    is GraphWriteResult.Err -> { err = r.message(); break }
                }
            }
            if (err == null) {
                _state.update { it.copy(focus = null, history = emptyList(), sheet = null, edit = null, deleteNote = DeleteNote(DeleteNote.Step.Done, "기록 ${list.size}개를 지웠어요")) }
            } else {
                unhide(list.map { it.id })
                _state.update { it.copy(deleteNote = DeleteNote(DeleteNote.Step.Failed, "다 지우지 못했어요: $err. 다시 지우면 남은 것만 지워요")) }
            }
        }
    }

    /** 통계 페이지 열기·닫기(2026-11-11). */
    fun openStats(id: String, scope: com.arch.sns.core.domain.graph.StatsScope) = _state.update { it.copy(stats = id to scope, sheet = null) }
    fun closeStats() = _state.update { it.copy(stats = null) }

    /** 통계 줄 숨기기·보이기(2026-11-20): 분류와 항목 이름으로 계정에 저장. 화면에는 바로 반영하고 저장은 뒤에서. */
    fun hideStatLine(keyword: String, key: String) = editStatsPrefs { it.hideLine(keyword, key) }
    fun showStatLine(keyword: String, key: String) = editStatsPrefs { it.showLine(keyword, key) }
    private fun editStatsPrefs(f: (com.arch.sns.core.domain.graph.stats.StatsPrefs) -> com.arch.sns.core.domain.graph.stats.StatsPrefs) {
        val next = f(_state.value.statsPrefs)
        _state.update { it.copy(statsPrefs = next) }
        viewModelScope.launch { runCatching { repo.saveStatsPrefs(next) } }
    }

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

    fun askDelete(id: String) {
        cinemaReturnAt = null
        _state.update { s ->
            val b = s.graph.byId[id]
            if (b != null && !s.canEdit(b)) s.copy(toast = "편집 권한이 없어요") else s.copy(confirmDelete = id)
        }
    }
    fun cancelDelete() = _state.update { it.copy(confirmDelete = null) }

    /**
     * 블록 지우기(2026-11-17: 고른 회차들). 하위는 상위 없이 남고 링크는 글자만.
     * [ids]가 비면 확인 창에 연 회차 하나.
     */
    fun deleteBlock(ids: List<String> = emptyList()) {
        val fallback = _state.value.confirmDelete
        val list = ids.ifEmpty { listOfNotNull(fallback) }
        if (list.isEmpty()) return
        _state.update { it.copy(confirmDelete = null) }
        hide(list)
        val msg = if (list.size == 1) "기록을 지우는 중" else "기록 ${list.size}개를 지우는 중"
        _state.update { it.copy(deleteNote = DeleteNote(DeleteNote.Step.Running, msg)) }
        viewModelScope.launch {
            var err: String? = null
            var done = 0
            for (id in list) {
                when (val r = repo.delete(id)) {
                    is GraphWriteResult.Ok -> done++
                    is GraphWriteResult.Err -> { err = r.message(); break }
                }
            }
            if (err == null) {
                val ok = if (done == 1) "기록을 지웠어요" else "기록 ${done}개를 지웠어요"
                _state.update { it.copy(focus = null, history = emptyList(), sheet = null, edit = null, hideOthers = false, deleteNote = DeleteNote(DeleteNote.Step.Done, ok)) }
            } else {
                unhide(list)
                _state.update { it.copy(deleteNote = DeleteNote(DeleteNote.Step.Failed, "지우지 못했어요: $err")) }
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

    /** 표의 추가 줄(2026-11-17): 타이틀과 적은 항목으로 바로 만든다. 화면은 옮기지 않는다. 같은 이름이 있으면 같은 기록으로 추가. */
    /** 만든 기록 id(못 만들면 null). 만드는 중인 기록을 고치면 다 만든 뒤에 보낸다([creating]). */
    fun quickAdd(parentId: String?, keyword: String, title: String, extra: List<Map<String, Any?>>): String? {
        val t = title.trim()
        if (t.isEmpty() || keyword.isBlank()) return null
        val s = _state.value
        val parent = parentId?.let { s.graph.byId[it] }
        val id = repo.newBlockId()
        if (parent != null && com.arch.sns.core.domain.graph.GraphDepth.tooDeep(s.graph, id, parent.id)) {
            showToast("더 아래로는 만들 수 없어요(${com.arch.sns.core.domain.graph.GraphDepth.MAX}단계까지)"); return null
        }
        val fields = listOfNotNull(parent?.let { com.arch.sns.core.domain.graph.GraphWire.parentField(it.keyword, it) }) + extra
        // 표에 적은 자리(맨 아래) 그대로 두도록 하위 줄 차례 맨 끝에 붙인다(2026-11-17).
        // 차례가 없으면 최근 고친 순이라 새 기록이 맨 위로 튀어 오른다.
        val orderKey = parent?.id ?: com.arch.sns.core.domain.graph.RecordPath.ROOT_ORDER
        val shown = s.childOrders[orderKey].orEmpty().let { order ->
            if (parent != null) com.arch.sns.core.domain.graph.RecordPath.children(s.graph, parent, order)
            else com.arch.sns.core.domain.graph.RecordPath.roots(s.graph, order)
        }.map { it.key }
        val keys = shown.filter { it != id } + id
        _state.update { it.copy(childOrders = it.childOrders + (orderKey to keys)) }
        viewModelScope.launch { repo.setChildOrder(orderKey, keys) }
        // 서버보다 먼저 표에 넣는다(2026-11-17).
        val now = System.currentTimeMillis()
        pendingNew = pendingNew + (id to com.arch.sns.core.domain.graph.GraphWire.block(
            id, mapOf("fields" to fields, "keyword" to keyword.trim(), "title" to t, "ownerId" to s.myUid), now, now, mine = true,
        ))
        onBlocks(lastBlocks)
        creating[id] = viewModelScope.launch {
            val r = repo.create(id, keyword.trim(), t, fields, asRecord = true)
            if (r is GraphWriteResult.Err) {
                pendingNew = pendingNew - id
                onBlocks(lastBlocks)
                showToast(r.message())
            }
            creating.remove(id)
        }
        return id
    }

    /** 기록 복사(2026-11-24): 분류·타이틀·항목·링크·사진·요약·상태. 하위는 안 넣음. */
    fun copyRecord(blockId: String) {
        val b = _state.value.graph.byId[blockId] ?: return
        _state.update { it.copy(clipboard = RecordClip.of(b), toast = "기록을 복사했어요") }
    }

    /**
     * 복사한 기록을 [parentId] 아래에 붙인다(null이면 맨 위).
     * 같은 분류·타이틀이면 같은 기록으로 추가(`asRecord`). 언제는 지금.
     */
    fun pasteRecord(parentId: String?) = pasteRecordAt(parentId, null)

    /** 붙여넣기(2026-11-30): [at]이 있으면 그 때로(타임라인 날짜 옆 +), 없으면 지금. */
    fun pasteRecordAt(parentId: String?, at: Long?) {
        val clip = _state.value.clipboard ?: run { showToast("복사한 기록이 없어요"); return }
        val s = _state.value
        val parent = parentId?.let { s.graph.byId[it] }
        if (parent != null && !s.canAddUnder(parent)) {
            showToast("하위를 추가할 수 없어요"); return
        }
        val id = repo.newBlockId()
        if (parent != null && com.arch.sns.core.domain.graph.GraphDepth.tooDeep(s.graph, id, parent.id)) {
            showToast("더 아래로는 만들 수 없어요(${com.arch.sns.core.domain.graph.GraphDepth.MAX}단계까지)"); return
        }
        val fields = listOfNotNull(parent?.let { com.arch.sns.core.domain.graph.GraphWire.parentField(it.keyword, it) }) + clip.fields
        val orderKey = parent?.id ?: com.arch.sns.core.domain.graph.RecordPath.ROOT_ORDER
        val shown = s.childOrders[orderKey].orEmpty().let { order ->
            if (parent != null) com.arch.sns.core.domain.graph.RecordPath.children(s.graph, parent, order)
            else com.arch.sns.core.domain.graph.RecordPath.roots(s.graph, order)
        }.map { it.key }
        val keys = shown.filter { it != id } + id
        _state.update { it.copy(childOrders = it.childOrders + (orderKey to keys)) }
        viewModelScope.launch { repo.setChildOrder(orderKey, keys) }
        val now = at ?: System.currentTimeMillis()
        val data = mutableMapOf<String, Any?>(
            "fields" to fields,
            "keyword" to clip.keyword,
            "title" to clip.title,
            "ownerId" to s.myUid,
            "photos" to clip.photos,
        )
        clip.planStatus?.let { data["planStatus"] = it.wire }
        clip.subtitle?.let { data["subtitle"] = it }
        clip.body?.let { data["body"] = it }
        pendingNew = pendingNew + (id to com.arch.sns.core.domain.graph.GraphWire.block(id, data, now, now, mine = true))
        onBlocks(lastBlocks)
        creating[id] = viewModelScope.launch {
            val r = repo.createRecord(
                id, clip.keyword, clip.title, fields, asRecord = true, photos = clip.photos,
                recordedAt = now, planStatus = clip.planStatus, subtitle = clip.subtitle,
            )
            if (r is GraphWriteResult.Err) {
                pendingNew = pendingNew - id
                onBlocks(lastBlocks)
                showToast(r.message())
            } else {
                // 본문은 만든 뒤 따로(2026-11-30).
                val bodyErr = clip.body?.let { b -> repo.setBody(id, b) as? GraphWriteResult.Err }
                // 붙인 뒤 대개 조금 고치므로 3초 동안 `편집`을 띄운다(2026-11-30).
                if (bodyErr != null) showToast(bodyErr.message())
                else _state.update { it.copy(pastedId = id, toast = null) }
            }
            creating.remove(id)
        }
    }

    /** 표에서 만드는 중인 기록(2026-11-17): 고친 값은 다 만든 뒤에 보낸다. */
    private val creating = mutableMapOf<String, kotlinx.coroutines.Job>()

    /**
     * 표의 새 줄을 칸마다 보낼 때(2026-11-17): 이미 만든 기록의 타이틀과 칸 목록을 고친다.
     * 칸은 바로 보이고, 타이틀이 바뀌면 이 기록만 이름을 바꾼다.
     */
    fun saveDraft(blockId: String, title: String, wire: List<Map<String, Any?>>) {
        val b = _state.value.graph.byId[blockId] ?: return
        val t = title.trim()
        if (t.isEmpty()) return
        val since = pendingWire[blockId]?.second ?: (lastBlocks.find { it.id == blockId }?.updatedAt ?: b.updatedAt)
        pendingWire = pendingWire + (blockId to (wire to since))
        // 아직 서버에 없는 기록이면 만들 내용 자체를 고쳐 둔다(제목도).
        pendingNew[blockId]?.let { nb -> pendingNew = pendingNew + (blockId to nb.copy(title = t)) }
        onBlocks(lastBlocks)
        viewModelScope.launch {
            creating[blockId]?.join()
            var r = repo.republish(blockId, b.title, wire)
            if (r is GraphWriteResult.Ok && t != b.title) r = repo.rename(blockId, b.keyword, t, all = false)
            if (r is GraphWriteResult.Err) {
                pendingWire = pendingWire - blockId
                onBlocks(lastBlocks)
                showToast("고치지 못했어요: ${r.message()}")
            }
        }
    }

    /** 표에서 칸 하나를 고쳐 저장(2026-11-17). 타이틀은 그대로, 칸 목록만 바꿔 다시 발행. */
    fun saveCell(blockId: String, wire: List<Map<String, Any?>>) {
        val b = _state.value.graph.byId[blockId] ?: return
        if (!_state.value.canEdit(b)) { showToast("편집 권한이 없어요"); return }
        // 서버보다 먼저 표에 보인다(2026-11-17). 서버의 수정 시각이 바뀌면 서버 값으로.
        val since = pendingWire[blockId]?.second ?: (lastBlocks.find { it.id == blockId }?.updatedAt ?: b.updatedAt)
        pendingWire = pendingWire + (blockId to (wire to since))
        onBlocks(lastBlocks)
        viewModelScope.launch {
            creating[blockId]?.join()
            val r = repo.republish(blockId, b.title, wire)
            if (r is GraphWriteResult.Err) {
                pendingWire = pendingWire - blockId
                onBlocks(lastBlocks)
                showToast("고치지 못했어요: ${r.message()}")
            }
        }
    }

    fun toggleOmni() = _state.update { it.copy(omniHidden = !it.omniHidden) }
    fun setOmniHidden(hidden: Boolean) = _state.update { it.copy(omniHidden = hidden) }

    /** 꾹 메뉴가 검색창을 숨겼나(2026-11-19). 원래 숨겨져 있었으면 false라 닫을 때 다시 열지 않는다. */
    private var menuHidOmni = false

    /** 꾹 메뉴(가운데 원자 옆 버튼·하위 줄 버튼)가 열리면 검색창을 숨기고, 닫히면 원래대로. */
    fun menuOpen(open: Boolean) {
        if (open) {
            if (!_state.value.omniHidden) { menuHidOmni = true; setOmniHidden(true) }
        } else if (menuHidOmni) {
            menuHidOmni = false
            setOmniHidden(false)
        }
    }
    /** 표로 켤 때 검색은 기본 숨김. 끄면 다시 보임. 숨기기 동작 자체는 표·궤도 모두(2026-11-17). */
    /** 전환 버튼(2026-11-17): 궤도 → 표 → 타임라인 → 궤도. 표·타임라인으로 켤 때 검색은 기본 숨김, 궤도로 돌아오면 보임. */
    /** 보기 드롭박스(2026-11-18): 고른 보기로 바로. 궤도가 아니면 검색은 기본 숨김. 뒤로 가기로 직전 보기 복원(2026-11-19). */
    internal fun setPathView(mode: PathMode, record: Boolean = true) = path.setView(mode, record = record)
    fun openTimelineAt(epochDay: Long) = path.openTimelineAt(epochDay)
    fun clearTimelineFocus() = path.clearTimelineFocus()

    fun setPathTableFull(on: Boolean) = path.setTableFull(on)
    fun setTimelineNewestFirst(on: Boolean) = path.setTimelineNewestFirst(on)
    private var cinemaHeartsJob: kotlinx.coroutines.Job? = null

    /** 시네마 `기록 보기`(2026-12-01): 시네마를 닫고 그 기록 상세. 상세를 닫으면 [at] 장면에서 멈춘 채 다시 연다. */
    fun openCinemaRecord(id: String, at: Int) {
        closeCinema()
        cinemaReturnAt = at
        openSheet(id, page = true)
    }
    private var cinemaReturnAt: Int? = null

    fun openCinema(startAt: Int = 0) {
        _state.update { it.copy(cinemaStart = startAt) }
        val s = _state.value
        val within = s.pathInstBlock
        val frames = com.arch.sns.core.domain.graph.RecordCinema.playlist(s.graph, within)
        if (frames.isEmpty()) {
            showToast("사진이 있는 기록이 없어요")
            return
        }
        path.openCinema()
        startCinemaHearts(frames, within)
    }

    fun closeCinema() {
        cinemaHeartsJob?.cancel()
        cinemaHeartsJob = null
        path.closeCinema()
        _state.update { it.copy(cinemaShareRoot = null, cinemaHearts = emptyMap()) }
    }

    /** 시네마 하트·초대 묶음: 프레임이 같은 shareId면 그 루트, 없으면 가운데 기록의 맨 위(초대 시작용). */
    private fun startCinemaHearts(frames: List<com.arch.sns.core.domain.graph.RecordCinema.Frame>, within: GraphBlock?) {
        cinemaHeartsJob?.cancel()
        val s = _state.value
        val shared = com.arch.sns.core.domain.graph.CinemaHearts.shareRootOf(s.graph, frames)
        val inviteRoot = shared ?: within?.let { b ->
            val head = s.graph.ancestors(b).lastOrNull() ?: b
            head.id.takeIf { head.mine || head.ownerId == s.myUid || head.ownerId.isEmpty() }
        }
        _state.update { it.copy(cinemaShareRoot = inviteRoot, cinemaHearts = emptyMap()) }
        if (shared == null) return
        cinemaHeartsJob = viewModelScope.launch {
            repo.observeCinemaHearts(shared).collect { hearts ->
                _state.update { it.copy(cinemaHearts = hearts) }
            }
        }
    }

    fun toggleCinemaHeart(photo: String) {
        val s = _state.value
        val root = com.arch.sns.core.domain.graph.CinemaHearts.shareRootOf(
            s.graph,
            com.arch.sns.core.domain.graph.RecordCinema.playlist(s.graph, s.pathInstBlock),
        ) ?: run {
            showToast("공유 멤버만 하트를 보낼 수 있어요"); return
        }
        if (s.shares[root]?.roleOf(s.myUid) == null) {
            showToast("공유 멤버만 하트를 보낼 수 있어요"); return
        }
        viewModelScope.launch {
            when (val r = repo.toggleCinemaHeart(root, photo)) {
                is GraphWriteResult.Err -> showToast(r.message())
                else -> Unit
            }
        }
    }

    /** 시네마에서 멤버 초대(공유 시트). */
    fun inviteCinemaShare() {
        val root = _state.value.cinemaShareRoot ?: run {
            showToast("초대할 묶음이 없어요")
            return
        }
        // 시네마는 앱 위 따로 뜬 창이라 공유 시트가 그 밑에 가려진다(2026-11-24). 닫고 연다.
        closeCinema()
        openShare(root)
    }

    /** 스킨 고르기(2026-11-23). 계정에 저장. 다이어리면 기본 보기(지금은 달력)로 맞출 수 있음. */
    fun setUiSkin(id: com.arch.sns.core.domain.graph.UiSkinId, openHome: Boolean = true) {
        val next = com.arch.sns.core.domain.graph.UiSkin.of(id)
        _state.update { it.copy(uiSkin = next) }
        viewModelScope.launch { runCatching { repo.saveUiSkin(id) } }
        if (openHome) {
            val mode = when (next.homeView) {
                com.arch.sns.core.domain.graph.SkinHomeView.Orbit -> PathMode.Orbit
                com.arch.sns.core.domain.graph.SkinHomeView.Timeline -> PathMode.Timeline
                com.arch.sns.core.domain.graph.SkinHomeView.Calendar,
                com.arch.sns.core.domain.graph.SkinHomeView.Weekly,
                -> PathMode.Calendar
            }
            path.setView(mode)
        }
    }

    fun openShop(on: Boolean = true) = _state.update { it.copy(shopOpen = on) }

    fun openShopReview(on: Boolean = true) = _state.update { it.copy(shopReviewOpen = on) }

    fun claimShopItem(id: String) {
        viewModelScope.launch {
            runCatching { repo.claimShopItem(id) }
            _state.update { s ->
                val index = com.arch.sns.core.domain.graph.ShopIndex.merge(s.shopListings)
                val next = s.uiShop.withClaim(id, index) ?: return@update s
                s.copy(uiShop = next)
            }
        }
    }

    fun applyShopSlot(id: String) {
        val index = com.arch.sns.core.domain.graph.ShopIndex.merge(_state.value.shopListings)
        val item = index.byId(id) ?: return
        if (item.slot == com.arch.sns.core.domain.graph.ShopSlot.Skin) {
            // 스킨은 보유 + ui.skin.
            claimShopItem(id)
            val skinId = com.arch.sns.core.domain.graph.UiSkinId.fromWire(id)
            setUiSkin(skinId)
            return
        }
        viewModelScope.launch {
            runCatching { repo.applyShopSlot(id) }
            _state.update { s ->
                val idx = com.arch.sns.core.domain.graph.ShopIndex.merge(s.shopListings)
                val next = s.uiShop.withApply(id, idx) ?: return@update s
                s.copy(uiShop = next)
            }
        }
    }

    fun submitShopToken(
        kind: com.arch.sns.core.domain.graph.ShopTokenKind,
        title: String,
        localPreview: String,
        priceWon: Int,
        attestOk: Boolean,
    ) {
        viewModelScope.launch {
            val path = runCatching { repo.uploadShopPreview(localPreview) }.getOrNull()
            if (path.isNullOrBlank()) {
                showToast("이미지를 올리지 못했어요")
                return@launch
            }
            val r = repo.submitShopToken(kind, title, path, priceWon, attestOk)
            r.onSuccess { showToast("신청했어요. 승인 후 샵에 올라가요") }
                .onFailure { e ->
                    showToast(
                        when (e.message) {
                            "attest_required" -> "저작권 확인에 체크해 주세요"
                            "title_bad" -> "제목을 20자 이내로 적어 주세요"
                            "preview_missing" -> "이미지를 골라 주세요"
                            else -> "신청하지 못했어요"
                        },
                    )
                }
        }
    }

    /** 링크로 공개 켜기·끄기(2026-12-01). 바뀐 값은 블록 구독으로 들어온다. */
    fun setPublicLink(blockId: String, on: Boolean, children: Boolean) {
        viewModelScope.launch {
            when (val r = repo.setPublicLink(blockId, on, children)) {
                is com.arch.sns.core.domain.graph.GraphWriteResult.Ok -> showToast(if (on) "링크로 공개했어요" else "공개를 껐어요")
                is com.arch.sns.core.domain.graph.GraphWriteResult.Err ->
                    showToast(if (r.reason == "unsupported") "이 모드에서는 공개할 수 없어요" else "공개를 바꾸지 못했어요")
            }
        }
    }

    /** 남의 기록 신고(2026-11-30). */
    fun reportRecord(blockId: String, reason: String, note: String?) {
        val b = _state.value.graph.byId[blockId] ?: return
        viewModelScope.launch {
            repo.reportRecord(blockId, b.ownerId, reason, note)
                .onSuccess { showToast("신고했어요. 확인 뒤 처리할게요") }
                .onFailure { e -> showToast(if (e.message == "already_reported") "이미 신고한 기록이에요" else "신고하지 못했어요") }
        }
    }

    fun reportShopListing(listingId: String, reason: String = "copyright") {
        viewModelScope.launch {
            val r = repo.reportShopListing(listingId, reason, null)
            r.onSuccess { showToast("신고했어요") }
                .onFailure { showToast("신고하지 못했어요") }
        }
    }

    fun reviewShopSubmission(id: String, approve: Boolean, rejectReason: String? = null) {
        viewModelScope.launch {
            val r = repo.reviewShopSubmission(id, approve, rejectReason)
            r.onSuccess { showToast(if (approve) "승인했어요" else "거절했어요") }
                .onFailure { showToast("검토하지 못했어요") }
        }
    }

    fun togglePathTable() {
        val s = _state.value
        val mode = when {
            s.pathTable -> PathMode.Timeline
            s.pathTimeline -> PathMode.Orbit
            s.pathCalendar -> PathMode.Orbit
            else -> PathMode.Table
        }
        path.setView(mode)
    }

    /** 기억해 둔 전체 화면 여부를 되살린다(2026-11-17). 이미 화면이 살아 있으면(탭을 오갔을 때) 그대로. */
    private var immersiveRestored = false
    fun restoreImmersive(on: Boolean) {
        if (immersiveRestored) return
        immersiveRestored = true
        _state.update { it.copy(universeImmersive = on) }
    }

    fun toggleImmersive() = setImmersive(!_state.value.immersive)

    /** 앱 상단 바 숨김/보이기(2026-11-20). 표 전체보기로 가려진 경우는 [universeImmersive]만 바꿔도 바가 안 나올 수 있음. */
    fun setImmersive(on: Boolean) = _state.update {
        if (it.focus != null) it.copy(atomImmersive = on)
        else it.copy(universeImmersive = on)
    }
    fun toggleHide() = _state.update { it.copy(hideOthers = !it.hideOthers, toast = if (it.hideOthers) "연관 기록 켜짐" else "연관 기록 꺼짐") }

    // ---- 원자 길 찾기 → GraphPathSession ----
    fun go(id: String) { cinemaReturnAt = null; path.go(id) }
    fun pathHome() = path.pathHome()
    /** crumbs·집: 트리 점프(지금 자리를 스택에 안 남김). */
    fun jump(id: String) { cinemaReturnAt = null; path.jump(id) }
    fun pathUp() = path.pathUp()
    fun moveChild(parentKey: String, list: List<com.arch.sns.core.domain.graph.RecordPath.Group>, from: Int, to: Int) =
        path.moveChild(parentKey, list, from, to)

    /**
     * 궤도에서 다른 원자 위로 놓아 **하위로 넣기**(2026-11-23). [child] 묶음의 회차 모두 [under] 아래로.
     * 순환·단계 한도면 막고, 서버보다 먼저 보이게 한다.
     */
    fun nestUnder(child: com.arch.sns.core.domain.graph.RecordPath.Group, under: com.arch.sns.core.domain.graph.RecordPath.Group) {
        val s = _state.value
        val parent = under.latest
        val targets = child.instances
        if (targets.isEmpty() || targets.any { it.id == parent.id }) return
        if (targets.any { !s.canEdit(it) }) { showToast("편집 권한이 없어요"); return }
        if (s.graph.ancestors(parent).any { a -> targets.any { it.id == a.id } }) {
            showToast("상위 기록이 이 기록의 하위예요"); return
        }
        for (t in targets) {
            if (com.arch.sns.core.domain.graph.GraphDepth.tooDeep(s.graph, t.id, parent.id)) {
                val max = com.arch.sns.core.domain.graph.GraphDepth.MAX
                val withKids = com.arch.sns.core.domain.graph.GraphDepth.heightOf(s.graph, t.id) > 1
                showToast(if (withKids) "하위 기록까지 옮기면 ${max}단계를 넘어요" else "더 아래로는 만들 수 없어요(${max}단계까지)")
                return
            }
        }
        val wires = targets.associate { it.id to com.arch.sns.core.domain.graph.GraphWire.withParent(it, parent) }
        for ((id, wire) in wires) {
            val b = s.graph.byId[id] ?: continue
            val since = pendingWire[id]?.second ?: (lastBlocks.find { it.id == id }?.updatedAt ?: b.updatedAt)
            pendingWire = pendingWire + (id to (wire to since))
        }
        val orderKey = parent.id
        val keys = (s.childOrders[orderKey].orEmpty().filter { it != child.key } + child.key)
        _state.update { it.copy(childOrders = it.childOrders + (orderKey to keys)) }
        onBlocks(lastBlocks)
        viewModelScope.launch {
            repo.setChildOrder(orderKey, keys)
            for ((id, wire) in wires) {
                val b = s.graph.byId[id] ?: continue
                when (val r = repo.republish(id, b.title, wire)) {
                    is GraphWriteResult.Err -> {
                        pendingWire = pendingWire - wires.keys
                        onBlocks(lastBlocks)
                        showToast(r.message())
                        return@launch
                    }
                    else -> Unit
                }
            }
            showToast("${com.arch.sns.core.domain.graph.stats.PathStats.josa(child.latest.title, "을", "를")} ${parent.title} 아래로 넣었어요")
        }
    }
    fun pickInstance(id: String) = path.pickInstance(id)
    fun pickTableAll() = path.pickTableAll()
    fun pathSearch(text: String) = path.pathSearch(text)
    fun pathSearchEverywhere() = path.pathSearchEverywhere()
    fun pathBack(): Boolean {
        if (_state.value.pathCinema) {
            closeCinema()
            return true
        }
        return path.pathBack()
    }
    fun pathForward(): Boolean = path.pathForward()
    fun openMap() = path.openMap()
    fun focusToPath() = path.focusToPath()
    fun openSheet(id: String, page: Boolean? = null) = path.openSheet(id, page)
    fun closeSheet() {
        path.closeSheet()
        // 시네마 `기록 보기`로 연 상세를 닫으면 보던 장면으로 돌아간다(2026-12-01).
        // 같은 손짓에서 지우기·공유·이동이 이어지면 그쪽이 [cinemaReturnAt]을 비우므로 한 박자 뒤에 본다.
        if (cinemaReturnAt != null) viewModelScope.launch {
            kotlinx.coroutines.yield()
            val at = cinemaReturnAt ?: return@launch
            cinemaReturnAt = null
            if (_state.value.sheet == null && _state.value.edit == null) openCinema(startAt = at)
        }
    }
    fun setSheetPage(full: Boolean) = path.setSheetPage(full)
    fun locate(id: String) = path.locate(id)
    fun located() = path.located()
    fun toastShown() = _state.update { it.copy(toast = null) }
    fun pastedShown() = _state.update { it.copy(pastedId = null) }

    /** 붙여넣기 알림의 `편집`(2026-11-30): 그 기록을 전체 페이지로 편집. */
    fun editPasted() {
        val id = _state.value.pastedId ?: return
        _state.update { it.copy(pastedId = null) }
        startEdit(full = true, blockId = id)
    }

    // ── 자료형 추가·관리(2026-11-18, docs/spec/scope-fields.md) ──

    /** 꾹 설정 → 자료형 관리(목록) 먼저. 추가는 관리 화면의 +(2026-11-19). */
    fun openFields(id: String) {
        val b = _state.value.graph.byId[id] ?: return
        if (!_state.value.canEdit(b)) { showToast("편집 권한이 없어요"); return }
        _state.update { it.copy(fields = id, fieldsPage = true) }
    }

    fun setFieldsPage(page: Boolean) = _state.update { it.copy(fieldsPage = page) }

    fun closeFields() = _state.update { it.copy(fields = null, fieldsPage = false) }

    /** 칸 정의 하나를 기록 끝에 더한다. 이름 문제면 그 까닭(저장 안 함). */
    fun addField(blockId: String, def: Map<String, Any?>): String? {
        val b = _state.value.graph.byId[blockId] ?: return "기록을 찾지 못했어요"
        com.arch.sns.core.domain.graph.FieldDefs.nameProblem(b.wire, def["key"] as? String ?: "")?.let { return it }
        saveCell(blockId, b.wire + def)
        showToast("자료형을 추가했어요")
        return null
    }

    /**
     * 칸 고치기: [old] 칸을 [def]로(값은 남기고 빠진 옵션 값만 지움). 이름이 바뀌고 하위에서도 쓰면 자손 값 칸 이름도 함께.
     */
    fun editField(blockId: String, old: String, def: Map<String, Any?>): String? {
        val g = _state.value.graph
        val b = g.byId[blockId] ?: return "기록을 찾지 못했어요"
        val name = (def["key"] as? String).orEmpty()
        com.arch.sns.core.domain.graph.FieldDefs.nameProblem(b.wire, name, except = old)?.let { return it }
        val wire = b.wire.map { f -> if ((f["key"] as? String) == old) com.arch.sns.core.domain.graph.FieldDefs.editDef(f, def) else f }
        if (name != old) {
            val renamed = com.arch.sns.core.domain.graph.ScopeFields.renameAcross(g, b, old, name)
            renamed.forEach { (id, w) -> if (id != blockId) saveCell(id, w) }
        }
        saveCell(blockId, wire)
        return null
    }

    fun deleteField(blockId: String, key: String) {
        val b = _state.value.graph.byId[blockId] ?: return
        saveCell(blockId, b.wire.filterNot { (it["key"] as? String) == key })
        showToast("'$key' 칸을 지웠어요")
    }

    fun reorderField(blockId: String, key: String, to: Int) {
        val b = _state.value.graph.byId[blockId] ?: return
        val next = com.arch.sns.core.domain.graph.FieldDefs.reorder(b.wire, key, to)
        if (next != b.wire) saveCell(blockId, next)
    }

    /**
     * 칸 정의를 다른 기록으로 옮기거나([move]) 복사. 같은 이름이 있고 [overwrite]가 아니면 false(덮어쓸지 물어야 함).
     * 덮어쓰면 대상 칸의 값은 남기고 정의만 바꾼다. 옮기면 원래 기록에는 값만 남긴다(값이 없으면 칸을 뺀다).
     */
    fun sendField(fromId: String, toId: String, key: String, move: Boolean, overwrite: Boolean): Boolean {
        val g = _state.value.graph
        val from = g.byId[fromId] ?: return true
        val to = g.byId[toId] ?: return true
        if (!_state.value.canEdit(to)) { showToast("편집 권한이 없어요"); return true }
        val moving = from.wire.firstOrNull { (it["key"] as? String) == key } ?: return true
        val existing = to.wire.firstOrNull { (it["key"] as? String) == key }
        if (existing != null && !overwrite) return false
        val def = com.arch.sns.core.domain.graph.GraphWire.copyFieldDef(moving, key)
        val target = if (existing == null) to.wire + def
        else to.wire.map { f -> if ((f["key"] as? String) == key) com.arch.sns.core.domain.graph.FieldDefs.editDef(f, def) else f }
        saveCell(toId, target)
        if (move) {
            val v = moving["value"]
            val kept = v != null && !(v is List<*> && v.isEmpty())
            val kind = com.arch.sns.core.domain.graph.GraphWire.kindOf(moving)
            saveCell(fromId, from.wire.mapNotNull { f ->
                if ((f["key"] as? String) != key) f
                else if (kept) com.arch.sns.core.domain.graph.GraphWire.field(key, kind, v) else null
            })
        }
        showToast(if (move) "'$key' 칸을 ${to.title}(으)로 옮겼어요" else "'$key' 칸을 ${to.title}에 복사했어요")
        return true
    }

    // ---- 편집 → GraphEditSession ----
    fun startEdit(
        upFirst: Boolean = false,
        full: Boolean = false,
        row: Int? = null,
        part: String? = null,
        blockId: String? = null,
    ) = edit.startEdit(upFirst, full, row, part, blockId)
    fun startNew(parentId: String? = null) = edit.startNew(parentId)
    fun editKeyword(v: String) = edit.editKeyword(v)
    fun editTitle(v: String) = edit.editTitle(v)
    fun editKey(i: Int, v: String) = edit.editKey(i, v)
    fun editText(i: Int, v: String) = edit.editText(i, v)
    fun editRow(i: Int, v: EditRow) = edit.editRow(i, v)
    fun editKind(i: Int, kind: String) = edit.editKind(i, kind)
    fun setKeywordColor(keyword: String, index: Int) = edit.setKeywordColor(keyword, index)
    fun dismissAlert() = _state.update { it.copy(alert = null) }
    fun askTime(id: String) = edit.askTime(id)
    fun setPlanStatus(status: PlanStatus) = edit.setPlanStatus(status)
    fun setSubtitle(subtitle: String) = edit.setSubtitle(subtitle)
    fun setBody(body: String) = edit.setBody(body)
    fun cancelTime() = edit.cancelTime()
    /** 편집 저장을 기다리지 않고 닫을 때(2026-11-17): 고친 타이틀과 칸을 먼저 보인다. */
    private fun previewEdit(id: String, title: String, wire: List<Map<String, Any?>>) {
        val b = _state.value.graph.byId[id] ?: return
        val since = pendingWire[id]?.second ?: (lastBlocks.find { it.id == id }?.updatedAt ?: b.updatedAt)
        pendingWire = pendingWire + (id to (wire to since))
        if (title != b.title) pendingTitle = pendingTitle + (id to title)
        onBlocks(lastBlocks)
    }

    /** 표에서 타이틀 바꾸기(2026-11-17). [all]이면 같은 기록(다른 회차) 모두. 바로 보이고, 실패하면 되돌린다. */
    fun renameTitle(blockId: String, title: String, all: Boolean) {
        val s = _state.value
        val b = s.graph.byId[blockId] ?: return
        val t = title.trim()
        if (t.isEmpty() || t == b.title) return
        if (!s.canEdit(b)) { showToast("편집 권한이 없어요"); return }
        val ids = if (all) s.graph.sameRecords(b).map { it.id }.ifEmpty { listOf(blockId) } else listOf(blockId)
        pendingTitle = pendingTitle + ids.associateWith { t }
        onBlocks(lastBlocks)
        viewModelScope.launch {
            creating[blockId]?.join()
            val r = repo.rename(blockId, b.keyword, t, all = all)
            if (r is GraphWriteResult.Err) {
                pendingTitle = pendingTitle - ids.toSet()
                onBlocks(lastBlocks)
                showToast("이름을 바꾸지 못했어요: ${r.message()}")
            }
        }
    }

    /** 언제 바꾸기 창(2026-11-17): 바로 보이게. 끝은 그대로. */
    fun saveTime(id: String, at: Long) {
        _state.update { it.copy(editTime = null) }
        moveTime(id, at, toast = "기간을 바꿨어요")
    }

    /** 기간 창(2026-11-30): 시작과 끝(null이면 한때). */
    fun savePeriod(id: String, at: Long, end: Long?) {
        _state.update { it.copy(editTime = null) }
        movePeriod(id, at, end, touchEnd = true, toast = "기간을 바꿨어요")
    }

    /**
     * 언제를 바꾼다(2026-11-17, 타임라인·달력 끌기). 기간이면 끝도 같은 만큼 옮겨 길이를 지킨다(2026-11-30).
     * 서버보다 먼저 보이고, 실패하면 되돌린다.
     */
    fun moveTime(id: String, at: Long, toast: String? = null) {
        val b = _state.value.graph.byId[id] ?: return
        val end = b.endAt?.let { at + (it - b.createdAt) }
        movePeriod(id, at, end, touchEnd = b.endAt != null, toast = toast)
    }

    private fun movePeriod(id: String, at: Long, end: Long?, touchEnd: Boolean, toast: String?) {
        val b = _state.value.graph.byId[id] ?: return
        if (!_state.value.canEdit(b)) { showToast("편집 권한이 없어요"); return }
        if (!com.arch.sns.core.domain.graph.PlanWhen.ok(at)) { showToast("1년 뒤까지만 고를 수 있어요"); return }
        if (end != null && end < at) { showToast("끝이 시작보다 앞서요"); return }
        pendingTime = pendingTime + (id to at)
        if (touchEnd) pendingEnd = pendingEnd + (id to (end ?: -1L))
        onBlocks(lastBlocks)
        viewModelScope.launch {
            creating[id]?.join()
            val r = if (touchEnd) repo.setPeriod(id, at, end) else repo.setRecordedAt(id, at)
            when (r) {
                is GraphWriteResult.Ok -> if (toast != null) showToast(toast)
                is GraphWriteResult.Err -> {
                    pendingTime = pendingTime - id
                    pendingEnd = pendingEnd - id
                    onBlocks(lastBlocks)
                    _state.update { it.copy(alert = r.message()) }
                }
            }
        }
    }

    /** 하위 줄 상태 드롭: 화면을 바로 바꾸고, 서버가 실패하면 되돌린다(2026-11-17). */
    fun setPlanStatus(id: String, status: PlanStatus) {
        val b = _state.value.graph.byId[id] ?: return
        if (!_state.value.canEdit(b)) {
            _state.update { it.copy(toast = "편집 권한이 없어요") }
            return
        }
        if (PlanStatus.of(b) == status) return
        val prevPending = pendingStatus[id]
        val prevBlock = b.planStatus
        pendingStatus = pendingStatus + (id to status)
        onBlocks(lastBlocks)
        _state.update {
            it.copy(toast = when (status) {
                PlanStatus.Planned -> "예정으로 바꿨어요"
                PlanStatus.Held -> "보류로 바꿨어요"
                PlanStatus.Done -> "완료로 바꿨어요"
            })
        }
        viewModelScope.launch {
            when (val r = repo.setPlanStatus(id, status)) {
                is GraphWriteResult.Ok -> Unit
                is GraphWriteResult.Err -> {
                    pendingStatus = when {
                        prevPending != null -> pendingStatus + (id to prevPending)
                        prevBlock != null -> pendingStatus + (id to prevBlock)
                        else -> pendingStatus - id
                    }
                    onBlocks(lastBlocks)
                    _state.update { it.copy(alert = r.message()) }
                }
            }
        }
    }
    internal val form: RecordForm get() = edit.form
    fun focusRow(i: Int?, part: String? = null) = edit.focusRow(i, part)
    fun addRow(kind: String) = edit.addRow(kind)
    fun removeRow(i: Int) = edit.removeRow(i)
    fun pickTarget(i: Int, blockId: String) = edit.pickTarget(i, blockId)
    fun removeTarget(i: Int, blockId: String) = edit.removeTarget(i, blockId)
    fun setFull(full: Boolean) = edit.setFull(full)
    fun requestCloseEdit() = edit.requestCloseEdit()
    fun keepEditing() = edit.keepEditing()
    fun discardEdit() = edit.discardEdit()
    fun save() = edit.save()
    fun saveSame(all: Boolean) = edit.saveSame(all)
    fun cancelSame() = edit.cancelSame()
}
