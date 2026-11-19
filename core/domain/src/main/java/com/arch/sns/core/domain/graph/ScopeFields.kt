package com.arch.sns.core.domain.graph

/**
 * 모음 공통 선택(2026-11-18, docs/spec/scope-fields.md).
 * 부모 wire에 `choice`/`choices` + `scope=subtree`를 두고 자손이 값을 고른다.
 * 화면(꾹·설정)은 이후. 여기는 열 속성 읽기와 **모음 자리 옮기기·충돌** 계획만.
 */
object ScopeFields {
    const val SCOPE_RECORD = "record"
    const val SCOPE_SUBTREE = "subtree"

    val choiceKinds = setOf("choice", "choices")

    /** 이름 충돌 때 선택(명세 표). */
    enum class ConflictPick {
        /** 옮기는 칸의 자료형·후보로. */
        UseMoving,
        /** 대상에 있던 칸 유지, 옮기지 않음. */
        UseExisting,
        /** 한쪽 이름을 바꿔 공존. [renameMoving]이면 옮기는 쪽 새 이름. */
        RenameBoth,
    }

    data class MovePlan(
        val fromId: String,
        val toId: String,
        val key: String,
        /** 대상에 같은 이름 칸이 있어 선택이 필요할 때. */
        val needsPick: Boolean,
        val sameKind: Boolean,
        val existingKind: String?,
        val movingKind: String,
        /** 고른 뒤(또는 충돌 없을 때) 적용할 결과. null이면 아직 선택 전·또는 UseExisting. */
        val apply: Apply?,
    )

    data class Apply(
        val removeFromSource: Boolean,
        /** 대상 wire에 넣을 칸(정의). 값 칸이 아님. */
        val fieldOnTarget: Map<String, Any?>,
        /** RenameBoth일 때 대상에 남겨 둘 기존 칸(이름만 바꿨으면 여기). 보통 null. */
        val keepExistingAs: Map<String, Any?>? = null,
    )

    fun isSubtree(field: Map<String, Any?>): Boolean =
        GraphWire.scopeOf(field) == SCOPE_SUBTREE && GraphWire.kindOf(field) in choiceKinds

    /**
     * [from] 기록의 [key] 칸을 [to]로 옮기는 계획.
     * [pick]이 없고 충돌이면 [needsPick]=true·[apply]=null.
     * [RenameBoth]면 [renameMoving]에 새 키(비어 있으면 실패처럼 apply null).
     */
    fun planMove(
        from: GraphBlock,
        to: GraphBlock,
        key: String,
        pick: ConflictPick? = null,
        renameMoving: String? = null,
    ): MovePlan? {
        val moving = from.wire.firstOrNull { (it["key"] as? String) == key } ?: return null
        val kind = GraphWire.kindOf(moving)
        if (kind !in choiceKinds) return null
        val existing = to.wire.firstOrNull { (it["key"] as? String) == key }
        if (existing == null) {
            return MovePlan(
                fromId = from.id,
                toId = to.id,
                key = key,
                needsPick = false,
                sameKind = true,
                existingKind = null,
                movingKind = kind,
                apply = Apply(
                    removeFromSource = true,
                    fieldOnTarget = GraphWire.copyFieldDef(moving, key),
                ),
            )
        }
        val existingKind = GraphWire.kindOf(existing)
        val sameKind = existingKind == kind
        if (pick == null) {
            return MovePlan(
                fromId = from.id,
                toId = to.id,
                key = key,
                needsPick = true,
                sameKind = sameKind,
                existingKind = existingKind,
                movingKind = kind,
                apply = null,
            )
        }
        val apply = when (pick) {
            ConflictPick.UseExisting -> null
            ConflictPick.UseMoving -> Apply(
                removeFromSource = true,
                fieldOnTarget = GraphWire.copyFieldDef(moving, key),
            )
            ConflictPick.RenameBoth -> {
                if (!sameKind) null
                else {
                    val newKey = renameMoving?.trim().orEmpty()
                    if (newKey.isEmpty() || newKey == key) null
                    else if (to.wire.any { (it["key"] as? String) == newKey }) null
                    else Apply(
                        removeFromSource = true,
                        fieldOnTarget = GraphWire.copyFieldDef(moving, newKey),
                        keepExistingAs = null,
                    )
                }
            }
        }
        return MovePlan(
            fromId = from.id,
            toId = to.id,
            key = key,
            needsPick = false,
            sameKind = sameKind,
            existingKind = existingKind,
            movingKind = kind,
            apply = apply,
        )
    }

