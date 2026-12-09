package com.arch.sns.feature.graph

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.GraphWriteResult
import com.arch.sns.core.domain.graph.KeywordColors
import com.arch.sns.core.domain.graph.message
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewBlockState(
    val graph: ConnectionGraph = ConnectionGraph(emptyList()),
    val draft: EditDraft,
    /** 마지막으로 채운 양식(사용자가 칸을 고치지 않았으면 키워드를 바꿀 때 바꿔 끼운다). */
    val template: List<EditRow> = emptyList(),
    val created: String? = null,
    /** 키워드 추천 목록을 펼쳤는가(키워드 칸에 커서가 있을 때). */
    val keywordOpen: Boolean = false,
    /** 같은 종류·타이틀의 내 블록이 이미 있으면 그 블록 id(같은 기록으로 추가할지 묻는다, 2026-11-10). */
    val duplicateOf: String? = null,
    /** 새 종류에 고른 색(차례 번호). null이면 아직 안 골랐고 [suggestedColor]를 쓴다(2026-11-10). */
    val newColor: Int? = null,
    /** 색을 고른 뒤 종류 옆 점을 눌러 색 줄을 다시 펼쳤는가. */
    val colorOpen: Boolean = false,
    /** 서버 문제로 저장하지 못했을 때 띄우는 알림 글(칸 하나의 문제가 아닐 때, 2026-11-10). */
    val alert: String? = null,
    /** 타이틀 추천을 펼쳤는가(2026-11-15). */
    val titleOpen: Boolean = false,
    /** 추천에서 이미 있는 타이틀을 골랐는가(그러면 같은 기록으로 추가, 타이틀을 고치면 풀린다). */
    val titlePicked: Boolean = false,
    /** 자료형 바꾸기 확인(같은 기록으로 이어진 때, 2026-11-18). */
    val askRetypeKind: FormRetypeAsk? = null,
    /** 하위 기록 추가로 열었으면 상위를 고정한다(2026-11-16, 길 찾기 하위 줄에서 연 새 기록). */
    val parentFixed: Boolean = false,
    /** 언제(2026-11-16). null이면 지금(저장하는 때). 고르면 저장 뒤 setRecordedAt으로 적는다. */
    val recordedAt: Long? = null,
    /** 기간 끝(2026-11-30). null이면 한때. */
    val recordedEnd: Long? = null,
    /** 언제 바꾸기 창을 열었나. */
    val timeOpen: Boolean = false,
    /** 계획 상태(2026-11-16). 기본 완료. */
    val planStatus: com.arch.sns.core.domain.graph.PlanStatus = com.arch.sns.core.domain.graph.PlanStatus.Done,
    /** 요약(타이틀 아래 짧은 정보, 상태와 무관). */
    val subtitle: String = "",
    /** 본문(2026-11-30). */
    val body: String = "",
) {
    internal fun form() = RecordFormState(
        graph, draft, keywordOpen, isNewKeyword, keywordColorIndex, isNewKeyword && (newColor == null || colorOpen), titleOpen = titleOpen,
        parentLocked = titlePicked || parentFixed, parentNote = if (titlePicked) "같은 기록" else "하위 기록",
        askRetypeKind = askRetypeKind,
    )

    /** 내 기록에 아직 없는 종류인가(그러면 색을 고른다). */
    val isNewKeyword: Boolean get() = draft.keyword.isNotBlank() && graph.blocks.none { it.keyword == draft.keyword.trim() }

    /** 새 종류의 처음 색: 내 종류들이 가장 적게 쓰는 색. */
    val suggestedColor: Int get() = KeywordColors.suggest(graph.blocks.map { it.keyword }, GraphColors.assigned)

    /** 새 종류면 고른 색, 아니면 그 종류의 색. */
    val keywordColorIndex: Int get() = if (isNewKeyword) newColor ?: suggestedColor else KeywordColors.indexOf(draft.keyword.trim(), GraphColors.assigned)
}

