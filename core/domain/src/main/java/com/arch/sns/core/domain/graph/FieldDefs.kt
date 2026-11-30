package com.arch.sns.core.domain.graph

/**
 * 자료형 추가·관리 화면이 쓰는 칸 정의(2026-11-18, docs/spec/scope-fields.md "자료형 추가").
 * 값 없는 칸 정의를 만들고, 목록 한 줄 요약을 만든다. 순수 함수.
 */
object FieldDefs {
    data class Kind(val code: String, val label: String, val mark: String)

    /** 추가 시트 타일 순서. */
    val addable = listOf(
        Kind("text", "텍스트", "Aa"),
        Kind("number", "숫자", "12"),
        Kind("money", "금액", "₩"),
        Kind("score", "점수", "★"),
        Kind("date", "날짜", "◷"),
        Kind("check", "체크", "☑"),
        Kind("choice", "단일 선택", "◉"),
        Kind("choices", "다중 선택", "▣"),
    )

    private val others = mapOf(
        "url" to Kind("url", "링크 주소", "↗"),
        "items" to Kind("items", "목록", "≡"),
        "percent" to Kind("percent", "퍼센트", "%"),
        "place" to Kind("place", "장소", "⌖"),
        "table" to Kind("table", "표", "▦"),
    )

    fun kindOf(code: String): Kind = addable.firstOrNull { it.code == code } ?: others[code] ?: Kind(code, code, "·")

    /** 관리 목록에 보일 칸(상위·기록 링크는 뺀다). */
    fun managed(wire: List<Map<String, Any?>>): List<Map<String, Any?>> =
        wire.filter { GraphWire.kindOf(it) !in setOf("parent", "block") && !(it["key"] as? String).isNullOrBlank() }

    /** 이름이 비었거나 이미 있으면 그 까닭. */
    fun nameProblem(wire: List<Map<String, Any?>>, name: String, except: String? = null): String? {
        val n = name.trim()
        if (n.isEmpty()) return "이름을 적어 주세요"
        if (n.length > 20) return "이름은 20자까지예요"
        if (wire.any { val k = (it["key"] as? String)?.trim(); k == n && k != except }) return "같은 이름이 있어요"
        return null
    }

    /**
     * URL 칸 자동 이름(2026-11-20): 화면에서는 이름을 받지 않고 `URL` · `URL2` · `URL3`….
     * CSV는 열 이름을 그대로 쓴다.
     */
    fun nextUrlKey(used: Iterable<String>): String {
        val set = used.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if ("URL" !in set) return "URL"
        var n = 2
        while ("URL$n" in set) n++
        return "URL$n"
    }

    /**
     * 새 칸 정의(값 비움). [options]·[colors]·[subtree]는 선택 칸만, [code]는 금액만, [max]는 점수만.
     */
    fun newDef(
        name: String,
        kind: String,
        options: List<String> = emptyList(),
        colors: Map<String, String> = emptyMap(),
        subtree: Boolean = false,
        code: String = "KRW",
        max: Int = 5,
    ): Map<String, Any?> {
        val key = name.trim()
        return when (kind) {
            "choice", "choices" -> GraphWire.choiceField(key, options, multi = kind == "choices", subtree = subtree, colors = colors)
            "money" -> GraphWire.moneyField(key, code, null)
            "score" -> mapOf("key" to key, "type" to mapOf("kind" to "score", "max" to max), "value" to null)
            else -> GraphWire.field(key, kind, null)
        }
    }

    /** 칸 정의만 바꾸고 값은 둔다(이름·옵션·색·하위 사용 고치기). 선택 칸에서 빠진 옵션 값은 지운다. */
    fun editDef(field: Map<String, Any?>, newDef: Map<String, Any?>): Map<String, Any?> {
        val kind = GraphWire.kindOf(newDef)
        val v = field["value"]
        val opts = GraphWire.optionsOf(newDef).toSet()
        val value = when (kind) {
            "choice" -> (v as? String)?.takeIf { it in opts }
            "choices" -> (v as? List<*>)?.mapNotNull { it as? String }?.filter { it in opts }
            else -> v
        }
        return newDef + ("value" to value)
    }

    /** 관리 목록 둘째 줄. 옵션은 셋까지 보이고 `외 N개`. */
    fun summary(field: Map<String, Any?>): String = when (GraphWire.kindOf(field)) {
        "choice", "choices" -> {
            val o = GraphWire.optionsOf(field)
            val head = if (o.isEmpty()) "옵션 없음" else o.take(3).joinToString(", ") + if (o.size > 3) " 외 ${o.size - 3}개" else ""
            head + if (ScopeFields.isSubtree(field)) "  하위기록도 사용" else ""
        }
        "money" -> "기본 " + (GraphWire.moneyCodes.firstOrNull { it.first == GraphWire.moneyCode(field) }?.second ?: GraphWire.moneyCode(field))
        "score" -> "${GraphWire.typeInt(field, "max") ?: 5}점 만점"
        else -> kindOf(GraphWire.kindOf(field)).label
    }

    /** 칸 순서 바꾸기: [key]를 [to] 자리로(관리 목록 기준). 상위·링크 칸 자리는 그대로. */
    fun reorder(wire: List<Map<String, Any?>>, key: String, to: Int): List<Map<String, Any?>> {
        val list = managed(wire).toMutableList()
        val from = list.indexOfFirst { it["key"] == key }
        if (from < 0) return wire
        val f = list.removeAt(from)
        list.add(to.coerceIn(0, list.size), f)
        val keep = managed(wire).map { System.identityHashCode(it) }.toSet()
        val next = list.iterator()
        return wire.map { w -> if (System.identityHashCode(w) in keep && next.hasNext()) next.next() else w }
    }
}
