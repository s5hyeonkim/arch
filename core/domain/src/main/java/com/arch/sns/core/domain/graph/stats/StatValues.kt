package com.arch.sns.core.domain.graph.stats

import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire

/** 통계에서 쓸 항목 하나의 모양: 이름, 자료형, 단위(통화 코드·점수 만점). */
data class StatField(val key: String, val kind: String, val unit: String = "")

/** 기록의 저장된 칸(wire)에서 통계용 값을 꺼낸다. 링크·상위 칸은 보지 않는다. */
object StatValues {
    private val skip = setOf("parent", "block", "table", "")

    private fun unitOf(f: Map<String, Any?>): String = when (GraphWire.kindOf(f)) {
        "money" -> GraphWire.moneyCode(f)
        "score" -> (GraphWire.typeInt(f, "max") ?: 5).toString()
        else -> ""
    }

    /** 기록들에 나온 항목(이름·자료형·단위가 같으면 하나), 처음 나온 순서. */
    fun fields(blocks: List<GraphBlock>): List<StatField> {
        val out = LinkedHashSet<StatField>()
        for (b in blocks) for (f in b.wire) {
            val kind = GraphWire.kindOf(f)
            val key = f["key"] as? String ?: continue
            if (kind in skip) continue
            out += StatField(key, kind, unitOf(f))
        }
        return out.toList()
    }

    private fun raw(b: GraphBlock, field: StatField): Any? =
        b.wire.firstOrNull { it["key"] == field.key && GraphWire.kindOf(it) == field.kind && unitOf(it) == field.unit }?.get("value")

    /** 숫자 값(통화·점수·숫자·백분율). 없으면 null. */
    fun number(b: GraphBlock, field: StatField): Double? = (raw(b, field) as? Number)?.toDouble()

    /** 세는 값의 값들: 리스트는 항목들, 텍스트는 한 개, 체크는 "네"/"아니요". 없으면 null. */
    fun values(b: GraphBlock, field: StatField): List<String>? = when (val v = raw(b, field)) {
        null -> null
        is List<*> -> v.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }.takeIf { it.isNotEmpty() }
        is Boolean -> listOf(if (v) "네" else "아니요")
        is String -> v.trim().takeIf { it.isNotEmpty() }?.let { listOf(it) }
        else -> null
    }

    /** 리스트 그대로(크기용). 리스트 자료형이 아니면 null. */
    fun list(b: GraphBlock, field: StatField): List<String>? =
        if (field.kind != "items" && field.kind != "choices") null else (raw(b, field) as? List<*>)?.mapNotNull { it as? String }

    /** 기간 글자. */
    fun period(b: GraphBlock, field: StatField): String? = (raw(b, field) as? String)?.takeIf { it.isNotBlank() }
}