/**
 * [sameAs]가 있으면 그 기록의 같은 기록 추가(2026-11-15, 입력줄 +): 분류·타이틀·상위를 채우고 상위는 고정,
 * 항목은 같은 구성에 값은 비우고 지난 값을 흐린 예시로, **기록 링크는 비움**(2026-11-17).
 * [title]이 있으면 타이틀을 미리 적는다(입력줄 "+ 새 기록 'ㅁㅁ' 추가하기").
 */
class NewBlockViewModel(private val repo: GraphRepository, private val parentId: String?, private val sameAs: String? = null, private val title: String? = null, private val keyword: String? = null, private val at: Long? = null) : ViewModel(), RecordForm {
    // 상위 칸은 늘 맨 위에 하나(2026-11-10). 비워 두면 저장하지 않는다.
    // [at]: 타임라인 날짜 옆 +에서(2026-11-17) 그 날짜·시각을 언제로. 앞날이면 상태는 예정.
    private val _state = MutableStateFlow(
        NewBlockState(
            draft = EditDraft(repo.newBlockId(), true, "", "", listOf(EditRow("", "parent"), placeSlot(), EditRow("", "text"))),
            recordedAt = at,
            planStatus = if (at != null && at > System.currentTimeMillis()) com.arch.sns.core.domain.graph.PlanStatus.Planned else com.arch.sns.core.domain.graph.PlanStatus.Done,
        ),
    )
    val state: StateFlow<NewBlockState> = _state.asStateFlow()
    private var parentApplied = false

    init {
        // 다른 앱에서 공유 받은 것(2026-11-18): 타이틀, 링크(URL 항목), 메모(텍스트 항목), 사진을 채운다. 분류는 이용자가 고른다.
        if (parentId == null && sameAs == null) IncomingShare.take()?.let { shared ->
            val p = com.arch.sns.core.domain.graph.SharedText.parse(shared.text, shared.subject)
            val rows = buildList {
                addAll(_state.value.draft.rows.filter { it.kind == "parent" || it.kind == "place" })
                p.url?.let { add(EditRow(com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(map { it.key }), "url", text = it)) }
                p.memo?.let { add(EditRow("메모", "text", text = it)) }
                if (p.url == null && p.memo == null) add(EditRow("", "text"))
            }
            _state.update { it.copy(draft = it.draft.copy(title = p.title, rows = rows)) }
            if (shared.images.isNotEmpty()) addPhotos(shared.images.take(3))
        }
        viewModelScope.launch { repo.observeKeywordColors().catch { }.collect { GraphColors.assigned = it } }
        viewModelScope.launch { repo.observeRecordColors().catch { }.collect { GraphColors.recordAssigned = it } }
        viewModelScope.launch {
            // 공유 묶음의 남의 기록도 상위로 고를 수 있게 함께 읽는다(2026-11-13, 권한은 서버가 확인).
            kotlinx.coroutines.flow.combine(
                repo.observeMine(),
                repo.observeShared().onStart { emit(emptyList()) }.catch { emit(emptyList()) },
            ) { mine, shared -> mine + shared.filter { b -> mine.none { it.id == b.id } } }.catch { }.collect { blocks ->
                _state.update { s ->
                    val graph = ConnectionGraph(blocks)
                    var next = s.copy(graph = graph)
                    // 하위 블록 추가: 상위 칸과, 이 블록의 하위들이 쓰는 키워드(없으면 부모의 키워드)를 미리 채운다.
                    val parent = parentId?.let { graph.byId[it] }
                    if (parent != null && !parentApplied) {
                        parentApplied = true
                        // 표 추가 줄(2026-11-17): keyword·title이 있으면 그대로, 없으면 하위가 쓰는 분류.
                        val kw = keyword?.trim()?.takeIf { it.isNotEmpty() }
                            ?: graph.children[parent.id]?.firstOrNull()?.keyword
                            ?: parent.keyword
                        next = withKeyword(next.copy(parentFixed = true, draft = next.draft.copy(rows = listOf(EditRow(parent.keyword, "parent", targets = listOf(parent.id)), placeSlot(), EditRow("", "text")))), kw)
                        if (!title.isNullOrBlank()) next = next.copy(draft = next.draft.copy(title = title.trim()))
                    }
                    val same = sameAs?.let { graph.byId[it] }
                    if (same != null && !parentApplied) {
                        parentApplied = true
                        next = sameRecordDraft(next, same)
                        if (!title.isNullOrBlank()) next = next.copy(draft = next.draft.copy(title = title.trim()))
                    }
                    if (sameAs == null && parentId == null && !title.isNullOrBlank() && !parentApplied) {
                        parentApplied = true
                        next = next.copy(draft = next.draft.copy(title = title.trim()))
                    }
                    // 분류만 채운 새 기록(`?keyword=`, 예전 바로 쓰기·호환).
                    if (sameAs == null && parentId == null && title.isNullOrBlank() && !keyword.isNullOrBlank() && !parentApplied) {
                        parentApplied = true
                        next = withKeyword(next, keyword.trim())
                    }
                    next
                }
            }
        }
    }

