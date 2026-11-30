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

    /**
     * URL은 도메인만(`www.`·`m.` 뺌). 앞에 글이 붙은 공유 글(`영상 제목 https://youtu.be/…`)이면 주소 부분만 본다(2026-11-22).
     * 포트·`#`·대문자도 정리.
     */
    fun domainOf(url: String): String {
        val t = url.trim()
        val from = Regex("""(https?://|www\.)\S+""", RegexOption.IGNORE_CASE).find(t)?.value ?: t.substringAfterLast(' ')
        return from.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
            .lowercase().removePrefix("www.").removePrefix("m.").ifBlank { t }
    }

    /** 상세·표 아이콘용 호스트 묶음(2026-11-20). */
    enum class UrlHost { Instagram, YouTube, Other }

    /** 호스트로 아이콘 종류. Instagram · YouTube · 그 밖. */
    fun urlHost(url: String): UrlHost {
        val d = domainOf(url).lowercase()
        return when {
            d == "instagram.com" || d.endsWith(".instagram.com") -> UrlHost.Instagram
            d == "youtube.com" || d.endsWith(".youtube.com") || d == "youtu.be" || d.endsWith(".youtu.be") ||
                d == "youtube-nocookie.com" || d.endsWith(".youtube-nocookie.com") -> UrlHost.YouTube
            else -> UrlHost.Other
        }
    }

    /**
     * 클립보드에 넣을 값 글자(2026-11-24). URL은 전체 주소, 장소는 주소(없으면 이름), 체크는 네/아니요.
     */
    fun copyText(c: Cell): String = when (c.kind) {
        "url" -> c.field["value"]?.toString()?.trim().orEmpty().ifBlank { c.text }
        "place" -> {
            val v = c.field["value"] as? Map<*, *>
            (v?.get("address") as? String)?.takeIf { it.isNotBlank() }
                ?: (v?.get("name") as? String)?.takeIf { it.isNotBlank() }
                ?: c.text
        }
        "check" -> if (GraphWire.checkOf(c.field["value"])) "네" else "아니요"
        "items", "choices", "choice" -> {
            val list = (c.field["value"] as? List<*>).orEmpty().mapNotNull { it?.toString()?.takeIf { t -> t.isNotBlank() } }
            if (list.isEmpty()) c.text else list.joinToString(", ")
        }
        else -> c.text
    }

    /** 바이라인 날짜 `26.11.14`. */
    fun shortDate(millis: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        if (millis <= 0L) return ""
        val d = java.time.Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return "%02d.%02d.%02d".format(d.year % 100, d.monthValue, d.dayOfMonth)
    }

    /**
     * 찾기 궤도용 짧은 항목 힌트(2026-11-22·23).
     * 장소·URL·긴 글·링크는 빼고, [needle]에 걸린 값을 먼저, 아니면 적은 순으로 [max]개.
     * [labeled]면 `크기 호그스헤드`처럼 이름+값(구분용). 값은 [maxLen]자(넘으면 `…`). UI는 ` · `로 이음.
     */
    fun previewHints(
        b: GraphBlock,
        needle: String? = null,
        max: Int = 3,
        maxLen: Int = 8,
        labeled: Boolean = false,
    ): List<String> {
        if (max <= 0) return emptyList()
        // 낱말마다(2026-11-30): 하나라도 걸린 값을 먼저.
        val ns = needle?.let { RecordQuery.parse(it).texts.map { t -> t.n } }.orEmpty()
        fun clip(s: String, lim: Int = maxLen) = if (s.length <= lim) s else s.take(lim - 1) + "…"
        fun hint(c: Cell): String? {
            if (c.kind in setOf("place", "url", "table", "parent", "block")) return null
            if (c.kind == "text" && c.text.length > 16) return null
            val raw = when (c.kind) {
                "check" -> if (GraphWire.checkOf(c.field["value"])) "네" else "아니요"
                "items", "choices" -> {
                    val list = (c.field["value"] as? List<*>).orEmpty().mapNotNull { it?.toString()?.takeIf { t -> t.isNotBlank() } }
                    list.firstOrNull() ?: return null
                }
                else -> c.text.trim().ifBlank { return null }
            }
            if (!labeled) return clip(raw)
            val key = c.key.trim().ifBlank { return clip(raw) }
            val k = if (key.length <= 4) key else key.take(3) + "…"
            return clip("$k ${clip(raw, maxLen)}", maxLen + k.length + 1)
        }
        val ranked = cells(b).mapIndexedNotNull { i, c ->
            val h = hint(c) ?: return@mapIndexedNotNull null
            val hit = ns.any { n ->
                ConnectionGraph.normalize(c.key).contains(n) ||
                    ConnectionGraph.normalize(c.text).contains(n) ||
                    ConnectionGraph.normalize(h).contains(n)
            }
            Triple(if (hit) 0 else 1, i, h)
        }
        return ranked.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }.distinct().take(max)
    }
}
