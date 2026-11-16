package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.KeywordColors
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.GraphWriteResult
import com.arch.sns.core.domain.graph.message
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 새 블록 만들기 화면의 자료형(이 화면에서 값을 바로 적을 수 있는 것). */
internal val NEW_BLOCK_KINDS = listOf(
    "text" to "텍스트",
    "items" to "리스트",
    "number" to "숫자",
    "percent" to "백분율",
    "money" to "통화",
    "date" to "기간",
    "check" to "체크",
    "score" to "점수",
    "place" to "장소",
    "table" to "테이블",
    "url" to "URL",
    "block" to "기록",
    "parent" to "상위",
)

/** 키도 값도 없는 항목·링크 줄(발행할 때 버리고, 양식 비교에서 무시한다). */
internal fun isBlankRow(r: EditRow) = r.isEmptyPlaceSlot || r.kind != "parent" && r.key.isBlank() && r.text.isBlank() && r.targets.isEmpty() && r.pairs.all { it.first.isBlank() && it.second.isBlank() }

/** 상위 자리의 오류 표시용 이름. */
/** 같은 기록 추가에서 비워 두면 지난 값으로 채우는 자료형(숫자 같은 것, 2026-11-15). */
internal val HINT_FILL_KINDS = setOf("number", "money", "percent", "score")

internal const val PARENT_SLOT = "^parent"

/** 상위·기록 링크 찾기에 맞는 기록이 없을 때. */
internal const val NO_RECORD = "기록을 찾을 수 없습니다."

internal fun kindName(kind: String) = NEW_BLOCK_KINDS.firstOrNull { it.first == kind }?.second ?: kind

/**
 * 기록 양식의 상태(2026-11-10). 새 기록 화면과 기록 편집(원자 보기)이 같은 양식을 쓴다.
 * [keywordLocked]면 종류를 바꿀 수 없다(이미 있는 기록 고치기).
 */
internal data class RecordFormState(
    val graph: ConnectionGraph,
    val draft: EditDraft,
    val keywordOpen: Boolean = false,
    val isNewKeyword: Boolean = false,
    val keywordColorIndex: Int = 0,
    val showColor: Boolean = false,
    val keywordLocked: Boolean = false,
    /** 기록 편집에서 종류를 고칠 수 있게(2026-11-14). 잠긴 상태에서도 글자 칸을 연다(후보 목록은 없음). */
    val keywordEditable: Boolean = false,
    /** 타이틀 칸에 커서가 있어 그 분류의 타이틀 추천을 펼쳤는가(2026-11-15, 새 기록만). */
    val titleOpen: Boolean = false,
    /** 같은 기록으로 추가하는 중이라 상위 칸을 바꿀 수 없는가(2026-11-15). 타이틀을 고치면 풀린다. */
    val parentLocked: Boolean = false,
    /** 잠긴 상위 칸 오른쪽 작은 글: 같은 기록으로 추가면 "같은 기록", 하위 기록 추가면 "하위 기록"(2026-11-16). */
    val parentNote: String = "같은 기록",
)

