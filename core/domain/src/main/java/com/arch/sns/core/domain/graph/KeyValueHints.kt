package com.arch.sns.core.domain.graph

/**
 * 키·값 입력 도움(2026-11-10). 기기에 있는 내 기록에서 찾는다(서버에 묻지 않음).
 * - 키 자동완성: 전에 쓴 키와 그 자료형. 같은 종류에서 쓴 키가 먼저.
 * - 값 자동완성: 그 키에 전에 적은 값(텍스트·리스트·장소).
 * - `키: 값` 한 번에: 키 칸에 콜론을 치면 나눈다.
 */
object KeyValueHints {
    /** 키 후보. [field]는 가장 최근에 그 키로 저장된 칸(자료형·통화·만점·표 크기를 따른다). */
    data class KeySuggestion(val key: String, val kind: String, val field: Map<String, Any?>, val sameKeyword: Boolean, val uses: Int)

    /** 값 후보. 장소면 [place]에 고른 장소(이름·주소·카카오 id …). */
    data class ValueSuggestion(val text: String, val uses: Int, val place: Map<String, Any?>? = null)

    private val skipKinds = setOf("parent", "block")

    fun keySuggestions(graph: ConnectionGraph, keyword: String, typed: String, exclude: Set<String>, limit: Int = 3): List<KeySuggestion> {
        val q = ConnectionGraph.normalize(typed)
        data class Acc(var field: Map<String, Any?>, var at: Long, var uses: Int, var same: Boolean)
        val acc = LinkedHashMap<String, Acc>()
        for (b in graph.blocks) for (f in b.wire) {
            val key = f["key"] as? String ?: continue
            val kind = GraphWire.kindOf(f)
            if (kind in skipKinds || key in exclude) continue
            if (q.isNotEmpty() && !ConnectionGraph.normalize(key).contains(q)) continue
            val a = acc.getOrPut(key) { Acc(f, b.updatedAt, 0, false) }
            a.uses++
            if (b.keyword == keyword) a.same = true
            if (b.updatedAt >= a.at) { a.at = b.updatedAt; a.field = f }
        }
        return acc.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Acc>> { it.value.same }
                    .thenByDescending { q.isNotEmpty() && ConnectionGraph.normalize(it.key).startsWith(q) }
                    .thenByDescending { it.value.uses }
                    .thenByDescending { it.value.at },
            )
            .take(limit)
            .map { (k, a) -> KeySuggestion(k, GraphWire.kindOf(a.field), a.field, a.same, a.uses) }
    }

    /**
     * 값 후보: [key]·[kind]가 같은 칸에 전에 적은 값. 리스트는 항목 하나씩, [typed]가 리스트면 마지막 쉼표 뒤 글자로 찾는다.
     * 지금 칸 값과 같은 것은 뺀다. 많이 쓴 순(같으면 최근)으로 3개까지(2026-11-10).
     */
    fun valueSuggestions(graph: ConnectionGraph, key: String, kind: String, typed: String, limit: Int = 3): List<ValueSuggestion> {
        if (kind != "text" && kind != "items" && kind != "place") return emptyList()
        val k = key.trim()
        if (k.isEmpty()) return emptyList()
        val already = if (kind == "items") typed.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet() else emptySet()
        val query = ConnectionGraph.normalize(if (kind == "items") typed.substringAfterLast(',') else typed)
        data class Acc(var uses: Int, var at: Long, var place: Map<String, Any?>?)
        val acc = LinkedHashMap<String, Acc>()
        for (b in graph.blocks) for (f in b.wire) {
            if (f["key"] != k || GraphWire.kindOf(f) != kind) continue
            val values: List<Pair<String, Map<String, Any?>?>> = when (val v = f["value"]) {
                is List<*> -> v.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let { s -> s to null } }
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    val m = v as Map<String, Any?>
                    listOfNotNull((m["name"] as? String)?.let { it to m.takeIf { p -> p["kakaoId"] != null } })
                }
                null -> emptyList()
                else -> listOfNotNull(v.toString().trim().takeIf(String::isNotEmpty)?.let { it to null })
            }
            for ((text, place) in values) {
                if (text in already) continue
                if (query.isNotEmpty() && !ConnectionGraph.normalize(text).contains(query)) continue
                val a = acc.getOrPut(text) { Acc(0, b.updatedAt, place) }
                a.uses++
                if (b.updatedAt >= a.at) { a.at = b.updatedAt; if (place != null) a.place = place }
            }
        }
        val exact = ConnectionGraph.normalize(typed.trim())
        return acc.entries
            .filter { kind == "items" || ConnectionGraph.normalize(it.key) != exact }
            .sortedWith(compareByDescending<Map.Entry<String, Acc>> { it.value.uses }.thenByDescending { it.value.at })
            .take(limit)
            .map { (t, a) -> ValueSuggestion(t, a.uses, a.place) }
    }

    /** 리스트 칸에서 후보를 고르면 마지막 쉼표 뒤 글자를 그 항목으로 바꾼다. */
    fun applyItem(current: String, item: String): String {
        val head = current.substringBeforeLast(',', missingDelimiterValue = "").trim()
        return if (head.isEmpty()) "$item, " else "$head, $item, "
    }

    /** 키 칸에 친 `저자: 헤르만 헤세`를 키와 값으로. 콜론이 없거나 키가 비면 null. */
    fun splitKeyValue(text: String): Pair<String, String>? {
        val i = text.indexOf(':').takeIf { it >= 0 } ?: text.indexOf('：').takeIf { it >= 0 } ?: return null
        val key = text.substring(0, i).trim()
        if (key.isEmpty()) return null
        return key to text.substring(i + 1).trim()
    }
}
