package com.arch.sns.core.domain.graph

/**
 * 서버 블록 문서(db.md `blocks`) ↔ [GraphBlock]. 순수 함수라 테스트할 수 있다.
 * 칸 모양은 {key, type: {kind, …}, value}. 링크 칸은 block(한 칸에 하나 또는 목록)과 parent(하나).
 */
object GraphWire {

    fun block(id: String, data: Map<String, Any?>, createdAt: Long, updatedAt: Long, mine: Boolean = true): GraphBlock {
        @Suppress("UNCHECKED_CAST")
        val wire = (data["fields"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> }.orEmpty()
        var parentId: String? = (data["parentId"] as? String)?.takeIf { it.isNotBlank() }
        var parentKey: String? = null
        val links = mutableListOf<GraphLink>()
        val fields = mutableListOf<GraphField>()
        for (f in wire) {
            val key = f["key"] as? String ?: continue
            when (kindOf(f)) {
                "parent" -> {
                    parentKey = key
                    if (parentId == null) parentId = refsOf(f["value"]).firstOrNull()?.get("blockId") as? String
                }
                "block" -> {
                    val refs = refsOf(f["value"])
                    links += GraphLink(
                        key = key,
                        targetIds = refs.mapNotNull { it["blockId"] as? String },
                        label = refs.mapNotNull { it["label"] as? String }.joinToString(", "),
                    )
                }
                else -> fields += GraphField(key, valueText(f))
            }
        }
        return GraphBlock(
            id = id,
            keyword = data["keyword"] as? String ?: "",
            title = data["title"] as? String ?: "",
            archiveNo = (data["archiveNo"] as? Number)?.toInt(),
            parentId = parentId,
            parentKey = parentKey,
            links = links,
            fields = fields,
            createdAt = createdAt,
            updatedAt = updatedAt,
            wire = wire,
            mine = mine,
        )
    }

    fun kindOf(field: Map<String, Any?>): String = ((field["type"] as? Map<*, *>)?.get("kind") as? String).orEmpty()

    /** 링크 칸 값: 객체 하나, 목록, 글자 모두 목록으로. */
    fun refsOf(value: Any?): List<Map<String, Any?>> {
        @Suppress("UNCHECKED_CAST")
        fun one(v: Any?): Map<String, Any?>? = when (v) {
            is Map<*, *> -> v as Map<String, Any?>
            is String -> if (v.isBlank()) null else mapOf("label" to v)
            else -> null
        }
        return when (value) {
            is List<*> -> value.mapNotNull { one(it) }
            else -> listOfNotNull(one(value))
        }
    }

    /** 보여 줄 값 글자. */
    fun valueText(field: Map<String, Any?>): String {
        val type = field["type"] as? Map<*, *>
        val v = field["value"] ?: return ""
        return when (kindOf(field)) {
            "items" -> (v as? List<*>)?.joinToString(", ") { it.toString() } ?: v.toString()
            "percent" -> "${num(v)}%"
            "number" -> num(v)
            "score" -> "${num(v)} / ${(type?.get("max") as? Number)?.toInt() ?: 5}"
            "money" -> "${grouped(v)}${unit(type?.get("code") as? String)}"
            "table" -> (v as? List<*>)?.mapNotNull { it as? Map<*, *> }?.joinToString(", ") { "${it["k"]}=${it["v"]}" } ?: v.toString()
            "place" -> ((v as? Map<*, *>)?.get("name") as? String) ?: v.toString()
            else -> v.toString()
        }
    }

    /** 편집 칸에서 글자로 바로 고칠 수 있는 자료형. 나머지는 원본을 그대로 돌려보낸다. */
    val editableKinds = setOf("text", "url", "items", "number", "percent")

    /** 편집한 글자를 서버 값으로. 숫자가 아니면 null(칸 오류). */
    fun valueFromText(kind: String, text: String): Any? = when (kind) {
        "items" -> text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        "number" -> text.trim().replace(",", "").toDoubleOrNull()
        "percent" -> text.trim().removeSuffix("%").trim().toDoubleOrNull()
        else -> text.trim()
    }

    fun field(key: String, kind: String, value: Any?): Map<String, Any?> =
        mapOf("key" to key, "type" to mapOf("kind" to kind), "value" to value)

    /** 링크 칸 값 하나. */
    fun ref(target: GraphBlock): Map<String, Any?> =
        mapOf("label" to "@${target.keyword} ${target.title}", "blockId" to target.id)

    /** 블록 자료형 칸(한 칸에 10개까지). */
    fun linkField(key: String, targets: List<GraphBlock>, label: String = ""): Map<String, Any?> {
        val refs = targets.take(10).map { ref(it) }
        val value: Any? = when {
            refs.isEmpty() -> label.trim().takeIf { it.isNotEmpty() }?.let { mapOf("label" to it) }
            refs.size == 1 -> refs[0]
            else -> refs
        }
        return field(key, "block", value)
    }

    /** 상위 자료형 칸(하나). */
    fun parentField(key: String, target: GraphBlock?, label: String = ""): Map<String, Any?> =
        field(key, "parent", target?.let { ref(it) } ?: label.trim().takeIf { it.isNotEmpty() }?.let { mapOf("label" to it) })

    private fun num(v: Any?): String {
        val d = (v as? Number)?.toDouble() ?: return v.toString()
        return if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString() else d.toString()
    }

    private fun grouped(v: Any?): String {
        val n = (v as? Number)?.toLong() ?: return v.toString()
        return "%,d".format(n)
    }

    private fun unit(code: String?): String = when (code) {
        "KRW", null -> "원"
        "JPY" -> "엔"
        "USD" -> "달러"
        "EUR" -> "유로"
        "CNY" -> "위안"
        else -> " $code"
    }
}