    /**
     * [owner]와 그 조상 중, [key]의 subtree 선택 정의(가장 가까운 조상 우선).
     * [owner] 자신에 있으면 그걸 씀.
     */
    fun nearestSubtreeDef(
        graph: ConnectionGraph,
        owner: GraphBlock,
        key: String,
    ): Pair<GraphBlock, Map<String, Any?>>? {
        var cur: GraphBlock? = owner
        while (cur != null) {
            val f = cur.wire.firstOrNull { (it["key"] as? String) == key && isSubtree(it) }
            if (f != null) return cur to f
            cur = cur.parentId?.let { graph.byId[it] }
        }
        return null
    }
    /**
     * [from]과 그 조상에서 자손이 쓸 수 있는 subtree 선택 정의(가까운 쪽 우선, 이름마다 하나).
     * 새 하위 기록 양식에서 [from]은 고른 상위 기록.
     */
    fun inheritedDefs(graph: ConnectionGraph, from: GraphBlock?): List<Pair<GraphBlock, Map<String, Any?>>> {
        val out = linkedMapOf<String, Pair<GraphBlock, Map<String, Any?>>>()
        var cur: GraphBlock? = from
        var hops = 0
        while (cur != null && hops < 16) {
            for (f in cur.wire) {
                val k = (f["key"] as? String)?.trim().orEmpty()
                if (k.isNotEmpty() && isSubtree(f) && k !in out) out[k] = cur to f
            }
            cur = cur.parentId?.let { graph.byId[it] }
            hops++
        }
        return out.values.toList()
    }

    /**
     * [owner] 기록의 [key] 선택 칸이 쓸 정의: 자기 칸에 옵션이 있으면 그 칸, 없으면 가장 가까운 조상의 subtree 칸.
     */
    fun defFor(graph: ConnectionGraph, owner: GraphBlock, key: String): Map<String, Any?>? =
        defFor(owner, key) { graph.byId[it] }

    /** [defFor]와 같고, 기록 찾기만 [lookup]으로(표처럼 그래프 대신 id로 찾을 때). */
    fun defFor(owner: GraphBlock, key: String, lookup: (String) -> GraphBlock?): Map<String, Any?>? {
        val own = owner.wire.firstOrNull { (it["key"] as? String) == key && GraphWire.kindOf(it) in choiceKinds }
        if (own != null && GraphWire.optionsOf(own).isNotEmpty()) return own
        var cur = owner.parentId?.let(lookup)
        var hops = 0
        while (cur != null && hops < 16) {
            cur.wire.firstOrNull { (it["key"] as? String) == key && isSubtree(it) }?.let { return it }
            cur = cur.parentId?.let(lookup)
            hops++
        }
        return own
    }

    /** 선택 칸 값 목록(단일은 하나, 다중은 여럿). 그 밖은 빈 목록. */
    fun picked(field: Map<String, Any?>): List<String> = when (val v = field["value"]) {
        is List<*> -> v.mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }
        is String -> listOfNotNull(v.takeIf { it.isNotBlank() })
        else -> emptyList()
    }

    /**
     * subtree 칸 이름 바꾸기(2026-11-18): 주인과, 그 아래에서 같은 이름 값을 쓰는 자손 칸 이름을 함께 바꾼다.
     * 자손이 같은 이름의 자기 subtree 정의를 가지면 그 가지는 건드리지 않는다. 결과는 바뀐 기록 id → 새 칸 목록.
     */
    fun renameAcross(graph: ConnectionGraph, owner: GraphBlock, old: String, new: String): Map<String, List<Map<String, Any?>>> {
        val to = new.trim()
        if (to.isEmpty() || to == old) return emptyMap()
        fun renamed(b: GraphBlock) = b.wire.map { f -> if ((f["key"] as? String) == old) f + ("key" to to) else f }
        val out = linkedMapOf(owner.id to renamed(owner))
        val def = owner.wire.firstOrNull { (it["key"] as? String) == old }
        if (def == null || !isSubtree(def)) return out
        val stack = ArrayDeque(graph.children[owner.id].orEmpty())
        while (stack.isNotEmpty()) {
            val c = stack.removeFirst()
            val f = c.wire.firstOrNull { (it["key"] as? String) == old }
            if (f != null && isSubtree(f)) continue
            if (f != null) out[c.id] = renamed(c)
            stack.addAll(graph.children[c.id].orEmpty())
        }
        return out
    }
}
