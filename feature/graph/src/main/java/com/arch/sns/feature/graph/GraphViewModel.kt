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
) {
    val isLink: Boolean get() = kind == "block" || kind == "parent"
    val editable: Boolean get() = isLink || kind == "money" || isExtraKind(kind) || kind in GraphWire.editableKinds
}

data class EditDraft(
    val blockId: String,
    val isNew: Boolean,
    val keyword: String,
    val title: String,
    val rows: List<EditRow>,
    val active: Int? = null,
    val error: String? = null,
    val errorKey: String? = null,
    val saving: Boolean = false,
    val confirmDiscard: Boolean = false,
    val full: Boolean = false,
    /** 처음 모습(고쳤는지 보려고). */
    val initial: Pair<String, List<EditRow>>? = null,
) {
    val dirty: Boolean get() = initial == null || initial.first != title || initial.second != rows
}

data class GraphUiState(
    val loading: Boolean = true,
    val graph: ConnectionGraph = ConnectionGraph(emptyList()),
    val layout: GraphLayout = GraphLayout(ConnectionGraph(emptyList())),
    /** 원자 보기의 핵 블록 id. 새 블록이면 [EditDraft.blockId]. */
    val focus: String? = null,
    val history: List<String> = emptyList(),
    val search: SearchState? = null,
    val edit: EditDraft? = null,
    val sheet: String? = null,
    val rotating: Boolean = true,
    val hideOthers: Boolean = false,
    /** 전체 화면: 상단 바까지 가린다(2026-11-10). */
    val immersive: Boolean = false,
    /** 위치 보기로 이 블록 가까이 확대해 달라는 요청(화면이 처리하고 지운다). */
    val locate: String? = null,
    val toast: String? = null,
    /** 지울지 묻는 블록 id(2026-11-10). */
    val confirmDelete: String? = null,
    val error: String? = null,
    /** 방금 만든 블록(서버 목록에 들어오기 전까지 원자 보기에 쓴다). */
    val pending: GraphBlock? = null,
) {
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
        viewModelScope.launch {
            repo.observeMine()
                .catch { e -> _state.update { it.copy(loading = false, error = "기록을 불러오지 못했어요") } }
                .collect { blocks -> onBlocks(blocks) }
        }
    }

    /**
     * 은하는 화면을 열 때 계산한다(명세). 블록이 새로 생기거나 사라지면 배치를 다시 하고,
     * 칸이나 링크만 바뀌면 배치는 그대로 두고 내용만 바꾼다.
     */
    private fun onBlocks(blocks: List<GraphBlock>) {
        _state.update { s ->
            val graph = ConnectionGraph(blocks)
            val sameIds = !s.loading && s.layout.blocks.keys == blocks.map { it.id }.toSet()
            val layout = if (sameIds) s.layout else GraphLayout(graph)
            val pending = s.pending?.takeIf { p -> blocks.none { it.id == p.id } }
            s.copy(loading = false, graph = graph, layout = layout, pending = pending)
        }
    }

    fun open(id: String) = _state.update { s ->
        if (s.edit != null) return@update s
        val hist = if (s.focus != null && s.focus != id) s.history + s.focus else s.history
        s.copy(focus = id, history = hist, sheet = null)
    }

    fun back() = _state.update { s ->
        if (s.edit != null || s.history.isEmpty()) s else s.copy(focus = s.history.last(), history = s.history.dropLast(1))
    }

    fun askDelete(id: String) = _state.update { it.copy(confirmDelete = id) }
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

    fun toggleRotate() = _state.update { it.copy(rotating = !it.rotating, toast = if (it.rotating) "회전을 멈췄어요" else "다시 돌아요") }

    fun toggleImmersive() = _state.update { it.copy(immersive = !it.immersive) }
    fun toggleHide() = _state.update { it.copy(hideOthers = !it.hideOthers, toast = if (it.hideOthers) "다른 기록을 보여요" else "다른 기록을 숨겼어요") }

    fun openSheet(id: String) = _state.update { if (it.edit != null) it else it.copy(sheet = id) }
    fun closeSheet() = _state.update { it.copy(sheet = null) }

    fun locate(id: String) = _state.update { it.copy(locate = id, focus = null, history = emptyList(), sheet = null, search = null, hideOthers = false) }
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
    fun startEdit(upFirst: Boolean = false) = _state.update { s ->
        val id = s.focus ?: return@update s
        val b = s.graph.byId[id] ?: return@update s
        var rows = rowsOf(b)
        // 상위 자리는 늘 하나(새 기록과 같게, 2026-11-10). 비워 두면 저장하지 않는다.
        if (rows.none { it.kind == "parent" }) rows = listOf(EditRow("", "parent")) + rows
        val active = if (upFirst) rows.indexOfFirst { it.kind == "parent" } else null
        s.copy(sheet = null, edit = EditDraft(b.id, false, b.keyword, b.title, rows, active = active, initial = b.title to rows))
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
    fun focusRow(i: Int?) = updateEdit { it.copy(active = i) }
    fun addRow(kind: String) = updateEdit { d ->
        if (kind == "parent" && d.rows.any { it.kind == "parent" }) return@updateEdit d.copy(active = d.rows.indexOfFirst { it.kind == "parent" })
        val rows = if (kind == "parent") listOf(EditRow("", "parent")) + d.rows else d.rows + EditRow("", kind)
        d.copy(rows = rows, active = if (kind == "parent") 0 else rows.lastIndex)
    }
    fun removeRow(i: Int) = updateEdit { it.copy(rows = it.rows.filterIndexed { j, _ -> j != i }, active = null) }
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
        if (d.dirty && (!d.isNew || d.title.isNotBlank() || d.rows.any { it.kind != "parent" })) s.copy(edit = d.copy(confirmDiscard = true)) else discard(s)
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
            updateEdit { it.copy(error = "상위 기록은 후보에서 골라 주세요", errorKey = "^parent") }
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
        val problem = problemOf(d)
        if (problem != null) {
            updateEdit { it.copy(error = problem.second, errorKey = problem.first) }
            return
        }
        val fields = d.rows.mapNotNull { r -> wireOf(r, s.graph) }
        updateEdit { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val result = if (d.isNew) {
                repo.create(d.blockId, d.keyword.trim(), d.title.trim(), fields)
            } else {
                repo.republish(d.blockId, d.title.trim(), fields)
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
                    is GraphWriteResult.Err -> st.copy(edit = st.edit?.copy(saving = false, error = result.message(), errorKey = result.key))
                }
            }
        }
    }

    private fun updateEdit(f: (EditDraft) -> EditDraft) = _state.update { s -> s.edit?.let { s.copy(edit = f(it)) } ?: s }
    private fun updateRow(i: Int, f: (EditRow) -> EditRow) = updateEdit { d ->
        d.copy(rows = d.rows.mapIndexed { j, r -> if (j == i) f(r) else r }, error = null)
    }

    companion object {
        /** 이름 규칙(Names): 20자까지, 띄어쓰기와 @ # : / \\ [ ] ( ) = , 없음. 키워드는 글자로 시작, 키는 숫자로 시작해도 되지만 숫자만은 안 된다. */
        private val KEY_BAD = Regex("[\\s@#:/\\\\\\[\\]()=,]")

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

        /** 칸 이름과 오류 문장. 없으면 null. */
        fun problemOf(d: EditDraft): Pair<String?, String>? {
            if (d.isNew) {
                val k = d.keyword.trim()
                if (k.isEmpty()) return "@" to "@키워드 입력해주세요."
                if (!k.first().isLetter()) return "@" to "키워드는 글자로 시작해요"
                if (KEY_BAD.containsMatchIn(k)) return "@" to "키워드에는 띄어쓰기와 기호를 쓸 수 없어요"
                if (k.length > 20) return "@" to "키워드는 20자까지예요"
            }
            if (d.title.isBlank()) return "title" to "타이틀을 입력해주세요"
            if (d.title.trim().length > 40) return "title" to "타이틀은 40자까지예요"
            val keys = d.rows.map { it.key.trim() }
            d.rows.forEachIndexed { i, r ->
                val k = r.key.trim()
                if (k.isEmpty()) return k to "키 이름을 입력해주세요"
                if (k.all { it.isDigit() }) return k to "키 이름은 숫자만으로 쓸 수 없어요"
                if (k.length > 20) return k to "키 이름은 20자까지예요"
                if (KEY_BAD.containsMatchIn(k)) return k to "키 이름에는 띄어쓰기와 기호(@ # : / [ ] ( ) = ,)를 쓸 수 없어요"
                if (keys.indexOf(k) != i) return k to "같은 키 이름이 두 번 있어요"
                if ((r.kind == "number" || r.kind == "percent") && r.text.isNotBlank() && GraphWire.valueFromText(r.kind, r.text) == null) return k to "숫자를 적어 주세요"
                if (r.kind == "score" && r.text.isNotBlank()) {
                    val v = r.text.trim().toDoubleOrNull()
                    if (v == null || v < 0 || v > r.max) return k to "0~${r.max} 사이의 숫자를 적어 주세요"
                }
                if (r.kind == "table" && r.pairs.any { it.first.isBlank() && it.second.isNotBlank() }) return k to "표의 키를 적어 주세요"
                if (r.kind == "date" && r.text.isNotBlank() && GraphWire.dateFromText(r.text) == null) return k to "날짜를 2025/04/03처럼 적어 주세요"
                if (r.kind == "money" && r.text.isNotBlank() && GraphWire.moneyFromText(r.code, r.text) == null) {
                    return k to if (r.code == "KRW" || r.code == "JPY") "금액을 정수로 적어 주세요" else "금액을 소수 둘째 자리까지 적어 주세요"
                }
            }
            if (d.rows.count { it.kind == "parent" } > 1) return null to "상위 칸은 하나만 둘 수 있어요"
            return null
        }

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
                in GraphWire.editableKinds -> GraphWire.field(key, r.kind, if (r.text.isBlank()) null else GraphWire.valueFromText(r.kind, r.text))
                else -> r.original?.let { it + ("key" to key) }
            }
        }
    }
}