    /** 키워드 칸 아래로 펼치는 추천: 내 키워드 중 친 글자가 들어간 것(많이 쓴 순, 6개까지)과 블록 수. */
    override fun keywords(graph: ConnectionGraph, typed: String): List<Pair<String, Int>> {
        val q = ConnectionGraph.normalize(typed.removePrefix("@"))
        return graph.blocks.groupingBy { it.keyword }.eachCount().entries
            .filter { it.key.isNotBlank() && (q.isEmpty() || ConnectionGraph.normalize(it.key).contains(q)) }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { ConnectionGraph.normalize(it.key).startsWith(q) }.thenByDescending { it.value })
            .take(6)
            .map { it.key to it.value }
    }

    override fun setKeywordOpen(open: Boolean) = _state.update { it.copy(keywordOpen = open, titleOpen = false) } // 다른 칸에 커서가 가면 타이틀 추천도 닫는다
    override fun setTitleOpen(open: Boolean) = _state.update { it.copy(titleOpen = open, keywordOpen = if (open) false else it.keywordOpen) }
    // 같은 기록은 상위도 같아야 해서(2026-11-15) 그 기록의 상위를 상위 칸에 넣고 고정한다(상위가 없으면 비운다).
    override fun pickTitle(v: String, parentId: String?) = _state.update { s ->
        // 하위 기록 추가면 상위는 그대로(2026-11-16): 타이틀만 채운다.
        if (s.parentFixed) return@update s.copy(draft = s.draft.copy(title = v, error = null, errorKey = null), titleOpen = false)
        val t = parentId?.let { s.graph.byId[it] }
        val rows = s.draft.rows.map { r -> if (r.kind == "parent") r.copy(targets = listOfNotNull(t?.id), text = "", key = if (t == null) "" else r.key.ifBlank { t.keyword }) else r }
        s.copy(draft = s.draft.copy(title = v, rows = rows, error = null, errorKey = null), titleOpen = false, titlePicked = true)
    }

    override fun setKeyword(v: String) = _state.update { withKeyword(it, v.removePrefix("@").trim()).copy(keywordOpen = true) }
    override fun pickKeyword(v: String) = _state.update { withKeyword(it, v).copy(keywordOpen = false) }

    /** 같은 기록 추가 양식: 칸 구성 유지, 값은 흐린 예시. 기록 링크는 비움(2026-11-17). 상위는 그대로. */
    private fun sameRecordDraft(s: NewBlockState, b: com.arch.sns.core.domain.graph.GraphBlock): NewBlockState {
        val rows = rowsOf(b).map { r ->
            when {
                r.kind == "parent" -> r
                r.kind == "block" -> r.copy(text = "", targets = emptyList())
                r.kind == "place" -> r.copy(text = "", place = null, hint = r.text)
                else -> r.copy(text = "", hint = r.text)
            }
        }
        val withParent = if (rows.none { it.kind == "parent" }) listOf(EditRow("", "parent")) + rows else rows
        val withPlace = if (withParent.none { it.isPlaceSlot }) withParent.take(1) + placeSlot() + withParent.drop(1) else withParent
        return s.copy(draft = s.draft.copy(keyword = b.keyword, title = b.title, rows = withPlace), titlePicked = true, keywordOpen = false, titleOpen = false)
    }

    /** 키워드의 양식 = 그 키워드로 가장 최근에 쓴 블록의 칸 구성(키와 자료형, 값은 비움). */
    private fun withKeyword(s: NewBlockState, keyword: String): NewBlockState {
        val latest = s.graph.blocks.filter { it.keyword == keyword }.maxByOrNull { it.updatedAt }
        val parentKey = latest?.wire.orEmpty().firstOrNull { GraphWire.kindOf(it) == "parent" }?.get("key") as? String
        val template = latest?.wire.orEmpty().mapNotNull { f ->
            val key = f["key"] as? String ?: return@mapNotNull null
            val kind = GraphWire.kindOf(f)
            if (kind == "parent" || (kind == "place" && key.trim() == PLACE_KEY) || NEW_BLOCK_KINDS.none { it.first == kind }) null else EditRow(
                key, kind,
                code = GraphWire.moneyCode(f),
                max = GraphWire.typeInt(f, "max") ?: 5,
                rows = GraphWire.typeInt(f, "rows") ?: 2,
                cols = GraphWire.typeInt(f, "cols") ?: 4,
            )
        }
        val keep = s.draft.rows.filter { r -> r.kind == "parent" }
        val placeRow = s.draft.rows.firstOrNull { it.isPlaceSlot } ?: placeSlot()
        val untouched = s.draft.rows.filter { it.kind != "parent" && !it.isPlaceSlot && !isBlankRow(it) } == s.template
        // 양식에 상위 칸이 있으면 그 관계 이름을 상위 자리에 미리 적는다(사용자가 적지 않았을 때).
        val slot = keep.map { if (it.key.isBlank() && parentKey != null) it.copy(key = parentKey) else it }
        // 양식이 없으면 빈 항목 하나를 미리 둔다(2026-11-10).
        val rows = if (untouched) slot + placeRow + template.ifEmpty { listOf(EditRow("", "text")) } else s.draft.rows.map { if (it.kind == "parent") slot.firstOrNull() ?: it else it }
        return s.copy(draft = s.draft.copy(keyword = keyword, rows = rows, error = null, errorKey = null), template = if (untouched) template else s.template)
    }

    override fun setTitle(v: String) = _state.update { it.copy(draft = it.draft.copy(title = v), titlePicked = false, titleOpen = true) }
    /** 색을 고르면 색 줄을 접는다(2026-11-10). 다시 바꾸려면 종류 옆 점을 누른다. */
    override fun setNewColor(i: Int) = _state.update { it.copy(newColor = i, colorOpen = false) }
    override fun openColor() = _state.update { it.copy(colorOpen = true) }
    override fun setRecordColor(keyword: String, title: String, index: Int?) = saveRecordColor(repo, viewModelScope, keyword, title, index)
    override fun setKey(i: Int, v: String) = row(i) { it.copy(key = v) }
    override fun setText(i: Int, v: String) = row(i) { it.copy(text = v) }
    override fun setKind(i: Int, kind: String) {
        val s = _state.value
        val d = s.draft
        if (kind == "parent" && d.rows.withIndex().any { (j, r) -> j != i && r.kind == "parent" }) {
            edit { it.copy(error = "상위 칸은 하나만 둘 수 있어요", errorKey = PARENT_SLOT) }
            return
        }
        val row = d.rows.getOrNull(i) ?: return
        if (row.isLink || row.kind == kind) return
        // 같은 기록으로 이어진 때(추천·같은 기록 추가): 자료형 바꾸면 확인(2026-11-18).
        val key = row.key.trim()
        if (s.titlePicked && key.isNotBlank()) {
            val parentId = d.rows.firstOrNull { it.kind == "parent" }?.targets?.firstOrNull()
            val n = sameRecordCount(s.graph, d.keyword.trim(), d.title.trim(), parentId).coerceAtLeast(1)
            _state.update { it.copy(askRetypeKind = FormRetypeAsk(i, key, row.kind, kind, n)) }
            return
        }
        applyKind(i, kind)
    }

    override fun confirmRetypeKind() {
        val a = _state.value.askRetypeKind ?: return
        _state.update { it.copy(askRetypeKind = null) }
        applyKind(a.index, a.toKind)
    }

    override fun dismissRetypeKind() = _state.update { it.copy(askRetypeKind = null) }

    private fun applyKind(i: Int, kind: String) = edit { d ->
        d.copy(rows = d.rows.mapIndexed { j, r ->
            if (j != i) r
            else {
                val next = r.copy(
                    kind = kind,
                    targets = if (kind == "block" || kind == "parent") r.targets.take(if (kind == "parent") 1 else 10) else emptyList(),
                )
                // URL로 바꾸면 이름을 받지 않고 자동 키(2026-11-20).
                if (kind == "url" && r.kind != "url") {
                    val used = d.rows.mapIndexedNotNull { idx, row -> if (idx == i) null else row.key }
                    next.copy(key = com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(used))
                } else next
            }
        }, error = null, errorKey = null)
    }
    override fun setCode(i: Int, code: String) = row(i) { it.copy(code = code) }
    override fun setRow(i: Int, value: EditRow) = row(i) { value }
    override fun focus(i: Int?, part: String?) = edit { it.copy(active = i, part = part) }
    override fun addRow() = edit { it.copy(rows = it.rows + EditRow("", "text"), active = it.rows.size) }
    override fun appendRow(row: EditRow) = edit { it.copy(rows = it.rows + row) }
    override fun addLink() = edit { it.copy(rows = it.rows + EditRow("", "block"), active = it.rows.size) }
    override fun removeRow(i: Int) = edit { d -> if (d.rows.getOrNull(i)?.let { it.kind == "parent" || it.isPlaceSlot } == true) d else d.copy(rows = d.rows.filterIndexed { j, _ -> j != i }, active = null) }
    override fun moveRow(from: Int, to: Int) = edit { d -> d.copy(rows = com.arch.sns.core.domain.graph.ReorderDrop.move(d.rows, from, to), active = null) }
    override fun pick(i: Int, id: String) = row(i) { r ->
        val t = _state.value.graph.byId[id]
        when {
            r.kind == "parent" -> r.copy(targets = listOf(id), text = "", key = r.key.ifBlank { t?.keyword.orEmpty() })
            id in r.targets || r.targets.size >= 10 -> r
            else -> r.copy(targets = r.targets + id, text = "", key = r.key.ifBlank { t?.keyword.orEmpty() })
        }
    }
    override fun unpick(i: Int, id: String) = row(i) { it.copy(targets = it.targets - id) }
    override fun setPlace(i: Int, value: EditRow) = edit { d -> d.copy(rows = fillFromPlace(d.rows, i, value), error = null, errorKey = null) }

    override fun addPhotos(locals: List<String>) {
        val added = newPhotoSlots(_state.value.draft.photos, locals)
        if (added.isEmpty()) return
        edit { it.copy(photos = it.photos + added, error = null, errorKey = null) }
        val blockId = _state.value.draft.blockId
        for (slot in added) viewModelScope.launch {
            val path = repo.uploadPhoto(blockId, slot.local!!)
            edit { d -> d.copy(photos = d.photos.map { if (it.id == slot.id) it.copy(path = path, failed = path == null) else it }) }
        }
    }
    override fun removePhoto(id: String) = edit { it.copy(photos = it.photos.filterNot { p -> p.id == id }, error = null, errorKey = null) }
    override fun makeCover(id: String) = edit { it.copy(photos = coverFirst(it.photos, id)) }

    /** 이름이 겹칠 때: 같은 기록으로 추가 / 타이틀 바꾸기. */
    fun addAsRecord() { _state.update { it.copy(duplicateOf = null) }; save(asRecord = true) }
    fun changeTitle() = _state.update { it.copy(duplicateOf = null, draft = it.draft.copy(error = "같은 이름의 기록이 있어요. 타이틀을 바꿔 주세요", errorKey = "title")) }
    fun dismissDuplicate() = _state.update { it.copy(duplicateOf = null) }
    fun dismissAlert() = _state.update { it.copy(alert = null) }
    fun openTime(open: Boolean) = _state.update { it.copy(timeOpen = open) }
    fun setRecordedAt(at: Long) = _state.update { it.copy(recordedAt = at, timeOpen = false) }
    fun setPeriod(at: Long, end: Long?) = _state.update { it.copy(recordedAt = at, recordedEnd = end, timeOpen = false) }
    fun setPlanStatus(status: com.arch.sns.core.domain.graph.PlanStatus) = _state.update { it.copy(planStatus = status) }
    fun setSubtitle(subtitle: String) = _state.update {
        it.copy(subtitle = subtitle.replace('\n', ' ').take(com.arch.sns.core.domain.graph.RecordSubtitle.MAX))
    }
    fun setBody(body: String) = _state.update { it.copy(body = com.arch.sns.core.domain.graph.RecordBody.limit(body)) }

    /** 발행 흐름 확인용 로그(Logcat 태그 ArchNewBlock). */
    private fun log(msg: String) { android.util.Log.d("ArchNewBlock", msg) }



    fun save(asRecord: Boolean = false) {
        // 타이틀이 비었고 상위가 있으면 상위 타이틀(12-08).
        _state.value.let { s0 ->
            if (s0.draft.title.isBlank()) s0.draft.parentTitleFor(s0.graph)?.let { t -> _state.update { it.copy(draft = it.draft.copy(title = t)) } }
        }
        val s = _state.value
        log("발행 누름: 분류=${s.draft.keyword} 타이틀=${s.draft.title} 칸=${s.draft.rows.size} saving=${s.draft.saving}")
        val prep = when (val p = prepareSave(s.draft, s.graph, fillHints = true, dropBlank = true)) {
            is DraftSavePrep.Err -> {
                log("멈춤: ${p.key} ${p.message}")
                val key = p.key ?: PARENT_SLOT
                val shown = key == "@" || key == "title" || key == PARENT_SLOT || key == PHOTOS_SLOT ||
                    s.draft.rows.any { it.key.trim() == key }
                if (shown) edit { it.copy(error = p.message, errorKey = key) } else _state.update { it.copy(alert = p.message) }
                return
            }
            is DraftSavePrep.Ready -> p
        }
        val d = prep.draft
        val parentId = prep.parentId
        val fields = prep.fields
        // 단계 한도(2026-11-14): 상위 아래로 8단계까지.
        if (com.arch.sns.core.domain.graph.GraphDepth.tooDeep(s.graph, d.blockId, parentId)) {
            edit { it.copy(error = "더 아래로는 만들 수 없어요(${com.arch.sns.core.domain.graph.GraphDepth.MAX}단계까지)", errorKey = PARENT_SLOT) }; return
        }
        // 같은 종류·타이틀(띄어쓰기·대소문자 무시)이고 상위도 같은(2026-11-15) 내 기록이 있으면 먼저 묻는다.
        val same = sameName(s.graph, d.keyword.trim(), d.title.trim(), parentId)
        // 추천에서 이미 있는 타이틀을 골랐으면 묻지 않고 같은 기록으로 추가(2026-11-15).
        // 상위가 다른 같은 이름은 다른 기록이라 묻지 않고, 서버에는 이름 겹침을 허용(asRecord)해서 보낸다.
        val record = asRecord || (same != null && s.titlePicked) || (same == null && anyName(s.graph, d.keyword.trim(), d.title.trim()))
        if (!record && same != null) { log("멈춤: 같은 이름 $same"); _state.update { it.copy(duplicateOf = same) }; return }
        // 새 종류면 고른 색을 먼저 저장(연결 화면에 돌아갔을 때 그 색으로, 2026-11-10).
        val color = if (s.isNewKeyword) s.keywordColorIndex else null
        val recordedAt = s.recordedAt
        val recordedEnd = s.recordedEnd
        val planStatus = s.planStatus
        val subtitle = s.subtitle
        val body = com.arch.sns.core.domain.graph.RecordBody.clean(s.body)
        val keyword = d.keyword.trim()
        val title = d.title.trim()
        if (color != null) GraphColors.assigned = GraphColors.assigned + (keyword to color)
        // 서버를 기다리지 않는다(2026-11-17): 연결 화면에 먼저 보이고 바로 넘어간다. 결과는 알림으로(실패면 다시 시도).
        val photos = d.photoPaths
        val blockId = d.blockId
        val repo = repo
        // 같은 기록으로 이어져 자료형을 바꿨으면 기존 회차에도 일괄(2026-11-18).
        val retypes = if (record) pendingSameRetypes(s.graph, keyword, title, parentId, fields) else emptyList()
        fun attempt() {
            val now = System.currentTimeMillis()
            ServerTasks.show(
                com.arch.sns.core.domain.graph.GraphWire.block(
                    blockId,
                    mapOf("fields" to fields, "keyword" to keyword, "title" to title, "planStatus" to planStatus.wire, "subtitle" to subtitle, "body" to body),
                    recordedAt ?: now, now, mine = true,
                ),
            )
            ServerTasks.run {
                if (color != null) {
                    // 색 저장은 기다리지 않는다(오프라인이면 끝나지 않아 발행이 멈춘다).
                    launch { repo.setKeywordColor(keyword, color) }
                }
                for ((id, wire) in retypes) {
                    val b = s.graph.byId[id] ?: continue
                    when (val u = repo.republish(id, b.title, wire)) {
                        is GraphWriteResult.Err -> {
                            ServerTasks.drop(listOf(blockId))
                            ServerTasks.failure("발행 실패하였습니다.", retry = ::attempt)
                            return@run
                        }
                        else -> Unit
                    }
                }
                // 언제·상태·요약도 한 번에(2026-11-17). 완료도 적어 미래 언제→예정 짐작을 막음.
                val r = repo.createRecord(blockId, keyword, title, fields, record, photos, recordedAt, planStatus, subtitle)
                android.util.Log.d("ArchNewBlock", "서버 답: $r")
                // 본문은 만든 뒤 따로(2026-11-30). 실패해도 기록은 남으니 본문만 다시 보낸다.
                val bodyErr = if (r is GraphWriteResult.Ok && body != null) repo.setBody(blockId, body) as? GraphWriteResult.Err else null
                // 기간 끝(2026-11-30)도 만든 뒤 따로.
                if (r is GraphWriteResult.Ok && recordedEnd != null && recordedAt != null) repo.setPeriod(blockId, recordedAt, recordedEnd)
                if (bodyErr != null) {
                    android.util.Log.w("ArchNewBlock", "본문 저장 실패: ${bodyErr.message()}")
                    ServerTasks.failure("본문을 저장하지 못했어요", retry = { ServerTasks.run { if (repo.setBody(blockId, body) is GraphWriteResult.Ok) ServerTasks.success("저장 완료!") } })
                    return@run
                }
                when (r) {
                    is GraphWriteResult.Ok -> ServerTasks.success("발행 완료!")
                    is GraphWriteResult.Err -> {
                        ServerTasks.drop(listOf(blockId))
                        android.util.Log.w("ArchNewBlock", "발행 실패: ${r.message()}")
                        ServerTasks.failure("발행 실패하였습니다.", retry = ::attempt)
                    }
                }
            }
        }
        attempt()
        _state.update { it.copy(created = blockId) }
    }

    /** 같은 기록(분류·타이틀·상위가 같은, 2026-11-15)의 가장 최근 기록 id. */
    private fun sameName(graph: ConnectionGraph, keyword: String, title: String, parentId: String?): String? =
        graph.sameRecordOf(keyword, title, parentId)?.id

    /** 상위와 상관없이 분류·타이틀이 같은 내 기록이 있는가(서버의 이름 겹침 검사). */
    private fun anyName(graph: ConnectionGraph, keyword: String, title: String): Boolean {
        val t = ConnectionGraph.normalize(title)
        return graph.blocks.any { it.keyword == keyword && ConnectionGraph.normalize(it.title) == t }
    }

    private fun edit(f: (EditDraft) -> EditDraft) = _state.update { it.copy(draft = f(it.draft)) }
    private fun row(i: Int, f: (EditRow) -> EditRow) = edit { d -> d.copy(rows = d.rows.mapIndexed { j, r -> if (j == i) f(r) else r }, error = null, errorKey = null) }
}
