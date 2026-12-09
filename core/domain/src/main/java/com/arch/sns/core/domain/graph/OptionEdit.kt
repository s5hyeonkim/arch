package com.arch.sns.core.domain.graph

/**
 * 표 열 머리의 `옵션 고치기`(12-09): 단일·다중 선택 칸의 옵션 이름·색·순서를 고치고, 빼고, 더한다.
 * 자료형 관리 화면 대신 표에서. 값은 바뀐 이름을 따라가고, 뺀 옵션 값은 지운다.
 */
object OptionEdit {
    /** 옵션 줄 하나. [from]은 원래 이름(새로 더한 줄은 null), [name]은 고친 이름, [color]는 `#RRGGBB`. */
    data class Row(val from: String?, val name: String, val color: String)

    const val OPTION_LEN = 20

    /** 고칠 줄들을 정리: 앞뒤 공백, 20자, 빈 이름과 겹친 이름은 뺀다(먼저 나온 것). */
    fun clean(rows: List<Row>): List<Row> =
        rows.map { it.copy(name = it.name.trim().take(OPTION_LEN)) }.filter { it.name.isNotEmpty() }.distinctBy { it.name }

    /** 칸 하나에 [rows]를 적용. 선택 칸이 아니면 그대로. */
    fun apply(field: Map<String, Any?>, rows: List<Row>): Map<String, Any?> {
        val kind = GraphWire.kindOf(field)
        if (kind !in ScopeFields.choiceKinds) return field
        val clean = clean(rows)
        val rename = clean.mapNotNull { r -> r.from?.let { it to r.name } }.toMap()
        val opts = clean.map { it.name }
        val colors = clean.filter { OptionColors.valid(it.color) }.associate { it.name to it.color.uppercase() }
        val type = ((field["type"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }?.toMap() ?: emptyMap())
            .toMutableMap()
        type["options"] = opts
        if (colors.isEmpty()) type.remove("colors") else type["colors"] = colors
        val v = field["value"]
        val value: Any? = when (kind) {
            "choice" -> (v as? String)?.let { rename[it] }
            else -> (v as? List<*>)?.mapNotNull { (it as? String)?.let { s -> rename[s] } }?.distinct()?.ifEmpty { null }
        }
        return field + ("type" to type) + ("value" to value)
    }
}
