package com.arch.sns.feature.graph

import kotlinx.coroutines.launch
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordTable

/** 새 블록 만들기 화면의 자료형(이 화면에서 값을 바로 적을 수 있는 것). */
internal val NEW_BLOCK_KINDS = listOf(
    "text" to "텍스트",
    "items" to "리스트",
    "choice" to "단일 선택",
    "choices" to "다중 선택",
    "number" to "숫자",
    "percent" to "백분율",
    "money" to "통화",
    "date" to "기간",
    "check" to "체크",
    "score" to "점수",
    "place" to "장소",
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

/** 같은 기록(분류·타이틀·상위) 개수. 없으면 0. */
internal fun sameRecordCount(
    graph: ConnectionGraph,
    keyword: String,
    title: String,
    parentId: String?,
): Int {
    val a = graph.sameRecordOf(keyword, title, parentId) ?: return 0
    return graph.sameRecords(a).size.coerceAtLeast(1)
}

/**
 * 새 칸 자료형과 다른 기존 회차 칸을 바꿀 목록(id → wire).
 * 같은 기록으로 이어져 자료형을 바꿨을 때 발행·저장 전에 일괄(2026-11-18).
 */
internal fun pendingSameRetypes(
    graph: ConnectionGraph,
    keyword: String,
    title: String,
    parentId: String?,
    fields: List<Map<String, Any?>>,
): List<Pair<String, List<Map<String, Any?>>>> {
    val anchor = graph.sameRecordOf(keyword, title, parentId) ?: return emptyList()
    val group = graph.sameRecords(anchor).ifEmpty { listOf(anchor) }
    return group.mapNotNull { b ->
        var wire = b.wire
        var changed = false
        for (f in fields) {
            val key = (f["key"] as? String)?.trim().orEmpty()
            if (key.isEmpty()) continue
            val toKind = GraphWire.kindOf(f)
            val old = wire.firstOrNull { it["key"] == key } ?: continue
            val fromKind = GraphWire.kindOf(old)
            if (fromKind == toKind) continue
            wire = RecordTable.retype(b.copy(wire = wire), RecordTable.Column(key, fromKind), key, toKind) ?: continue
            changed = true
        }
        if (changed) b.id to wire else null
    }
}

/** 양식에서 자료형 바꾸기 확인(2026-11-18). 같은 기록으로 이어진 때. */
data class FormRetypeAsk(
    val index: Int,
    val key: String,
    val fromKind: String,
    val toKind: String,
    val count: Int,
)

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
    /** 자료형 바꾸기 확인 창(같은 기록으로 이어진 때, 2026-11-18). */
    val askRetypeKind: FormRetypeAsk? = null,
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
    /** 기록 색(12-09): [index] null이면 자동. 바로 저장(같은 기록의 모든 회차). */
    fun setRecordColor(keyword: String, title: String, index: Int?) {}
    fun openColor() {}
    fun setTitle(v: String)
    fun setKey(i: Int, v: String)
    fun setText(i: Int, v: String)
    fun setRow(i: Int, value: EditRow)
    fun setKind(i: Int, kind: String)
    /** 자료형 바꾸기 확인(2026-11-18). */
    fun confirmRetypeKind() {}
    fun dismissRetypeKind() {}
    fun setCode(i: Int, code: String)
    fun focus(i: Int?, part: String? = null)
    fun addRow()
    /** 다 채운 줄 하나를 끝에 더한다(물려받은 선택 칸에서 처음 고를 때, 2026-11-18). */
    fun appendRow(row: EditRow) {}
    fun addLink()
    fun removeRow(i: Int)
    /** 항목 순서 바꾸기(2026-11-30): [from] 줄을 [to] 줄 자리로. 둘 다 [EditDraft.rows] 번호. */
    fun moveRow(from: Int, to: Int) {}
    fun pick(i: Int, id: String)
    fun unpick(i: Int, id: String)
    /** 장소 자리에 장소를 고름(2026-11-11): 주소 항목을 채운다. */
    fun setPlace(i: Int, value: EditRow)
    /** 기록 사진(2026-11-10): 고른 사진 더하기(3장까지), 빼기, 대표로. */
    fun addPhotos(locals: List<String>)
    fun removePhoto(id: String)
    fun makeCover(id: String)
}

/**
 * 타이틀 자동 채움(2026-12-08): 상위를 고르고 타이틀을 비워 두면 상위 타이틀을 쓴다.
 * 예: `@맛집 흑돼지집` 아래 `@냉면`의 타이틀은 `흑돼지집`. 집 이름을 메뉴마다 또 적지 않게.
 */
internal fun EditDraft.parentTitleFor(graph: ConnectionGraph): String? =
    rows.firstOrNull { it.kind == "parent" }?.targets?.firstOrNull()?.let { graph.byId[it]?.title }?.takeIf { it.isNotBlank() }

/** 기록 색 바로 저장(12-09): 화면에 먼저 보이고 저장소에. */
internal fun saveRecordColor(repo: com.arch.sns.core.domain.graph.GraphRepository, scope: kotlinx.coroutines.CoroutineScope, keyword: String, title: String, index: Int?) {
    if (keyword.isBlank() || title.isBlank()) return
    val key = GraphColors.recordKey(keyword, title)
    GraphColors.recordAssigned = if (index == null) GraphColors.recordAssigned - key else GraphColors.recordAssigned + (key to index)
    scope.launch { repo.setRecordColor(key, index) }
}
