package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.GraphWriteResult

/** 서버 블록 → 편집 줄. 새 기록·편집이 같이 쓴다. */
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
        // 테이블 폐기(2026-11-18): 편집·저장은 텍스트로.
        "table" -> EditRow(key, "text", text = GraphWire.valueText(f))
        // 단일·다중 선택(2026-11-18): 고른 값. 칸 정의(옵션·색)는 original에 둔다.
        "choice", "choices" -> EditRow(
            key, kind, original = f,
            picked = when (val v = f["value"]) { is List<*> -> v.mapNotNull { it as? String }; is String -> listOf(v); else -> emptyList() },
        )
        "money" -> EditRow(key, kind, text = (f["value"] as? Number)?.toDouble()?.let { d -> if (d == Math.floor(d)) d.toLong().toString() else d.toString() } ?: "", code = GraphWire.moneyCode(f))
        else -> EditRow(key, kind, text = GraphWire.valueText(f), original = f)
    }
}.let { rows -> rows.filter { it.kind == "parent" } + rows.filter { it.kind != "parent" } }

/** 서버 오류가 가리키는 칸(errorKey). 칸으로 정할 수 없는 서버 문제면 null(알림 창). */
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

/** 저장 직전 정리 결과. 새 기록·편집이 같이 쓴다. */
sealed class DraftSavePrep {
    data class Err(val key: String?, val message: String) : DraftSavePrep()
    data class Ready(
        val draft: EditDraft,
        val fields: List<Map<String, Any?>>,
        val parentId: String?,
    ) : DraftSavePrep()
}

/**
 * 저장 직전 공통 정리·검사(상위 후보, 사진, 빈 줄, 힌트 채움, [problemOf], wire).
 * 단계 한도·이름 겹침·같은 기록 물음은 호출 쪽이 이어서 본다.
 */
fun prepareSave(
    draft: EditDraft,
    graph: ConnectionGraph,
    fillHints: Boolean = false,
    dropBlank: Boolean = false,
    dropEmptyPlace: Boolean = false,
): DraftSavePrep {
    val slot = draft.rows.firstOrNull { it.kind == "parent" }
    if (slot != null && slot.targets.isEmpty() && slot.text.isNotBlank()) {
        return DraftSavePrep.Err(PARENT_SLOT, "상위 기록은 후보에서 골라 주세요")
    }
    draft.photoProblem()?.let { return DraftSavePrep.Err(PHOTOS_SLOT, it) }
    val cleaned = draft.copy(
        rows = draft.rows.mapNotNull { r ->
            when {
                dropBlank && isBlankRow(r) -> null
                fillHints && r.kind != "parent" && r.text.isBlank() && r.hint.isNotBlank() && r.kind in HINT_FILL_KINDS ->
                    r.copy(text = r.hint)
                r.kind != "parent" -> r
                r.targets.isEmpty() -> null
                r.key.isBlank() -> r.copy(key = graph.byId[r.targets.first()]?.keyword ?: "상위")
                else -> r
            }
        },
    )
    problemOf(cleaned)?.let { (k, m) -> return DraftSavePrep.Err(k ?: PARENT_SLOT, m) }
    val parentId = cleaned.rows.firstOrNull { it.kind == "parent" }?.targets?.firstOrNull()
    val rows = if (dropEmptyPlace) cleaned.rows.filterNot { it.isEmptyPlaceSlot } else cleaned.rows
    return DraftSavePrep.Ready(cleaned, rows.mapNotNull { wireOf(it, graph) }, parentId)
}

fun wireOf(r: EditRow, graph: ConnectionGraph): Map<String, Any?>? {
    val key = r.key.trim()
    return when (r.kind) {
        "parent" -> GraphWire.parentField(key, r.targets.firstOrNull()?.let { graph.byId[it] }, r.text)
        "block" -> GraphWire.linkField(key, r.targets.mapNotNull { graph.byId[it] }, r.text)
        "score" -> mapOf("key" to key, "type" to mapOf("kind" to "score", "max" to r.max), "value" to r.text.trim().toDoubleOrNull())
        "place" -> GraphWire.field(key, "place", r.place ?: r.text.trim().takeIf { it.isNotEmpty() }?.let { mapOf("name" to it) })
        "money" -> GraphWire.moneyField(key, r.code, if (r.text.isBlank()) null else GraphWire.moneyFromText(r.code, r.text))
        "check" -> GraphWire.field(key, "check", GraphWire.checkOf(r.text))
        "choice", "choices" -> (r.original?.let { GraphWire.copyFieldDef(it, key) } ?: GraphWire.field(key, r.kind, null)) +
            ("value" to if (r.kind == "choice") r.picked.firstOrNull() else r.picked)
        in GraphWire.editableKinds -> GraphWire.field(key, r.kind, if (r.text.isBlank()) null else GraphWire.valueFromText(r.kind, r.text))
        else -> r.original?.let { it + ("key" to key) }
    }
}
