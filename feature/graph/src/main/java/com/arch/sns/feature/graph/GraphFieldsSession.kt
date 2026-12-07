package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.FieldDefs
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.ScopeFields
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** 자료형 추가·관리 동작(docs/spec/scope-fields.md). [GraphViewModel]이 상태·저장을 넘긴다. */
internal class GraphFieldsSession(
    private val state: MutableStateFlow<GraphUiState>,
    private val saveCell: (String, List<Map<String, Any?>>) -> Unit,
    private val showToast: (String) -> Unit,
) {
    /** 꾹 설정 → 자료형 관리(목록) 먼저. 추가는 관리 화면의 +(2026-11-19). */
    fun open(id: String) {
        val b = state.value.graph.byId[id] ?: return
        if (!state.value.canEdit(b)) {
            showToast("편집 권한이 없어요")
            return
        }
        state.update { it.copy(fields = id, fieldsPage = true) }
    }

    fun setPage(page: Boolean) = state.update { it.copy(fieldsPage = page) }

    fun close() = state.update { it.copy(fields = null, fieldsPage = false) }

    /** 칸 정의 하나를 기록 끝에 더한다. 이름 문제면 그 까닭(저장 안 함). */
    fun add(blockId: String, def: Map<String, Any?>): String? {
        val b = state.value.graph.byId[blockId] ?: return "기록을 찾지 못했어요"
        FieldDefs.nameProblem(b.wire, def["key"] as? String ?: "")?.let { return it }
        saveCell(blockId, b.wire + def)
        showToast("자료형을 추가했어요")
        return null
    }

    /**
     * 칸 고치기: [old] 칸을 [def]로(값은 남기고 빠진 옵션 값만 지움). 이름이 바뀌고 하위에서도 쓰면 자손 값 칸 이름도 함께.
     */
    fun edit(blockId: String, old: String, def: Map<String, Any?>): String? {
        val g = state.value.graph
        val b = g.byId[blockId] ?: return "기록을 찾지 못했어요"
        val name = (def["key"] as? String).orEmpty()
        FieldDefs.nameProblem(b.wire, name, except = old)?.let { return it }
        val wire = b.wire.map { f -> if ((f["key"] as? String) == old) FieldDefs.editDef(f, def) else f }
        if (name != old) {
            val renamed = ScopeFields.renameAcross(g, b, old, name)
            renamed.forEach { (id, w) -> if (id != blockId) saveCell(id, w) }
        }
        saveCell(blockId, wire)
        return null
    }

    fun delete(blockId: String, key: String) {
        val b = state.value.graph.byId[blockId] ?: return
        saveCell(blockId, b.wire.filterNot { (it["key"] as? String) == key })
        showToast("'$key' 칸을 지웠어요")
    }

    fun reorder(blockId: String, key: String, to: Int) {
        val b = state.value.graph.byId[blockId] ?: return
        val next = FieldDefs.reorder(b.wire, key, to)
        if (next != b.wire) saveCell(blockId, next)
    }

    /**
     * 칸 정의를 다른 기록으로 옮기거나([move]) 복사. 같은 이름이 있고 [overwrite]가 아니면 false(덮어쓸지 물어야 함).
     * 덮어쓰면 대상 칸의 값은 남기고 정의만 바꾼다. 옮기면 원래 기록에는 값만 남긴다(값이 없으면 칸을 뺀다).
     */
    fun send(fromId: String, toId: String, key: String, move: Boolean, overwrite: Boolean): Boolean {
        val g = state.value.graph
        val from = g.byId[fromId] ?: return true
        val to = g.byId[toId] ?: return true
        if (!state.value.canEdit(to)) {
            showToast("편집 권한이 없어요")
            return true
        }
        val moving = from.wire.firstOrNull { (it["key"] as? String) == key } ?: return true
        val existing = to.wire.firstOrNull { (it["key"] as? String) == key }
        if (existing != null && !overwrite) return false
        val def = GraphWire.copyFieldDef(moving, key)
        val target = if (existing == null) to.wire + def
        else to.wire.map { f -> if ((f["key"] as? String) == key) FieldDefs.editDef(f, def) else f }
        saveCell(toId, target)
        if (move) {
            val v = moving["value"]
            val kept = v != null && !(v is List<*> && v.isEmpty())
            val kind = GraphWire.kindOf(moving)
            saveCell(fromId, from.wire.mapNotNull { f ->
                if ((f["key"] as? String) != key) f
                else if (kept) GraphWire.field(key, kind, v) else null
            })
        }
        showToast(if (move) "'$key' 칸을 ${to.title}(으)로 옮겼어요" else "'$key' 칸을 ${to.title}에 복사했어요")
        return true
    }
}
