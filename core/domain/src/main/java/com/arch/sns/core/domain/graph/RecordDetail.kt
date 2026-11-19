package com.arch.sns.core.domain.graph

/**
 * 상세 보기(매거진 시트, 2026-11-16, 명세 "기록 시트(상세 보기)", "항목 보이기")의 항목 배치.
 * 적은 순서대로 칸을 채우고(순서를 바꾸지 않음), 좁은 칸이 연달아 둘이면 한 줄에 나란히, 아니면 한 줄 전체.
 */
object RecordDetail {
    /** 항목 칸 하나. [text]는 보이는 값 글자, [wide]면 한 줄 전체. [field]는 저장된 칸 원본(그릴 때 자료형별로 쓴다). */
    data class Cell(val key: String, val kind: String, val text: String, val wide: Boolean, val field: Map<String, Any?>)

    /** 늘 넓은 칸인 자료형. */
    // table은 폐기됐지만 예전 값은 이름 아래 넓게(2026-11-18).
    private val wideKinds = setOf("items", "place", "table")

    /** 상위 칸은 머리글로, 기록(링크) 칸은 링크로 가므로 항목에서 뺀다. 값이 빈 칸도 뺀다. */
    fun cells(b: GraphBlock): List<Cell> = b.wire.mapNotNull { f ->
        val kind = GraphWire.kindOf(f)
        if (kind == "parent" || kind == "block") return@mapNotNull null
        val v = f["value"]
        if (v == null || (v is String && v.isBlank()) || (v is List<*> && v.isEmpty())) return@mapNotNull null
        val key = (f["key"] as? String).orEmpty()
        val text = when (kind) {
            "date" -> dateLabel(v as? String ?: v.toString())
            "url" -> domainOf(v.toString())
            else -> GraphWire.valueText(f)
        }
        Cell(key, kind, text, wide(key, kind, text), f)
    }

    /** 좁은 칸은 이름이 8자 이하이고 값이 반 칸 한 줄(약 10자)에 들어갈 때만. 글자는 16자가 넘으면 인용처럼 넓게. */
    fun wide(key: String, kind: String, text: String): Boolean =
        kind in wideKinds || (kind == "text" && text.length > 16) || key.length > 8 || text.length > 10

    /** 줄로 묶기: 좁은 칸 둘이 연달아 오면 한 줄, 나머지는 한 칸이 한 줄. */
    fun rows(cells: List<Cell>): List<List<Cell>> {
        val out = mutableListOf<List<Cell>>()
        var i = 0
        while (i < cells.size) {
            val c = cells[i]
            val next = cells.getOrNull(i + 1)
            if (!c.wide && next != null && !next.wide) {
                out += listOf(c, next)
                i += 2
            } else {
                out += listOf(c)
                i += 1
            }
        }
        return out
    }

    /** 저장된 날짜 `2025/04/03` 또는 `2025/04/03~2025/04/05`를 `25.04.03`, `25.04.03 ~ 25.04.05`로. 모르는 모양이면 그대로. */
    fun dateLabel(stored: String): String {
        fun one(s: String): String {
            val m = Regex("""(\d{4})[/.-](\d{1,2})[/.-](\d{1,2})""").matchEntire(s.trim()) ?: return s.trim()
            val (y, mo, d) = m.destructured
            return "%02d.%02d.%02d".format(y.toInt() % 100, mo.toInt(), d.toInt())
        }
        val i = stored.indexOf('~')
        return if (i < 0) one(stored) else "${one(stored.substring(0, i))} ~ ${one(stored.substring(i + 1))}"
    }

    /** URL은 도메인만(`www.` 뺌). */
    fun domainOf(url: String): String =
        url.trim().substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.").ifBlank { url.trim() }

    /** 바이라인 날짜 `26.11.14`. */
    fun shortDate(millis: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        if (millis <= 0L) return ""
        val d = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return "%02d.%02d.%02d".format(d.year % 100, d.monthValue, d.dayOfMonth)
    }
}
