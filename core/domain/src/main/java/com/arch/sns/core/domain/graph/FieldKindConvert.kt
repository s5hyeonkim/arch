package com.arch.sns.core.domain.graph

/**
 * 자료형 바꿀 때 값 변환(2026-11-18).
 * 가능하면 옮기고, 안 되면 칸은 남기고 값만 비움([RecordTable.retype]).
 */
object FieldKindConvert {
    private val numeric = setOf("number", "money", "percent", "score")

    /**
     * [field]를 [newKind] 칸으로. [newKey] 기본은 기존 키.
     * [like]가 있으면 통화 코드·점수 만점 등 열 속성을 따른다(없으면 기존·기본).
     */
    fun convert(
        field: Map<String, Any?>,
        newKind: String,
        newKey: String = field["key"] as? String ?: "",
        like: Map<String, Any?>? = null,
    ): Map<String, Any?> {
        val key = newKey.trim().ifEmpty { field["key"] as? String ?: "" }
        val from = GraphWire.kindOf(field)
        if (from == newKind) {
            return GraphWire.copyFieldDef(field, key) + ("value" to field["value"])
        }
        val v = field["value"]
        if (isEmpty(v)) return emptyOf(key, newKind, field, like)

        // 숫자 가족끼리: 수 보존, 단위·만점은 like·기존.
        if (from in numeric && newKind in numeric) {
            val n = asDouble(v) ?: return emptyOf(key, newKind, field, like)
            return numericField(key, newKind, n, field, like)
        }

        // 리스트 ↔ 텍스트
        if (from == "items" && newKind == "text") {
            val parts = (v as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            return GraphWire.field(key, "text", parts.joinToString(", "))
        }
        if (from == "text" && newKind == "items") {
            val parts = v.toString().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            return if (parts.isEmpty()) emptyOf(key, newKind, field, like)
            else GraphWire.field(key, "items", parts)
        }

        // 단일 ↔ 다중 선택
        if (from == "choice" && newKind == "choices") {
            val s = v.toString().trim()
            return if (s.isEmpty()) emptyOf(key, newKind, field, like)
            else choiceLike(key, "choices", listOf(s), field, like)
        }
        if (from == "choices" && newKind == "choice") {
            val first = (v as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }?.firstOrNull()
                ?: return emptyOf(key, newKind, field, like)
            return choiceLike(key, "choice", first, field, like)
        }
        if (from in ScopeFields.choiceKinds && newKind == "text") {
            val t = when (v) {
                is List<*> -> v.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.joinToString(", ")
                else -> v.toString().trim()
            }
            return if (t.isEmpty()) emptyOf(key, newKind, field, like) else GraphWire.field(key, "text", t)
        }
        if (from in ScopeFields.choiceKinds && newKind == "items") {
            val parts = when (v) {
                is List<*> -> v.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                else -> listOfNotNull(v.toString().trim().takeIf { it.isNotEmpty() })
            }
            return if (parts.isEmpty()) emptyOf(key, newKind, field, like) else GraphWire.field(key, "items", parts)
        }
        if (from == "text" && newKind == "choice") {
            val s = v.toString().trim()
            return if (s.isEmpty()) emptyOf(key, newKind, field, like) else choiceLike(key, "choice", s, field, like)
        }
        if (from == "text" && newKind == "choices") {
            val parts = v.toString().split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
            return if (parts.isEmpty()) emptyOf(key, newKind, field, like)
            else choiceLike(key, "choices", parts, field, like)
        }
        if (from == "items" && newKind in ScopeFields.choiceKinds) {
            val parts = (v as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
            if (parts.isEmpty()) return emptyOf(key, newKind, field, like)
            return if (newKind == "choice") choiceLike(key, "choice", parts.first(), field, like)
            else choiceLike(key, "choices", parts, field, like)
        }

        // 체크 ↔ 텍스트
        if (from == "check" && newKind == "text") {
            return GraphWire.field(key, "text", GraphWire.checkText(v))
        }
        if (from == "text" && newKind == "check") {
            return GraphWire.field(key, "check", GraphWire.checkOf(v))
        }

        // 장소 → 텍스트(이름)
        if (from == "place" && newKind == "text") {
            val name = (v as? Map<*, *>)?.get("name") as? String
            return if (name.isNullOrBlank()) emptyOf(key, newKind, field, like)
            else GraphWire.field(key, "text", name.trim())
        }

        // 폐기된 테이블 → 텍스트(키=값 나열)
        if (from == "table" && newKind == "text") {
            val t = GraphWire.valueText(field).trim()
            return if (t.isEmpty()) emptyOf(key, newKind, field, like) else GraphWire.field(key, "text", t)
        }
        if (from == "table") {
            val asText = GraphWire.field(key, "text", GraphWire.valueText(field).trim().ifEmpty { null })
            return convert(asText, newKind, key, like)
        }

        // URL ↔ 텍스트
        if (from == "url" && newKind == "text") {
            return GraphWire.field(key, "text", v.toString().trim())
        }
        if (from == "text" && newKind == "url") {
            val t = v.toString().trim()
            return if (t.isEmpty()) emptyOf(key, newKind, field, like) else GraphWire.field(key, "url", t)
        }

        // 기간 ↔ 텍스트
        if (from == "date" && newKind == "text") {
            return GraphWire.field(key, "text", v.toString())
        }
        if (from == "text" && newKind == "date") {
            val d = GraphWire.dateFromText(v.toString()) ?: return emptyOf(key, newKind, field, like)
            return GraphWire.field(key, "date", d)
        }

        // 숫자 가족 → 텍스트(단위 없는 수 글자)
        if (from in numeric && newKind == "text") {
            val n = asDouble(v) ?: return emptyOf(key, newKind, field, like)
            return GraphWire.field(key, "text", plainNum(n))
        }
        // 텍스트 → 숫자 가족: 글자 파싱
        if (from == "text" && newKind in numeric) {
            return parseNumericText(key, newKind, v.toString(), field, like)
                ?: emptyOf(key, newKind, field, like)
        }

        // 그 밖: 보이는 글자로 다시 읽기(기존 retype과 같음)
        val text = displayText(field)
        if (text.isBlank()) return emptyOf(key, newKind, field, like)
        if (newKind == "check") return GraphWire.field(key, "check", GraphWire.checkOf(text))
        if (newKind in numeric) {
            return parseNumericText(key, newKind, text, field, like) ?: emptyOf(key, newKind, field, like)
        }
        val parsed = GraphWire.valueFromText(newKind, text)
        if (parsed == null || (parsed is String && parsed.isEmpty()) || (parsed is List<*> && parsed.isEmpty())) {
            return emptyOf(key, newKind, field, like)
        }
        return when (newKind) {
            in ScopeFields.choiceKinds -> choiceLike(key, newKind, parsed, field, like)
            else -> GraphWire.field(key, newKind, parsed)
        }
    }

    private fun emptyOf(
        key: String,
        kind: String,
        from: Map<String, Any?>,
        like: Map<String, Any?>?,
    ): Map<String, Any?> = when (kind) {
        in ScopeFields.choiceKinds -> choiceLike(key, kind, null, from, like)
        "money" -> GraphWire.moneyField(key, moneyCode(from, like), null)
        "score" -> {
            val max = GraphWire.typeInt(like ?: from, "max") ?: 5
            mapOf("key" to key, "type" to mapOf("kind" to "score", "max" to max), "value" to null)
        }
        else -> GraphWire.field(key, kind, null)
    }

    private fun numericField(
        key: String,
        kind: String,
        n: Double,
        from: Map<String, Any?>,
        like: Map<String, Any?>?,
    ): Map<String, Any?> = when (kind) {
        "money" -> GraphWire.moneyField(key, moneyCode(from, like), n)
        "score" -> {
            val max = GraphWire.typeInt(like ?: from, "max") ?: 5
            mapOf("key" to key, "type" to mapOf("kind" to "score", "max" to max), "value" to n)
        }
        "percent" -> GraphWire.field(key, "percent", n)
        else -> GraphWire.field(key, "number", n)
    }

    private fun parseNumericText(
        key: String,
        kind: String,
        text: String,
        from: Map<String, Any?>,
        like: Map<String, Any?>?,
    ): Map<String, Any?>? {
        val code = moneyCode(from, like)
        val n = when (kind) {
            "money" -> GraphWire.moneyFromText(code, text)
            "percent" -> text.trim().removeSuffix("%").trim().replace(",", "").toDoubleOrNull()
            else -> text.trim().replace(",", "").toDoubleOrNull()
        } ?: return null
        return numericField(key, kind, n, from, like)
    }

    private fun choiceLike(
        key: String,
        kind: String,
        value: Any?,
        from: Map<String, Any?>,
        like: Map<String, Any?>?,
    ): Map<String, Any?> {
        // like·원본에 옵션이 없으면 지금 값으로 후보를 만든다(리스트→다중 선택·CSV 변환).
        val options = GraphWire.optionsOf(like ?: from).ifEmpty { optionParts(value) }.distinct().take(30)
        val scope = GraphWire.scopeOf(like ?: from)
        val colors = GraphWire.optionColorsOf(like ?: from).filterKeys { it in options }
        return GraphWire.choiceField(key, options, multi = kind == "choices", subtree = scope == ScopeFields.SCOPE_SUBTREE, value = value, colors = colors)
    }

    private fun optionParts(value: Any?): List<String> = when (value) {
        is List<*> -> value.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() }?.take(20) }
        is String -> value.trim().takeIf { it.isNotEmpty() }?.let { listOf(it.take(20)) }.orEmpty()
        else -> emptyList()
    }

    private fun moneyCode(from: Map<String, Any?>, like: Map<String, Any?>?): String =
        when {
            like != null && GraphWire.kindOf(like) == "money" -> GraphWire.moneyCode(like)
            GraphWire.kindOf(from) == "money" -> GraphWire.moneyCode(from)
            else -> "KRW"
        }

    private fun asDouble(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().replace(",", "").toDoubleOrNull()
        else -> null
    }

    private fun plainNum(n: Double): String =
        if (n == Math.floor(n) && !n.isInfinite()) n.toLong().toString() else n.toString()

    private fun isEmpty(v: Any?): Boolean =
        v == null || (v is String && v.isBlank()) || (v is List<*> && v.isEmpty())

    private fun displayText(f: Map<String, Any?>): String {
        val v = f["value"] ?: return ""
        return when {
            GraphWire.kindOf(f) == "check" -> GraphWire.checkText(v)
            v is List<*> -> v.joinToString(", ")
            v is Number -> plainNum(v.toDouble())
            else -> v.toString()
        }
    }
}