/** 기록 양식의 동작. 새 기록 뷰모델과 연결 화면 뷰모델(편집)이 각자 구현한다. */
interface RecordForm {
    fun setKeyword(v: String) {}
    fun pickKeyword(v: String) {}
    fun setKeywordOpen(open: Boolean) {}
    /** 타이틀 추천 펼치기·닫기(2026-11-15). */
    fun setTitleOpen(open: Boolean) {}
    /** 추천에서 이미 있는 타이틀을 고름: 같은 기록으로 추가한다(발행할 때 다시 묻지 않음). [parentId]는 그 기록의 상위(2026-11-15, 상위 칸을 그것으로 고정). */
    fun pickTitle(v: String, parentId: String?) {}
    fun keywords(graph: ConnectionGraph, typed: String): List<Pair<String, Int>> = emptyList()
    fun setNewColor(i: Int) {}
    fun openColor() {}
    fun setTitle(v: String)
    fun setKey(i: Int, v: String)
    fun setText(i: Int, v: String)
    fun setRow(i: Int, value: EditRow)
    fun setKind(i: Int, kind: String)
    fun setCode(i: Int, code: String)
    fun focus(i: Int?, part: String? = null)
    fun addRow()
    fun addLink()
    fun removeRow(i: Int)
    fun pick(i: Int, id: String)
    fun unpick(i: Int, id: String)
    /** 장소 자리에 장소를 고름(2026-11-11): 이름·주소 항목을 채운다. */
    fun setPlace(i: Int, value: EditRow)
    /** 기록 사진(2026-11-10): 고른 사진 더하기(3장까지), 빼기, 대표로. */
    fun addPhotos(locals: List<String>)
    fun removePhoto(id: String)
    fun makeCover(id: String)
}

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
    /** 하위 기록 추가로 열었으면 상위를 고정한다(2026-11-16, 길 찾기 하위 줄에서 연 새 기록). */
    val parentFixed: Boolean = false,
    /** 기록 시간(2026-11-16). null이면 지금(저장하는 때). 고르면 저장 뒤 setRecordedAt으로 적는다. */
    val recordedAt: Long? = null,
    /** 기록 시간 바꾸기 창을 열었나. */
    val timeOpen: Boolean = false,
) {
    internal fun form() = RecordFormState(
        graph, draft, keywordOpen, isNewKeyword, keywordColorIndex, isNewKeyword && (newColor == null || colorOpen), titleOpen = titleOpen,
        parentLocked = titlePicked || parentFixed, parentNote = if (titlePicked) "같은 기록" else "하위 기록",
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
 * 항목은 같은 구성에 값은 비우고 지난 값을 흐린 예시로. [title]이 있으면 타이틀을 미리 적는다(입력줄 "+ 새 기록 'ㅁㅁ' 추가하기").
 */
class NewBlockViewModel(private val repo: GraphRepository, private val parentId: String?, private val sameAs: String? = null, private val title: String? = null, private val keyword: String? = null) : ViewModel(), RecordForm {
    // 상위 칸은 늘 맨 위에 하나(2026-11-10). 비워 두면 저장하지 않는다.
    private val _state = MutableStateFlow(NewBlockState(draft = EditDraft(repo.newBlockId(), true, "", "", listOf(EditRow("", "parent"), placeSlot(), EditRow("", "text")))))
    val state: StateFlow<NewBlockState> = _state.asStateFlow()
    private var parentApplied = false

    init {
        viewModelScope.launch { repo.observeKeywordColors().catch { }.collect { GraphColors.assigned = it } }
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
                        val kw = graph.children[parent.id]?.firstOrNull()?.keyword ?: parent.keyword
                        next = withKeyword(next.copy(parentFixed = true, draft = next.draft.copy(rows = listOf(EditRow(parent.keyword, "parent", targets = listOf(parent.id)), placeSlot(), EditRow("", "text")))), kw)
                    }
                    val same = sameAs?.let { graph.byId[it] }
                    if (same != null && !parentApplied) {
                        parentApplied = true
                        next = sameRecordDraft(next, same)
                    }
                    if (sameAs == null && parentId == null && !title.isNullOrBlank() && !parentApplied) {
                        parentApplied = true
                        next = next.copy(draft = next.draft.copy(title = title.trim()))
                    }
                    // 바로 쓰기 칩(2026-11-16, 길 찾기 첫 화면): 그 분류를 채운 새 기록.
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

    /** 같은 기록 추가 양식: 그 기록의 칸 구성, 값은 흐린 예시로(링크·상위·테이블은 그대로 둠). 상위는 고정(titlePicked). */
    private fun sameRecordDraft(s: NewBlockState, b: com.arch.sns.core.domain.graph.GraphBlock): NewBlockState {
        val rows = GraphViewModel.rowsOf(b).map { r ->
            when {
                r.kind == "parent" -> r
                r.isLink || r.kind == "table" -> r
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
    override fun setKey(i: Int, v: String) = row(i) { it.copy(key = v) }
    override fun setText(i: Int, v: String) = row(i) { it.copy(text = v) }
    override fun setKind(i: Int, kind: String) = edit { d ->
        if (kind == "parent" && d.rows.withIndex().any { (j, r) -> j != i && r.kind == "parent" }) return@edit d.copy(error = "상위 칸은 하나만 둘 수 있어요", errorKey = PARENT_SLOT)
        d.copy(rows = d.rows.mapIndexed { j, r -> if (j == i) r.copy(kind = kind, targets = if (kind == "block" || kind == "parent") r.targets.take(if (kind == "parent") 1 else 10) else emptyList()) else r })
    }
    override fun setCode(i: Int, code: String) = row(i) { it.copy(code = code) }
    override fun setRow(i: Int, value: EditRow) = row(i) { value }
    override fun focus(i: Int?, part: String?) = edit { it.copy(active = i, part = part) }
    override fun addRow() = edit { it.copy(rows = it.rows + EditRow("", "text"), active = it.rows.size) }
    override fun addLink() = edit { it.copy(rows = it.rows + EditRow("", "block"), active = it.rows.size) }
    override fun removeRow(i: Int) = edit { d -> if (d.rows.getOrNull(i)?.let { it.kind == "parent" || it.isPlaceSlot } == true) d else d.copy(rows = d.rows.filterIndexed { j, _ -> j != i }, active = null) }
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

    /** 발행 흐름 확인용 로그(Logcat 태그 ArchNewBlock). */
    private fun log(msg: String) { android.util.Log.d("ArchNewBlock", msg) }



    fun save(asRecord: Boolean = false) {
        val s = _state.value
        s.draft.photoProblem()?.let { m -> edit { it.copy(error = m, errorKey = PHOTOS_SLOT) }; return }
        log("발행 누름: 분류=${s.draft.keyword} 타이틀=${s.draft.title} 칸=${s.draft.rows.size} saving=${s.draft.saving}")
        val parentRow = s.draft.rows.firstOrNull { it.kind == "parent" }
        if (parentRow != null && parentRow.targets.isEmpty() && parentRow.text.isNotBlank()) {
            log("멈춤: 상위 후보를 안 고름"); edit { it.copy(error = "상위 기록은 후보에서 골라 주세요", errorKey = PARENT_SLOT) }; return
        }
        // 비운 상위 자리는 빼고, 관계 이름을 비웠으면 상위 블록의 키워드를 쓴다.
        val d = s.draft.copy(rows = s.draft.rows.mapNotNull { r ->
            when {
                isBlankRow(r) -> null
                // 같은 기록 추가에서 숫자 칸을 비워 두면 지난 값(흐린 예시)으로(2026-11-15). 글자 칸은 비운 채로.
                r.kind != "parent" && r.text.isBlank() && r.hint.isNotBlank() && r.kind in HINT_FILL_KINDS -> r.copy(text = r.hint)
                r.kind != "parent" -> r
                r.targets.isEmpty() -> null
                r.key.isBlank() -> r.copy(key = s.graph.byId[r.targets.first()]?.keyword ?: "상위")
                else -> r
            }
        })
        // 단계 한도(2026-11-14): 상위 아래로 8단계까지.
        val parentId = d.rows.firstOrNull { it.kind == "parent" }?.targets?.firstOrNull()
        if (com.arch.sns.core.domain.graph.GraphDepth.tooDeep(s.graph, d.blockId, parentId)) {
            edit { it.copy(error = "더 아래로는 만들 수 없어요(${com.arch.sns.core.domain.graph.GraphDepth.MAX}단계까지)", errorKey = PARENT_SLOT) }; return
        }
        // 저장 못 하는 이유는 늘 그 칸 밑에(2026-11-10). 칸이 정해지지 않은 문제는 상위 칸 문제뿐이다.
        GraphViewModel.problemOf(d)?.let { (k, m) ->
            val key = k ?: PARENT_SLOT
            log("멈춤: 확인 실패 key=$key $m")
            // 보이는 칸이 없는 문제는(그럴 일은 없어야 하지만) 알림 창으로라도 띄운다.
            val shown = key == "@" || key == "title" || key == PARENT_SLOT || key == PHOTOS_SLOT || s.draft.rows.any { it.key.trim() == key }
            if (shown) edit { it.copy(error = m, errorKey = key) } else _state.update { it.copy(alert = m) }
            return
        }
        // 같은 종류·타이틀(띄어쓰기·대소문자 무시)이고 상위도 같은(2026-11-15) 내 기록이 있으면 먼저 묻는다.
        val same = sameName(s.graph, d.keyword.trim(), d.title.trim(), parentId)
        // 추천에서 이미 있는 타이틀을 골랐으면 묻지 않고 같은 기록으로 추가(2026-11-15).
        // 상위가 다른 같은 이름은 다른 기록이라 묻지 않고, 서버에는 이름 겹침을 허용(asRecord)해서 보낸다.
        val record = asRecord || (same != null && s.titlePicked) || (same == null && anyName(s.graph, d.keyword.trim(), d.title.trim()))
        if (!record && same != null) { log("멈춤: 같은 이름 $same"); _state.update { it.copy(duplicateOf = same) }; return }
        val fields = d.rows.mapNotNull { GraphViewModel.wireOf(it, s.graph) }
        edit { it.copy(saving = true, error = null) }
        // 새 종류면 고른 색을 먼저 저장(연결 화면에 돌아갔을 때 그 색으로, 2026-11-10).
        val color = if (s.isNewKeyword) s.keywordColorIndex else null
        viewModelScope.launch {
            if (color != null) {
                GraphColors.assigned = GraphColors.assigned + (d.keyword.trim() to color)
                // 색 저장은 기다리지 않는다(오프라인이면 끝나지 않아 발행이 멈춘다).
                launch { repo.setKeywordColor(d.keyword.trim(), color) }
            }
            log("서버에 보냄: createBlock ${d.blockId} 칸 ${fields.size}개")
            val created = repo.create(d.blockId, d.keyword.trim(), d.title.trim(), fields, record, d.photoPaths)
            // 기록 시간을 골랐으면 만든 뒤 적는다(2026-11-16). 못 적어도 기록은 만들어졌으니 그대로 연다.
            val at = _state.value.recordedAt
            if (created is GraphWriteResult.Ok && at != null) repo.setRecordedAt(created.blockId, at)
            val result = created
            log("서버 답: $result")
            when (val r = result) {
                is GraphWriteResult.Ok -> _state.update { it.copy(created = r.blockId) }
                is GraphWriteResult.Err ->
                    if (r.reason == "name_taken") {
                        _state.update { it.copy(duplicateOf = sameName(it.graph, d.keyword.trim(), d.title.trim(), parentId) ?: "", draft = it.draft.copy(saving = false)) }
                    } else {
                        // 칸 문제면 그 칸 밑에, 서버 문제(연결·로그인·알 수 없음)면 알림 창(2026-11-10).
                        val place = GraphViewModel.errorPlace(r, d)
                        if (place != null) edit { it.copy(saving = false, error = r.message(), errorKey = place) }
                        else _state.update { it.copy(alert = r.message(), draft = it.draft.copy(saving = false, error = null, errorKey = null)) }
                    }
            }
        }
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

/**
 * 새 블록 만들기(2026-11-09). 연결 화면의 +, 블록 시트의 하위 블록 추가, 마이 프로필 내 블록의 +가 함께 연다.
 * 모양은 블록 모드와 같다: 블록 카드 한 장에 @키워드, 타이틀, 칸마다 키 · 자료형 · 값. 발행하면 [onCreated].
 */
@Composable
fun NewBlockRoute(
    repository: GraphRepository,
    parentId: String?,
    sameAs: String? = null,
    title: String? = null,
    keyword: String? = null,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    placeSearch: com.arch.sns.core.domain.composer.PlaceSearch = com.arch.sns.core.domain.composer.NoPlaceSearch,
) {
    val vm = viewModel<NewBlockViewModel>(key = "new-block-$parentId-$sameAs-$title-$keyword", factory = viewModelFactory { initializer { NewBlockViewModel(repository, parentId, sameAs, title, keyword) } })
    val state by vm.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(state.created) { state.created?.let(onCreated) }
    androidx.compose.runtime.CompositionLocalProvider(LocalGraphPlaceSearch provides placeSearch) {
        NewBlockScreen(state, vm, isChild = parentId != null, same = sameAs != null, onBack = onBack, onOpenExisting = onCreated)
    }
}

/**
 * 기록 양식 카드(2026-11-10). 새 기록 화면과 기록 편집이 함께 쓴다.
 * 안내 · 종류(편집이면 고정) · (새 종류면) 색 · 타이틀 · 상위 · 항목 · 기록 링크.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecordFormCard(state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    var guide by remember { mutableStateOf(false) }
    run {
        Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper.white)
                .border(1.dp, Color(0xFFE3E0DB), RoundedCornerShape(14.dp)).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
        ) {
            // 카드 오른쪽 위 "안내" 하나(2026-11-10). 누르면 표로 된 안내 창(2026-11-11, 줄마다 말풍선은 없앰).
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Row(
                    Modifier.clip(RoundedCornerShape(999.dp)).clickable { guide = true }.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(GraphIcons.Info, contentDescription = null, tint = Color(0xFF8E8A84), modifier = Modifier.size(16.dp))
                    Text(" 안내", color = Color(0xFF8E8A84), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
            // 사진(2026-11-10): 종류 위에 네모 칸 한 줄. 3장까지, 첫 장이 대표.
            PhotoRow(d.photos, vm, if (d.errorKey == PHOTOS_SLOT) d.error else null)
            // 분류(키워드): 이 정보의 성격. 왼쪽 이름표, @입력, 오른쪽 "필수"
            LabeledLine("분류", trailing = if (state.keywordLocked) null else "필수", bad = d.errorKey == "@") {
                Text("@", color = if (d.keyword.isBlank()) Paper.sub else Paper.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                // 이미 있는 기록을 고칠 때는 종류를 바꾸지 않는다(글자만).
                if (state.keywordLocked && state.keywordEditable) Box(Modifier.weight(1f)) {
                    Input(d.keyword, "예: 맛집", vm::setKeyword, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Paper.ink), hintSize = 14.sp)
                }
                else if (state.keywordLocked) Text(d.keyword, color = Paper.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 8.dp))
                else Box(Modifier.weight(1f)) {
                    Input(d.keyword, "예: 맛집", vm::setKeyword, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Paper.ink), onFocus = { vm.setKeywordOpen(true) }, hintSize = 14.sp)
                }
                if (d.keyword.isNotBlank()) {
                    // 새 종류면 점을 눌러 색 줄을 다시 연다.
                    Box(
                        // 새 종류이거나 기록 편집이면 점을 눌러 색 줄을 연다(편집은 이 종류의 모든 기록 색, 2026-11-10).
                        Modifier.size(32.dp).clip(CircleShape).clickable(enabled = state.isNewKeyword || state.keywordLocked) { vm.openColor() },
                        contentAlignment = Alignment.Center,
                    ) {
                        val big = state.isNewKeyword || state.keywordLocked
                        Box(
                            Modifier.size(if (big) 14.dp else 10.dp).clip(CircleShape).background(GraphColors.swatch(state.keywordColorIndex))
                                .border(1.dp, Color(0x1F000000), CircleShape),
                        )
                    }
                }
            }
            if (state.keywordOpen) KeywordList(state, vm)
            // 새 종류면 색 고르기(2026-11-10). 처음엔 가장 덜 쓴 색이 골라져 있다. 있는 종류는 그 색 그대로.
            if (state.showColor) {
                LabeledLine("색", trailing = if (state.keywordLocked) "모든 기록" else "새 분류") {
                    KeywordSwatches(state.keywordColorIndex, vm::setNewColor, Modifier.padding(vertical = 8.dp))
                }
            }
            if (d.errorKey == "@") Err(d.error)
            // 타이틀: 이 정보가 무엇에 대한 것인가
            LabeledLine("타이틀", trailing = "필수", bad = d.errorKey == "title") {
                Box(Modifier.weight(1f)) {
                    Input(d.title, "예: 광장시장 빈대떡", vm::setTitle, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Paper.ink), onFocus = { vm.setKeywordOpen(false); vm.setTitleOpen(true) }, hintSize = 14.sp)
                }
            }
            if (state.titleOpen && !state.keywordLocked) TitleList(state, vm)
            if (d.errorKey == "title") Err(d.error)
            // 상위: 어디에 속하나. 늘 한 줄, 비워도 된다.
            d.rows.forEachIndexed { i, r -> if (r.kind == "parent") ParentLine(i, r, state, vm) }
            // 장소: 상위 아래 따로 한 줄(2026-11-11). 고르면 이름·주소 항목이 채워진다.
            d.rows.forEachIndexed { i, r -> if (r.isPlaceSlot) PlaceLine(i, r, state, vm) }

            // 항목: 이 블록에 적는 내용
            SectionHead("항목")
            d.rows.forEachIndexed { i, r -> if (!r.isLink && !r.isPlaceSlot) FieldRow(i, r, d, state.graph, vm) }
            AddButton("+ 항목 추가", vm::addRow)

            // 블록 링크: 이 블록이 가리키는 블록(선택)
            SectionHead("기록 링크")
            if (d.rows.any { it.kind == "block" }) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Paper.bg).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    d.rows.forEachIndexed { i, r -> if (r.kind == "block") LinkRow(i, r, state, vm) }
                }
            }
            AddButton("+ 기록 링크 추가", vm::addLink)
        }
        if (guide) RecordGuideDialog { guide = false }
        }
    }
}

/**
 * 새 블록 만들기 화면(2026-11-10 다시 그림).
 * 상단 바: ← · 가운데 제목 · 발행. 카드 위쪽: 왼쪽 이름표 + 입력 + 오른쪽 필수/선택 — 종류(키워드, 필수), 타이틀(필수), 상위(선택).
 * 그 아래 **항목**(이름 · 자료형 · 값, "+ 항목 추가", 처음부터 빈 줄 하나)과 **블록 링크**("+ 블록 링크 추가")를 따로 묶는다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewBlockScreen(state: NewBlockState, vm: NewBlockViewModel, isChild: Boolean, onBack: () -> Unit, onOpenExisting: (String) -> Unit = {}, same: Boolean = false) {
    val d = state.draft
    Column(Modifier.fillMaxSize().background(Paper.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        // 상단 바: 왼쪽 ←, 가운데 제목, 오른쪽 발행
        Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp)) {
            Box(Modifier.align(Alignment.CenterStart).size(44.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(GraphIcons.Back, contentDescription = "뒤로", tint = Paper.ink, modifier = Modifier.size(20.dp))
            }
            Text(if (same) "같은 기록 추가" else if (isChild) "하위 기록" else "새 기록", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
            Pill(if (d.saving) "발행 중" else "발행", Paper.accent, Paper.accentInk, { if (!d.saving) vm.save() }, Modifier.align(Alignment.CenterEnd), enabled = d.title.isNotBlank() && d.keyword.isNotBlank())
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            state.duplicateOf?.let { DuplicatePanel(state, vm, onOpen = { id -> if (id.isNotEmpty()) onOpenExisting(id) }) }
            state.alert?.let { msg ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = vm::dismissAlert,
                    title = { Text("저장하지 못했어요", fontSize = 16.sp) },
                    text = { Text(msg, fontSize = 13.sp) },
                    confirmButton = { androidx.compose.material3.TextButton(onClick = vm::dismissAlert) { Text("확인") } },
                )
            }
            // 기록 시간(2026-11-16): 편집과 같은 줄. 처음은 `지금`, 누르면 기록 시간 바꾸기 창.
            NewRecordTime(state.recordedAt) { vm.openTime(true) }
            if (state.timeOpen) {
                val temp = com.arch.sns.core.domain.graph.GraphBlock(d.blockId, d.keyword, d.title, createdAt = state.recordedAt ?: System.currentTimeMillis())
                RecordTimeDialog(temp, state.graph, onCancel = { vm.openTime(false) }, onSave = vm::setRecordedAt)
            }
            RecordFormCard(state.form(), vm)
        }
    }
}

@Composable
private fun NewRecordTime(at: Long?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(Paper.white)
            .border(1.dp, Paper.line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(GraphIcons.Calendar, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("기록 시간", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
        val text = at?.let {
            val z = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault())
            "%02d.%02d.%02d %02d:%02d".format(z.year % 100, z.monthValue, z.dayOfMonth, z.hour, z.minute)
        } ?: "지금"
        Text(text, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text("  ›", color = Paper.sub, fontSize = 14.sp)
    }
}

@Composable
private fun LabeledLine(label: String, trailing: String? = null, bad: Boolean = false, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        // 이름표 · 필수/선택 pill (2026-11-10). 종류·타이틀·상위는 존재감 있게 굵고 진하게.
        Row(Modifier.width(LABEL_W), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (bad) Paper.error else Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (trailing != null) { Spacer(Modifier.width(4.dp)); NeedPill(trailing) }
        }
        content()
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(if (bad) Paper.error else Paper.line))
}

/**
 * 이름이 겹칠 때 묻는 상자(2026-11-10). 같은 대상을 다시 기록한 거면 같은 기록으로 추가해 시간순·통계에 모은다.
 */
@Composable
private fun DuplicatePanel(state: NewBlockState, vm: NewBlockViewModel, onOpen: (String) -> Unit) {
    // 같은 이름의 기록이 있을 때 따로 뜨는 창(2026-11-11, 카드 위 상자에서 바꿈).
    val d = state.draft
    val id = state.duplicateOf.orEmpty()
    val existing = state.graph.byId[id]
    val same = existing?.let { state.graph.sameRecords(it).ifEmpty { listOf(it) } }.orEmpty()
    val keyword = d.keyword.trim()
    androidx.compose.ui.window.Dialog(onDismissRequest = vm::dismissDuplicate) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg).padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFEEF4F8)), contentAlignment = Alignment.Center) {
                Text("≡", color = Paper.accentInk, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Text("같은 기록이 있어요", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            // 이미 있는 기록
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Color(0xFFE7E3DD), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                // 첫 줄(@종류 · 타이틀, 15sp) 가운데에 맞춰 내린다. 줄 높이 약 22dp, 점 10dp → 위로 6dp(2026-11-11).
                Box(
                    Modifier.padding(top = 6.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(GraphColors.keyword(keyword))
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("@${keyword}", color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(d.title.trim(), color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = com.arch.sns.core.designsystem.SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        listOfNotNull("기록 ${same.size.coerceAtLeast(1)}개", same.maxByOrNull { it.createdAt }?.takeIf { it.createdAt > 0 }?.let { "마지막 ${fullDate(it.createdAt)}" }).joinToString(" · "),
                        color = Paper.sub,
                        fontSize = 11.sp,
                    )
                }
            }
            Text(
                "같은 기록으로 추가하면 시간순으로 관리할 수 있어요.",
                color = Paper.sub,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
            )
            DialogAction("같은 기록으로 추가", Paper.accent, Paper.accentInk, vm::addAsRecord)
            Spacer(Modifier.height(8.dp))
            DialogAction("타이틀 바꾸기", Paper.chip, Paper.ink, vm::changeTitle)
//            if (id.isNotEmpty()) {
//                Text(
//                    "기존 기록 보기",
//                    color = Paper.accentInk,
//                    fontSize = 13.sp,
//                    modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpen(id) }.padding(horizontal = 10.dp, vertical = 6.dp),
//                )
//            }
        }
    }
}

@Composable
private fun DialogAction(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick).padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}

/** 이름표 칸 너비(이름 + pill + ⓘ). */
private val LABEL_W = 88.dp

@Composable
private fun NeedPill(text: String) {
    val need = text == "필수"
    Text(
        text,
        // 비중을 낮춘 작은 pill(2026-11-10)
        color = if (need) Color(0xFFC95A5A) else Color(0xFFA09C95),
        fontSize = 9.sp,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(if (need) Color(0xFFFDF1F1) else Color(0xFFF4F2EF)).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}


@Composable
private fun SectionHead(title: String) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            NeedPill("선택")
        }
    }
}

@Composable
private fun AddButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, Color(0xFFCFCBC4), RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordList(state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val found = vm.keywords(state.graph, d.keyword)
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(Paper.bg)
            .border(1.dp, Color(0xFFE3E0DB), RoundedCornerShape(10.dp)),
    ) {
        found.forEach { (k, n) ->
            Row(Modifier.fillMaxWidth().clickable { vm.pickKeyword(k) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(k)))
                Text("  @$k", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text("기록 $n", color = Paper.sub, fontSize = 12.sp)
            }
        }
        val typed = d.keyword.trim()
        if (typed.isNotEmpty() && found.none { it.first == typed }) {
            Row(Modifier.fillMaxWidth().clickable { vm.pickKeyword(typed) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text("+ 새 분류 @$typed", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        // 자주 쓰는 종류(2026-11-11): 아직 적지 않았으면 처음 쓰는 사람도 고를 수 있게 칩으로.
        val presets = KEYWORD_PRESETS.filter { p -> found.none { it.first == p } }
        if (typed.isEmpty() && presets.isNotEmpty()) {
            Text("자주 쓰는 분류", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, top = 10.dp))
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                presets.forEach { p ->
                    Row(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.chip).clickable { vm.pickKeyword(p) }.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(GraphColors.keyword(p)))
                        Text(" $p", color = Paper.ink, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/**
 * 타이틀 추천(2026-11-15): 고른 분류에 이미 있는 타이틀(친 글자가 들어 있는 것, 최근 순 6개).
 * 한 줄: 분류 색 점 · 타이틀 · 기록 N · 최근 날짜. 고르면 같은 기록으로 추가된다. 마지막 줄 `+ 새 타이틀 'ㅁㅁ' 추가`.
 * 그 분류에 타이틀이 하나도 없으면(새 분류) 펼치지 않는다.
 */
@Composable
private fun TitleList(state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val all = remember(state.graph, d.keyword) { state.graph.keywordTitles(d.keyword).firstOrNull()?.second.orEmpty() }
    if (all.isEmpty()) return
    val typed = d.title.trim()
    val w = ConnectionGraph.normalize(typed)
    // 지금 고른 상위 아래 기록을 먼저(2026-11-15). 같은 타이틀이라도 상위가 다르면 따로 한 줄.
    val parent = d.rows.firstOrNull { it.kind == "parent" }?.targets?.firstOrNull()
    val found = all.filter { w.isEmpty() || ConnectionGraph.normalize(it.title).contains(w) }
        .sortedBy { if (parent != null && it.parentId == parent) 0 else 1 }.take(6)
    val exact = all.any { ConnectionGraph.normalize(it.title) == w && it.parentId == parent }
    if (found.isEmpty() && typed.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(Paper.bg)
            .border(1.dp, Color(0xFFE3E0DB), RoundedCornerShape(10.dp)),
    ) {
        found.forEach { t ->
            Row(Modifier.fillMaxWidth().clickable { vm.pickTitle(t.title, t.parentId) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(d.keyword.trim())))
                Text("  ${t.title}", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                // 상위가 있으면 흐리게 `· 상위 타이틀`(같은 이름이 여러 상위에 있을 때 가르려고).
                Text(t.parentTitle?.let { " · $it" }.orEmpty(), color = Paper.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("기록 ${t.count} · ${fullDate(t.latestAt).drop(2)}", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (typed.isNotEmpty() && !exact) {
            Row(Modifier.fillMaxWidth().clickable { vm.setTitleOpen(false) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text("+ 새 타이틀 '$typed' 추가", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 처음 쓰는 사람에게 보여 줄 종류(2026-11-11). */
private val KEYWORD_PRESETS = listOf("맛집", "카페", "여행", "독서", "영화", "운동")

/** 항목 한 줄: 키 · 자료형 · ×, 그 아래 값. */
@Composable
private fun FieldRow(i: Int, r: EditRow, d: EditDraft, graph: ConnectionGraph, vm: RecordForm) {
    val valueFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val bad = d.errorKey != null && d.errorKey == r.key.trim()
    // 한 줄: 이름 칸 · 자료형 칩 · 값 칸 · ×(2026-11-10). 옆 표제 없이 흐린 예시만, 적고 나면 칸이 사라져 글자만 보인다.
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(84.dp)) {
                Input(
                    r.key, "예: 저자",
                    { typed ->
                        // `키: 값`을 치면 나누고 값 칸으로(2026-11-10).
                        val (row, split) = typedKey(r, typed, graph, d.keyword, otherKeys(d, i))
                        vm.setRow(i, row)
                        if (split && !isExtraKind(row.kind)) runCatching { valueFocus.requestFocus() }
                    },
                    TextStyle(fontSize = 13.sp, color = Paper.ink, fontWeight = FontWeight.Bold), bad = bad, boxed = true, soft = true,
                    onFocus = { vm.focus(i, PART_KEY); vm.setKeywordOpen(false) },
                )
            }
            Spacer(Modifier.width(6.dp))
            KindChip(r.kind) { vm.setKind(i, it) }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) {
                // 점수·장소·테이블(2026-11-10)은 전용 칸, 나머지는 글자 칸.
                if (isExtraKind(r.kind)) {
                    ExtraValueEditor(r, { vm.setRow(i, it) }, { vm.focus(i, PART_VALUE); vm.setKeywordOpen(false) }, recentPlaces(graph, r))
                } else {
                    Input(r.text, r.hint.ifEmpty { valueHint(r.kind) }, { vm.setText(i, it) }, TextStyle(fontSize = 14.sp, color = Paper.ink), boxed = true, soft = true, onFocus = { vm.focus(i, PART_VALUE); vm.setKeywordOpen(false) }, hintSize = 12.sp, dateTyping = r.kind == "date", focusRequester = valueFocus)
                }
            }
            if (r.kind == "money") CodeChip(r.code) { vm.setCode(i, it) }
            if (r.kind == "date") DateButton(r.text) { vm.setText(i, it) }
            Text("×", color = Color(0xFF8E8A84), fontSize = 18.sp, modifier = Modifier.clickable { vm.removeRow(i) }.padding(horizontal = 6.dp))
        }
        KeyHints(i, r, d, graph, d.keyword) { vm.setRow(i, it) }
        ValueHints(i, r, d, graph) { vm.setRow(i, it) }
        if (bad) Err(d.error)
    }
}


/** 상위 줄: 이름표 "상위", 속할 블록 찾기(하나), "선택". 관계 이름은 따로 받지 않는다. */
@Composable
private fun ParentLine(i: Int, r: EditRow, state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val bad = d.errorKey != null && (d.errorKey == PARENT_SLOT || (r.key.isNotBlank() && d.errorKey == r.key.trim()))
    // 같은 기록으로 추가하는 중이면 상위를 고정(2026-11-15): 칩만, × 없이. 타이틀을 고치면 풀린다.
    if (state.parentLocked) {
        LabeledLine("상위", trailing = state.parentNote) {
            Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
                val t = r.targets.firstOrNull()?.let { state.graph.byId[it] }
                if (t == null) Text("없음", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp))
                else Row(Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0xFFEEF4F8)).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(GraphColors.keyword(t.keyword)))
                    Text(" ${t.keyword} ${t.title}", color = Paper.accentInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                }
            }
        }
        Text("같은 기록이라 상위가 같아요", color = Paper.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp, start = 4.dp))
        return
    }
    LabeledLine("상위", trailing = "선택", bad = bad) {
        Box(Modifier.weight(1f).padding(vertical = 6.dp)) { Picker(i, r, state, vm, bad, "예: 독서 · 헤르만 헤세 읽기") }
    }
    Suggestions(i, r, state, vm)
    // 관계 이름은 받지 않는다(2026-11-10): 상위 칸의 키는 고른 블록의 종류(양식에 있으면 그 이름)로 저장.
    if (bad) Err(d.error)
}

/** 장소 줄(2026-11-11): 이름표 "장소" · "선택" · 카카오 장소 찾기(최근 장소 먼저). */
@Composable
private fun PlaceLine(i: Int, r: EditRow, state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val bad = d.errorKey != null && d.errorKey == r.key.trim()
    LabeledLine("장소", trailing = "선택", bad = bad) {
        Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
            ExtraValueEditor(r, { vm.setPlace(i, it) }, { vm.focus(i, PART_VALUE); vm.setKeywordOpen(false) }, recentPlaces(state.graph, r))
        }
    }
    if (bad) Err(d.error)
}

/** 블록 찾기 상자: 고른 블록 칩 + 더 찾는 입력칸. 상위는 하나, 링크는 10개까지. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Picker(i: Int, r: EditRow, state: RecordFormState, vm: RecordForm, bad: Boolean, hint: String) {
    FlowRow(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Paper.white).border(1.dp, if (bad) Paper.error else Color(0xFFE3E0DB), RoundedCornerShape(8.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        r.targets.mapNotNull { state.graph.byId[it] }.forEach { t ->
            Row(Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0xFFEEF4F8)).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(GraphColors.keyword(t.keyword)))
                Text(" ${t.keyword} ${t.title}", color = Paper.accentInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
                Text("×", color = Paper.sub, modifier = Modifier.clickable { vm.unpick(i, t.id) }.padding(horizontal = 6.dp))
            }
        }
        if (if (r.kind == "parent") r.targets.isEmpty() else r.targets.size < 10) {
            // 기록을 고른 뒤에는 예시를 지우고 "+ 더 찾기"만(2026-11-11: 고른 뒤에도 예시가 남아 헷갈린다는 의견).
            Box(Modifier.widthIn(min = if (r.targets.isEmpty()) 120.dp else 72.dp)) {
                Input(r.text, if (r.targets.isEmpty()) hint else "+ 더 찾기", { vm.setText(i, it) }, TextStyle(fontSize = 13.sp, color = Paper.ink), onFocus = { vm.focus(i); vm.setKeywordOpen(false) })
            }
        }
    }
}

/** 찾는 글자에 맞는 내 블록 후보(5개), 고르지 않았으면 "확인 안 됨". */
@Composable
private fun Suggestions(i: Int, r: EditRow, state: RecordFormState, vm: RecordForm) {
    // 상위 추천(2026-11-16): 분류에 따라 같은 분류 기록들이 상위로 둔 기록을 먼저.
    val hints = if (r.kind == "parent" && state.draft.active == i)
        com.arch.sns.core.domain.graph.RecordPath.parentHints(state.graph, state.draft.keyword, exclude = setOf(state.draft.blockId) + r.targets)
    else emptyList()
    if (r.kind == "parent" && state.draft.active == i && r.text.isBlank() && r.targets.isEmpty() && hints.isNotEmpty()) {
        Text("@${state.draft.keyword.trim()} 기록이 자주 두는 상위", color = Paper.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        hints.forEach { c ->
            Row(Modifier.fillMaxWidth().clickable { vm.pick(i, c.id) }.padding(vertical = 7.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(c.keyword)))
                Text(" ${c.keyword} ${state.graph.pickLabel(c)}", color = Paper.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(no(c), color = Paper.sub, fontSize = 11.sp)
            }
        }
        return
    }
    if (state.draft.active == i && r.text.isNotBlank()) {
        val q = ConnectionGraph.normalize(r.text.removePrefix("@"))
        val rank = hints.withIndex().associate { (n, b) -> b.id to n }
        val found = state.graph.blocks.asSequence()
            // 같은 기록은 가장 최근 것 하나만(2026-11-16).
            .filter { it.id !in r.targets && it.id != state.draft.blockId && !state.graph.isFolded(it) }
            .filter { ConnectionGraph.normalize(it.keyword + it.title).contains(q) || ConnectionGraph.normalize(it.title).contains(q) }
            .sortedBy { rank[it.id] ?: Int.MAX_VALUE }
            .take(5)
            .toList()
        // 맞는 기록이 없으면 빨간 글씨(2026-11-10).
        if (found.isEmpty()) Text(NO_RECORD, color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
        found.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { vm.pick(i, c.id) }.padding(vertical = 7.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(c.keyword)))
                    // 같은 이름이 다른 상위에도 있으면 경로로 가른다(2026-11-16).
                    Text(" ${c.keyword} ${state.graph.pickLabel(c)}", color = Paper.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(no(c), color = Paper.sub, fontSize = 11.sp)
                }
            }
    } else if (r.targets.isEmpty() && r.text.isNotBlank()) {
        Text("확인 안 됨: 후보에서 고르지 않았어요", color = Color(0xFF8E8A84), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** 블록 링크 한 줄: 찾기 상자(10개까지), ×, 아래 작게 링크 이름. */
@Composable
private fun LinkRow(i: Int, r: EditRow, state: RecordFormState, vm: RecordForm) {
    val d = state.draft
    val bad = d.errorKey != null && d.errorKey == r.key.trim()
    // 한 줄: 링크 이름 칸 · 블록 찾기 상자 · ×(2026-11-10). 옆 표제 없이 흐린 예시만, 이름은 적으면 글자만(굵게).
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(84.dp)) {
                Input(r.key, "예: 추천", { vm.setKey(i, it) }, TextStyle(fontSize = 13.sp, color = Paper.ink, fontWeight = FontWeight.Bold), bad = bad, boxed = true, soft = true, onFocus = { vm.focus(i); vm.setKeywordOpen(false) })
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) { Picker(i, r, state, vm, bad, "예: 독서 · 수레바퀴 아래서") }
            Text("×", color = Color(0xFF8E8A84), fontSize = 18.sp, modifier = Modifier.clickable { vm.removeRow(i) }.padding(horizontal = 6.dp))
        }
        Suggestions(i, r, state, vm)
        if (bad) Err(d.error)
    }
}

private fun valueHint(kind: String) = when (kind) {
    "items" -> "예: 사과, 배"
    "number" -> "예: 320"
    "percent" -> "예: 40"
    "url" -> "예: https://…"
    "money" -> "예: 18000"
    "date" -> "예: 2025/04/03~04/05"
    else -> "예: 헤르만 헤세"
}

@Composable
private fun Err(text: String?) {
    // 오류 글이 화면 밖(스크롤 아래·위)이면 보이는 곳까지 끌어온다(2026-11-10).
    if (text != null) Text(text, color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp).showWhenAppears(text))
}

/** 처음 나타날 때(또는 [key]가 바뀔 때) 스크롤해서 화면 안으로 들인다. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Modifier.showWhenAppears(key: Any): Modifier {
    val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    androidx.compose.runtime.LaunchedEffect(key) {
        kotlinx.coroutines.delay(60)
        runCatching { requester.bringIntoView() }
    }
    return this.bringIntoViewRequester(requester)
}

/** 날짜 칸 값 뒤의 달력 버튼(2026-11-10). 고르면 저장 모양 `2025/04/03`으로 적는다. 직접 쳐도 된다(예시 글 `예: 2025/04/03`). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun DateButton(
    text: String,
    /** 기간 자료형이면 시작~끝을 고른다(2026-11-11). 기록 시간처럼 하루만이면 false. */
    range: Boolean = true,
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(
        Modifier.padding(start = 4.dp).size(28.dp).clip(CircleShape).background(Color(0xFFEEF4F8)).clickable { open = true },
        contentAlignment = Alignment.Center,
    ) { Icon(GraphIcons.Calendar, contentDescription = "달력에서 고르기", tint = Paper.accentInk, modifier = Modifier.size(16.dp)) }
    if (!open) return
    fun millis(d: String) = java.time.LocalDate.parse(d.replace('/', '-')).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    fun day(ms: Long): String {
        val d = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
        return "%04d/%02d/%02d".format(d.year, d.monthValue, d.dayOfMonth)
    }
    val stored = GraphWire.dateFromText(text)
    val startText = stored?.substringBefore('~')
    val endText = stored?.substringAfter('~', "")?.ifEmpty { null }
    if (range) {
        // 기간: 시작과 끝을 고른다. 끝을 안 고르면 하루.
        val picker = androidx.compose.material3.rememberDateRangePickerState(
            initialSelectedStartDateMillis = startText?.let(::millis),
            initialSelectedEndDateMillis = endText?.let(::millis),
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val s = picker.selectedStartDateMillis
                    val e = picker.selectedEndDateMillis
                    if (s != null) onPick(if (e != null && e != s) day(s) + "~" + day(e) else day(s))
                    open = false
                }) { Text("고르기") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text("취소") } },
        ) {
            androidx.compose.material3.DateRangePicker(
                state = picker,
                title = { Text("기간 고르기", modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
                modifier = Modifier.height(480.dp),
            )
        }
    } else {
        val picker = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = startText?.let(::millis))
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    picker.selectedDateMillis?.let { onPick(day(it)) }
                    open = false
                }) { Text("고르기") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text("취소") } },
        ) { androidx.compose.material3.DatePicker(state = picker) }
    }
}

