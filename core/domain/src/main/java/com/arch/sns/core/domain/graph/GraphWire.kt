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
            photos = (data["photos"] as? List<*>)?.filterIsInstance<String>().orEmpty().take(MAX_PHOTOS),
            ownerId = data["ownerId"] as? String ?: "",
            shareId = (data["shareId"] as? String)?.takeIf { it.isNotBlank() },
            planStatus = PlanStatus.parse(data["planStatus"] as? String),
            // subtitle이 정식. 예전 planNote도 읽음.
            subtitle = RecordSubtitle.clean((data["subtitle"] as? String) ?: (data["planNote"] as? String)),
            body = RecordBody.clean(data["body"] as? String),
            publicToken = ((data["publicLink"] as? Map<*, *>)?.get("token") as? String)?.takeIf { it.isNotBlank() },
            publicChildren = (data["publicLink"] as? Map<*, *>)?.get("children") == true,
        )
    }

    /**
     * 칸 목록만 바꾼 기록(2026-11-17, 표에서 고친 값을 서버보다 먼저 보여 줄 때). 링크·상위·글자 칸도 다시 읽는다.
     * wire에 parent 칸이 있으면 그 대상을 쓰고(궤도 하위로 넣기, 2026-11-23), 없으면 기존 parentId를 유지한다.
     */
    fun withWire(b: GraphBlock, wire: List<Map<String, Any?>>): GraphBlock {
        val parentField = wire.firstOrNull { kindOf(it) == "parent" }
        val data = mutableMapOf<String, Any?>(
            "fields" to wire,
            "keyword" to b.keyword,
            "title" to b.title,
        )
        if (parentField != null) {
            (refsOf(parentField["value"]).firstOrNull()?.get("blockId") as? String)?.let { data["parentId"] = it }
        } else {
            b.parentId?.let { data["parentId"] = it }
        }
        val p = block(b.id, data, b.createdAt, b.updatedAt, b.mine)
        return b.copy(wire = p.wire, fields = p.fields, links = p.links, parentKey = p.parentKey ?: b.parentKey, parentId = p.parentId)
    }

    /**
     * 상위만 바꾼 칸 목록(2026-11-23). [parent]가 null이면 상위 칸을 뺀다.
     * 있던 parent 칸 이름·자리는 유지하고, 없으면 맨 앞에 상위 칸을 둔다.
     */
    fun withParent(b: GraphBlock, parent: GraphBlock?): List<Map<String, Any?>> {
        val wire = b.wire.toMutableList()
        val i = wire.indexOfFirst { kindOf(it) == "parent" }
        val key = when {
            i >= 0 -> (wire[i]["key"] as? String)?.takeIf { it.isNotBlank() }
            else -> null
        } ?: parent?.keyword?.takeIf { it.isNotBlank() } ?: "상위"
        val field = parent?.let { parentField(key, it) }
        when {
            i >= 0 && field != null -> wire[i] = field
            i >= 0 && field == null -> wire.removeAt(i)
            i < 0 && field != null -> wire.add(0, field)
        }
        return wire
    }

    /** 기록 사진은 3장까지(2026-11-10). */
    const val MAX_PHOTOS = 3

    /** 작은 사진(원 표시용) 경로: `a.jpg` → `a_t.jpg`. */
    fun thumbOf(path: String): String = path.removeSuffix(".jpg") + "_t.jpg"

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
            "date" -> (v as? String)?.replace('-', '/')?.let { com.arch.sns.core.domain.rules.Values.periodLabel(it) } ?: v.toString()
            // 체크(2026-11-13): 네 / 아니요.
            "check" -> checkText(v)
            // 단일·다중 선택(2026-11-18).
            "choice" -> v.toString()
            "choices" -> (v as? List<*>)?.joinToString(", ") { it.toString() } ?: v.toString()
            else -> v.toString()
        }
    }

    /** 편집 칸에서 글자로 바로 고칠 수 있는 자료형. 나머지는 원본을 그대로 돌려보낸다. */
    val editableKinds = setOf("text", "url", "items", "number", "percent", "date", "check")

    /** 체크 값을 글자로(2026-11-13). true·"네"·"true"면 "네", 나머지는 "아니요". */
    fun checkText(v: Any?): String = if (checkOf(v)) "네" else "아니요"

    /** 체크 값 읽기: true, "네", "true", "예", "y"(대소문자 무시)면 켜짐. */
    fun checkOf(v: Any?): Boolean = when (v) {
        is Boolean -> v
        is String -> v.trim().lowercase() in setOf("네", "true", "예", "y", "yes", "o")
        else -> false
    }

    /** 편집한 글자를 서버 값으로. 숫자가 아니면 null(칸 오류). */
    fun valueFromText(kind: String, text: String): Any? = when (kind) {
        "items" -> text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        "number" -> text.trim().replace(",", "").toDoubleOrNull()
        "percent" -> text.trim().removeSuffix("%").trim().toDoubleOrNull()
        "date" -> dateFromText(text)
        "check" -> checkOf(text)
        else -> text.trim()
    }

    /** 통화 코드와 화면 이름(명세 "숫자와 통화"). 원·엔은 정수, 나머지는 소수 둘째 자리까지. */
    val moneyCodes = listOf("KRW" to "원", "JPY" to "엔", "USD" to "달러", "EUR" to "유로", "CNY" to "위안")

    /** 통화 칸. 글자에서 쉼표를 빼고 수로 읽는다. 수가 아니거나 자릿수가 맞지 않으면 null. */
    fun moneyFromText(code: String, text: String): Double? {
        val d = text.trim().replace(",", "").toDoubleOrNull() ?: return null
        val integer = code == "KRW" || code == "JPY"
        if (integer && d != Math.floor(d)) return null
        if (!integer && Math.round(d * 100) / 100.0 != d) return null
        return d
    }

    fun moneyField(key: String, code: String, value: Double?): Map<String, Any?> =
        mapOf("key" to key, "type" to mapOf("kind" to "money", "code" to code), "value" to value)

    /** 자료형의 정수 크기(점수 max, 테이블 rows·cols). */
    fun typeInt(field: Map<String, Any?>, name: String): Int? = ((field["type"] as? Map<*, *>)?.get(name) as? Number)?.toInt()

    fun moneyCode(field: Map<String, Any?>): String = ((field["type"] as? Map<*, *>)?.get("code") as? String) ?: "KRW"

    /** 단일·다중 선택 후보(2026-11-18). */
    fun optionsOf(field: Map<String, Any?>): List<String> {
        val raw = (field["type"] as? Map<*, *>)?.get("options") ?: return emptyList()
        return (raw as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }.orEmpty()
    }

    /** 옵션 색(2026-11-18): `type.colors` = {옵션: "#RRGGBB"}. 없거나 틀린 색은 뺀다. */
    fun optionColorsOf(field: Map<String, Any?>): Map<String, String> {
        val raw = (field["type"] as? Map<*, *>)?.get("colors") as? Map<*, *> ?: return emptyMap()
        return raw.entries.mapNotNull { (k, v) ->
            val key = (k as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val c = (v as? String)?.takeIf { OptionColors.valid(it) } ?: return@mapNotNull null
            key to c.uppercase()
        }.toMap()
    }

    /** 옵션 [i]번째 색: 정한 색, 없으면 팔레트 차례. */
    fun optionColor(field: Map<String, Any?>, option: String, i: Int): String =
        optionColorsOf(field)[option] ?: OptionColors.defaultFor(i)

    /** `record`(기본) 또는 `subtree`(하위에서도 사용). */
    fun scopeOf(field: Map<String, Any?>): String {
        val s = (field["type"] as? Map<*, *>)?.get("scope") as? String
        return if (s == ScopeFields.SCOPE_SUBTREE) ScopeFields.SCOPE_SUBTREE else ScopeFields.SCOPE_RECORD
    }

    /**
     * 단일·다중 선택 칸 정의(값은 비움). [multi]면 `choices`, 아니면 `choice`.
     * [subtree]면 자손이 같은 후보로 고를 수 있다.
     */
    fun choiceField(
        key: String,
        options: List<String>,
        multi: Boolean = false,
        subtree: Boolean = false,
        value: Any? = null,
        colors: Map<String, String> = emptyMap(),
    ): Map<String, Any?> {
        val opts = options.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val type = mutableMapOf<String, Any?>(
            "kind" to if (multi) "choices" else "choice",
            "options" to opts,
        )
        if (subtree) type["scope"] = ScopeFields.SCOPE_SUBTREE
        val cs = colors.filter { (k, v) -> k in opts && OptionColors.valid(v) }.mapValues { it.value.uppercase() }
        if (cs.isNotEmpty()) type["colors"] = cs
        return mapOf("key" to key, "type" to type, "value" to value)
    }

    /** 정의만 복사(값 비움). 모음 자리 옮기기·복사용. */
    fun copyFieldDef(field: Map<String, Any?>, key: String = field["key"] as? String ?: ""): Map<String, Any?> {
        val type = (field["type"] as? Map<*, *>)
            ?.entries
            ?.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }
            ?.toMap()
            .orEmpty()
        return mapOf("key" to key, "type" to type, "value" to null)
    }

    /** 기간 글자를 저장 모양으로(`2025/04/03` 또는 `2025/04/03~2025/04/05`, 2026-11-11). 맞지 않으면 null. */
    fun dateFromText(text: String): String? = com.arch.sns.core.domain.rules.Values.date(text)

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
        val d = (v as? Number)?.toDouble() ?: return v.toString()
        return if (d == Math.floor(d)) "%,d".format(d.toLong()) else "%,.2f".format(d)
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