/** 통화 칸 값 뒤의 통화 고르기(원 ▾). */
@Composable
internal fun CodeChip(code: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val (symbol, _, _) = MONEY_INFO[code] ?: Triple("¤", code, "")
    val name = GraphWire.moneyCodes.firstOrNull { it.first == code }?.second ?: code
    Box(Modifier.padding(start = 4.dp)) {
        ValueChip("$symbol $name") { open = true }
        // 통화 고르기(2026-11-10): 자료형 판과 같은 모양의 타일. 기호 · 이름 · 코드와 값 예시, 지금 단위는 채운 색과 ✓.
        TilePicker(open, { open = false }, "통화 단위") {
            GraphWire.moneyCodes.chunked(2).forEach { pair ->
                TileRow {
                    pair.forEach { (c, n) ->
                        val (sym, _, ex) = MONEY_INFO[c] ?: Triple("¤", c, "")
                        ChoiceTile(sym, n, ex, c == code, Modifier.weight(1f), tag = c) { open = false; onPick(c) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** 통화 단위: 코드 → (기호, 이름, 값 예시). */
internal val MONEY_INFO = mapOf(
    "KRW" to Triple("₩", "원", "18,000원"),
    "JPY" to Triple("¥", "엔", "1,500엔"),
    "USD" to Triple("$", "달러", "$12.50"),
    "EUR" to Triple("€", "유로", "€9.90"),
    "CNY" to Triple("元", "위안", "88위안"),
)

@Composable
internal fun KindChip(kind: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        val (bg, fg) = when (kind) {
            "parent" -> Paper.parentTag to Paper.parentInk
            "block" -> Color(0xFFEEF4F8) to Paper.accentInk
            else -> Paper.accent.copy(alpha = 0.5f) to Paper.accentInk
        }
        Text(
            kindName(kind) + " ▾",
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.width(60.dp).clip(RoundedCornerShape(8.dp)).background(bg).clickable { open = true }.padding(horizontal = 4.dp, vertical = 6.dp),
        )
        // 자료형 고르기(2026-11-10): 묶음(글자·숫자·그 밖)마다 두 줄 타일. 타일은 기호 · 이름 · 값 예시, 지금 자료형은 채운 색과 ✓.
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(300.dp),
            shape = RoundedCornerShape(14.dp),
            containerColor = Paper.white,
        ) {
            Column(Modifier.padding(horizontal = 10.dp).padding(bottom = 6.dp)) {
                KIND_GROUPS.forEach { (group, kinds) ->
                    Text(group, color = Paper.sub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 6.dp))
                    kinds.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { k -> KindTile(k, k == kind, Modifier.weight(1f)) { open = false; onPick(k) } }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/** 자료형 묶음과 타일 글(기호, 값 예시). */
private val KIND_GROUPS = listOf(
    "글자" to listOf("text", "items", "url"),
    "숫자" to listOf("number", "percent", "score", "money"),
    // 장소는 자료형 판에서 뺐다(2026-11-11): 상위 아래 장소 줄로만 넣는다.
    "그 밖" to listOf("date", "table", "check"),
)
private val KIND_INFO = mapOf(
    "text" to ("Aa" to "헤르만 헤세"),
    "items" to ("≡" to "사과, 배"),
    "url" to ("↗" to "https://…"),
    "number" to ("#" to "320"),
    "percent" to ("%" to "40%"),
    "score" to ("★" to "4.5 / 5"),
    "money" to ("₩" to "18,000원"),
    "date" to ("◷" to "2025/04/03~04/05"),
    "place" to ("⌖" to "경복궁"),
    "table" to ("▦" to "크기 = M"),
    "check" to ("☑" to "네 / 아니요"),
)

@Composable
private fun KindTile(kind: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (icon, example) = KIND_INFO[kind] ?: ("·" to "")
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.clip(shape)
            .background(if (selected) Paper.accent else Paper.white)
            .border(1.dp, if (selected) Paper.accent else Color(0xFFE3E0DB), shape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (selected) Paper.white else Color(0xFFEEF4F8)),
            contentAlignment = Alignment.Center,
        ) { Text(icon, color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(6.dp))
        Column {
            Text(kindName(kind) + if (selected) " ✓" else "", color = if (selected) Paper.accentInk else Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(example, color = Paper.sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Input(
    value: String,
    hint: String,
    onChange: (String) -> Unit,
    style: TextStyle,
    bad: Boolean = false,
    boxed: Boolean = false,
    onFocus: () -> Unit = {},
    /** 예시 글 크기(입력한 글보다 작게 쓸 때). */
    hintSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    /** 적고 나면 칸을 없애 글자만 보이고, 누르면(초점) 칸이 다시 나온다(2026-11-10). */
    soft: Boolean = false,
    /** 날짜 칸: 숫자 키패드, 치는 동안 `/`를 넣는다(2026-11-10). */
    dateTyping: Boolean = false,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
) {
    val shape = RoundedCornerShape(8.dp)
    var focused by remember { mutableStateOf(false) }
    val showBox = boxed && (!soft || focused || bad || value.isBlank())
    val modifier = Modifier.fillMaxWidth()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .then(if (showBox) Modifier.clip(shape).background(Paper.bg).border(1.dp, if (bad) Paper.error else Color(0xFFE3E0DB), shape) else Modifier)
        .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
        .padding(horizontal = if (showBox) 10.dp else if (boxed) 2.dp else 4.dp, vertical = 8.dp)
    val decoration: @Composable (@Composable () -> Unit) -> Unit = { inner ->
        Box {
            if (value.isEmpty()) Text(hint, style = style.copy(color = Color(0xFF8E8A84), fontWeight = FontWeight.Normal, fontSize = if (hintSize == androidx.compose.ui.unit.TextUnit.Unspecified) style.fontSize else hintSize))
            inner()
        }
    }
    if (dateTyping) {
        // `/`를 넣으면 커서가 그 앞에 남지 않도록 늘 끝에 둔다.
        var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
        val shown = if (field.text == value) field else androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))
        BasicTextField(
            value = shown,
            onValueChange = { next ->
                val typed = com.arch.sns.core.domain.rules.Values.typingDate(next.text, adding = next.text.length > shown.text.length)
                field = androidx.compose.ui.text.input.TextFieldValue(typed, androidx.compose.ui.text.TextRange(typed.length))
                if (typed != value) onChange(typed)
            },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(Paper.ink),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            modifier = modifier,
            decorationBox = decoration,
        )
        return
    }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Paper.ink),
        modifier = modifier,
        decorationBox = decoration,
    )
}
