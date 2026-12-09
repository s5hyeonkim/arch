package com.arch.sns.core.domain.graph

import java.time.LocalDate
import java.time.ZoneId

/**
 * CSV 가져오기·내보내기(명세 "CSV 가져오기·내보내기", 2026-11-13 계층 열). 순수 함수라 테스트할 수 있다.
 *
 * 머리 줄의 `@종류` 열은 계층(왼쪽이 부모), 나머지 열은 마지막 단계 기록의 항목. `이름:자료형`으로 자료형을 정하고,
 * 안 정하면 값을 보고 짐작한다. `날짜` 열은 기록 시간, `요약`·`본문` 열은 맨 아래 기록의 요약·본문(12-08). 계층 칸에 `@종류 타이틀`로 쓰면 그 칸만 다른 종류.
 */
object Csv {
    /** RFC 4180: 쉼표, 큰따옴표로 감싼 칸(안의 `""`는 `"`), 줄바꿈 CRLF·LF. 앞의 BOM은 뺀다. 빈 줄은 뺀다. */
    fun parse(text: String): List<List<String>> {
        val s = text.removePrefix("﻿")
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endRow() {
            row += cell.toString(); cell.clear()
            if (row.any { it.isNotBlank() }) rows += row
            row = mutableListOf()
        }
        while (i < s.length) {
            val c = s[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') { cell.append('"'); i++ } else quoted = false
                } else cell.append(c)
            } else when (c) {
                '"' -> quoted = true
                ',' -> { row += cell.toString(); cell.clear() }
                '\r' -> { if (i + 1 < s.length && s[i + 1] == '\n') i++; endRow() }
                '\n' -> endRow()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    /** 쓰기: 쉼표·큰따옴표·줄바꿈이 있는 칸은 감싼다. 엑셀 수식으로 읽힐 `=`로 시작하는 칸은 앞에 `'`. 엑셀이 한글을 읽도록 BOM. */
    fun write(rows: List<List<String>>): String = "﻿" + rows.joinToString("\r\n") { r ->
        r.joinToString(",") { raw ->
            val v = if (raw.startsWith("=")) "'$raw" else raw
            if (v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + v.replace("\"", "\"\"") + "\"" else v
        }
    }
}

/** 항목 열 하나. [kind]는 서버 자료형(text·number·percent·check·date·url·items·score·money·choice·choices). */
data class CsvField(
    val key: String,
    val kind: String,
    val max: Int? = null,
    val code: String? = null,
    val named: Boolean = false,
    /** 단일·다중 선택: 열 값에서 모은 옵션(최대 30). */
    val options: List<String> = emptyList(),
) {
    fun wire(): Map<String, Any?> = mapOf(
        "key" to key,
        "type" to buildMap<String, Any?> {
            put("kind", kind)
            max?.let { put("max", it) }
            code?.let { put("code", it) }
            if (kind in ScopeFields.choiceKinds && options.isNotEmpty()) put("options", options)
        },
    )
    /** 화면 칩 글자. */
    val label: String get() = CsvImport.kindLabel(this)
}

data class CsvStep(val keyword: String, val title: String)

/** 데이터 줄 하나. [line]은 파일의 줄 번호(머리 줄이 1). */
data class CsvRow(
    val line: Int,
    val path: List<CsvStep>,
    val cells: List<String>,
    val at: Long?,
    /** `요약` 열(12-08). 비면 null. */
    val subtitle: String? = null,
    /** `본문` 열(12-08). 비면 null. */
    val body: String? = null,
    /** `날짜` 열이 기간이면 끝 날 0시(12-09). 하루면 null. */
    val end: Long? = null,
)

data class CsvProblem(val line: Int, val reason: String, val key: String? = null) {
    val message: String get() = CsvImport.problemText(this)
}

/** 읽은 시트. [error]가 있으면 가져올 수 없다(머리 줄 문제). */
data class CsvSheet(
    val levels: List<String> = emptyList(),
    val fields: List<CsvField> = emptyList(),
    val rows: List<CsvRow> = emptyList(),
    val problems: List<CsvProblem> = emptyList(),
    val error: String? = null,
) {
    val goodRows: List<CsvRow> get() = rows.filter { r -> problems.none { it.line == r.line } }
}

/** 미리보기 나무 한 줄. */
data class CsvTreeLine(val depth: Int, val keyword: String, val title: String, val fresh: Boolean, val leaf: Boolean, val count: Int = 1)

data class CsvPreview(val created: Int, val reused: Int, val merged: Int, val lines: List<CsvTreeLine>)

object CsvImport {
    const val MAX_ROWS = 1000
    const val CHUNK = 200
    const val MAX_LEVELS = 8
    const val MAX_FIELDS = 30
    const val MAX_TITLE = 40
    const val DATE_COLUMN = "날짜"
    /** 예약 열(12-08): 맨 아래 기록의 요약(40자)과 본문(5000자, 줄바꿈 그대로). 항목이 아니다. */
    const val SUBTITLE_COLUMN = "요약"
    const val BODY_COLUMN = "본문"
    const val SUBTITLE_MAX = 40
    const val BODY_MAX = 5000
    /** 기록 기간 한도(서버와 같음): 시작 + 366일. */
    const val SPAN_MAX_MS = 366L * 86_400_000L

    private val trueWords = setOf("☑", "✅", "✔", "v", "네", "예", "o", "y", "yes", "true", "1")
    private val falseWords = setOf("☐", "□", "아니요", "아니오", "x", "n", "no", "false", "0")
    private val moneyUnits = listOf("원" to "KRW", "₩" to "KRW", "엔" to "JPY", "¥" to "JPY", "달러" to "USD", "$" to "USD", "유로" to "EUR", "€" to "EUR", "위안" to "CNY")
    private val numberRe = Regex("""^-?(\d{1,3}(,\d{3})+|\d+)(\.\d+)?$""")
    private val percentRe = Regex("""^-?\d+(\.\d+)?\s*%$""")
    private val scoreRe = Regex("""^(\d+(\.\d+)?)\s*/\s*(5|6|10|100)$""")
    private val dateRe = Regex("""^(\d{4})[-./](\d{1,2})[-./](\d{1,2})\.?$""")
    private val listSep = Regex("[,;]")
    private val stepRe = Regex("""^@(\S+)\s+(.+)$""")

    /** 머리 `이름:자료형`의 자료형 이름. */
    private fun named(type: String): CsvField? {
        val t = type.trim().lowercase()
        Regex("""^(점수|score)\((\d+)\)$""").find(t)?.let { m ->
            val max = m.groupValues[2].toInt().takeIf { it in listOf(5, 6, 10, 100) } ?: return null
            return CsvField("", "score", max = max)
        }
        Regex("""^(통화|money)\((.+)\)$""").find(t)?.let { m ->
            val unit = m.groupValues[2].trim()
            val code = moneyUnits.firstOrNull { it.first.lowercase() == unit }?.second
                ?: unit.uppercase().takeIf { u -> GraphWire.moneyCodes.any { it.first == u } } ?: return null
            return CsvField("", "money", code = code)
        }
        val kind = when (t) {
            "텍스트", "글", "text" -> "text"
            "숫자", "number" -> "number"
            "백분율", "퍼센트", "%", "percent" -> "percent"
            "체크", "체크박스", "check" -> "check"
            "날짜", "기간", "date" -> "date"
            "url", "링크", "주소링크" -> "url"
            "리스트", "목록", "list", "items" -> "items"
            "단일선택", "단일 선택", "choice" -> "choice"
            "다중선택", "다중 선택", "choices" -> "choices"
            "점수", "score" -> return CsvField("", "score", max = 5)
            "통화", "money" -> return CsvField("", "money", code = "KRW")
            else -> return null
        }
        return CsvField("", kind)
    }

    fun kindLabel(f: CsvField): String = when (f.kind) {
        "text" -> "텍스트"
        "number" -> "숫자"
        "percent" -> "백분율"
        "check" -> "체크"
        "date" -> "날짜"
        "url" -> "URL"
        "items" -> "리스트"
        "choice" -> "단일 선택"
        "choices" -> "다중 선택"
        "score" -> "점수(${f.max ?: 5})"
        "money" -> "통화(${GraphWire.moneyCodes.firstOrNull { it.first == f.code }?.second ?: f.code})"
        else -> f.kind
    }

    /** 미리보기에서 바꿀 수 있는 자료형. */
    val kindChoices: List<CsvField> = listOf(
        CsvField("", "text"), CsvField("", "number"), CsvField("", "percent"), CsvField("", "check"),
        CsvField("", "date"), CsvField("", "url"), CsvField("", "items"),
        CsvField("", "choice"), CsvField("", "choices"),
        CsvField("", "score", max = 5), CsvField("", "score", max = 10), CsvField("", "money", code = "KRW"),
    )

    private const val MAX_OPTIONS = 30
    private const val OPTION_LEN = 20

    /** 선택 열: 칸 값에서 옵션을 모은다(등장 순, 30개·20자). */
    fun optionsOf(f: CsvField, cells: List<String>): List<String> {
        if (f.kind !in ScopeFields.choiceKinds) return emptyList()
        val out = LinkedHashSet<String>()
        for (raw in cells) {
            when (val v = value(f, raw)) {
                is List<*> -> v.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }.forEach { out += it.take(OPTION_LEN) }
                is String -> if (v.isNotBlank()) out += v.trim().take(OPTION_LEN)
            }
            if (out.size >= MAX_OPTIONS) break
        }
        return out.take(MAX_OPTIONS)
    }

    private fun moneyCodeOf(v: String): String? = moneyUnits.firstOrNull { (u, _) -> v.startsWith(u) || v.endsWith(u) }?.second

    private fun moneyNumber(v: String): Double? {
        var t = v.trim()
        moneyUnits.forEach { (u, _) -> t = t.removePrefix(u).removeSuffix(u) }
        t = t.trim()
        return if (numberRe.matches(t)) t.replace(",", "").toDoubleOrNull() else null
    }

    /** 값들을 보고 자료형 짐작(모든 값이 맞을 때만, 섞이면 텍스트). */
    fun guess(key: String, values: List<String>): CsvField {
        val vs = values.map { it.trim() }.filter { it.isNotEmpty() }
        if (vs.isEmpty()) return CsvField(key, "text")
        val low = vs.map { it.lowercase() }
        if (low.all { it in trueWords || it in falseWords } && low.any { it !in setOf("0", "1") }) return CsvField(key, "check")
        if (vs.all { percentRe.matches(it) }) return CsvField(key, "percent")
        if (vs.all { numberRe.matches(it) }) return CsvField(key, "number")
        val codes = vs.map { v -> moneyCodeOf(v)?.takeIf { moneyNumber(v) != null } }
        if (codes.all { it != null } && codes.toSet().size == 1) return CsvField(key, "money", code = codes.first())
        val maxes = vs.map { scoreRe.find(it)?.groupValues?.get(3) }
        if (maxes.all { it != null } && maxes.toSet().size == 1) return CsvField(key, "score", max = maxes.first()!!.toInt())
        if (vs.all { dateRe.matches(it) || ('~' in it && com.arch.sns.core.domain.rules.Values.date(it) != null) }) return CsvField(key, "date")
        if (vs.all { it.startsWith("http://") || it.startsWith("https://") }) return CsvField(key, "url")
        if (vs.any { ';' in it }) return CsvField(key, "items")
        return CsvField(key, "text")
    }

    /** 칸 글자를 서버 값으로. 빈 칸이면 [Empty](그 항목 생략), 맞지 않으면 [Bad]. */
    fun value(f: CsvField, raw: String): Any? {
        val v = raw.trim()
        if (v.isEmpty()) return Empty
        return when (f.kind) {
            "text", "url" -> v
            // 선택 옵션은 20자(자료형 관리와 같음).
            "choice" -> v.take(OPTION_LEN)
            // 리스트·다중 선택은 쉼표와 `;` 둘 다로 나눈다(12-09, 사람들은 보통 쉼표). 텍스트·숫자 칸의 쉼표는 그대로.
            "items" -> v.split(listSep).map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { return Empty }
            "choices" -> v.split(listSep).map { it.trim().take(OPTION_LEN) }.filter { it.isNotEmpty() }.ifEmpty { return Empty }
            "check" -> when (v.lowercase()) { in trueWords -> true; in falseWords -> false; else -> Bad }
            "number" -> if (numberRe.matches(v)) v.replace(",", "").toDouble() else Bad
            "percent" -> v.removeSuffix("%").trim().let { if (numberRe.matches(it)) it.replace(",", "").toDouble() else Bad }
            "money" -> moneyNumber(v)?.let { d -> GraphWire.moneyFromText(f.code ?: "KRW", d.toString()) } ?: Bad
            "score" -> {
                val m = scoreRe.find(v)
                val n = (m?.groupValues?.get(1) ?: v).toDoubleOrNull()
                val max = f.max ?: 5
                if (n == null || n < 0 || n > max || (m != null && m.groupValues[3].toInt() != max)) Bad else n
            }
            // 날짜와 기간(2026-11-17): 하루 `2025-04-03` 또는 기간 `2025/04/03~2025/04/05`(끝은 `04/05`·`05`로 줄여도 됨).
            // 내보낸 기간 값을 다시 가져올 때 막히던 것을 고침. 규칙은 새 기록·서버와 같은 Values.date.
            "date" -> com.arch.sns.core.domain.rules.Values.date(v) ?: Bad
            else -> Bad
        }
    }

    object Empty
    object Bad

    /** `날짜` 열: 그날 0시(기기 시간대) 밀리초. 맞지 않으면 null. */
    fun dateMillis(raw: String, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val m = dateRe.find(raw.trim()) ?: return null
        val (y, mo, d) = m.destructured
        return runCatching { LocalDate.of(y.toInt(), mo.toInt(), d.toInt()).atStartOfDay(zone).toInstant().toEpochMilli() }.getOrNull()
    }

    private fun keywordProblem(k: String): String? = when {
        k.isEmpty() -> "keyword_empty"
        k.codePointCount(0, k.length) > 20 -> "keyword_long"
        k.any { it.isWhitespace() || it in "#@,:" } -> "keyword_char"
        else -> null
    }

    /** CSV 글을 시트로. [kinds]는 미리보기에서 바꾼 항목 자료형(열 이름 → 자료형). */
    fun read(text: String, kinds: Map<String, CsvField> = emptyMap(), zone: ZoneId = ZoneId.systemDefault()): CsvSheet {
        val table = Csv.parse(text)
        if (table.isEmpty()) return CsvSheet(error = "빈 파일이에요")
        val header = table.first().map { it.trim() }
        if (table.size == 1) return CsvSheet(error = "열 이름 줄만 있어요. 둘째 줄부터 기록을 적어 주세요")
        if (table.size - 1 > MAX_ROWS) return CsvSheet(error = "한 번에 ${MAX_ROWS}줄까지 가져올 수 있어요")
        val levelCount = header.takeWhile { it.startsWith("@") }.size
        if (levelCount == 0) return CsvSheet(error = "첫 열은 @분류(예: @위스키)여야 해요")
        if (header.drop(levelCount).any { it.startsWith("@") }) return CsvSheet(error = "@분류 열은 왼쪽에 모아 주세요")
        if (levelCount > MAX_LEVELS) return CsvSheet(error = "계층은 ${MAX_LEVELS}단계까지예요")
        val levels = header.take(levelCount).map { it.removePrefix("@").trim() }
        levels.firstOrNull { keywordProblem(it) != null }?.let { return CsvSheet(error = "분류 '@$it'은 쓸 수 없어요(20자까지, 띄어쓰기·기호 없이)") }
        val dateIndex = header.indexOfFirst { it == DATE_COLUMN }.takeIf { it >= levelCount }
        val subIndex = header.indexOfFirst { it == SUBTITLE_COLUMN }.takeIf { it >= levelCount }
        val bodyIndex = header.indexOfFirst { it == BODY_COLUMN }.takeIf { it >= levelCount }
        val reserved = setOfNotNull(dateIndex, subIndex, bodyIndex)
        val fieldCols = header.indices.filter { it >= levelCount && it !in reserved && header[it].isNotEmpty() }
        if (fieldCols.size > MAX_FIELDS) return CsvSheet(error = "항목 열은 ${MAX_FIELDS}개까지예요")
        val data = table.drop(1)
        val fields = fieldCols.map { c ->
            val h = header[c]
            val colon = h.lastIndexOf(':')
            val name = if (colon > 0) h.substring(0, colon).trim() else h
            val typed = if (colon > 0) named(h.substring(colon + 1)) else null
            val f = kinds[name] ?: typed?.copy(key = name, named = true) ?: guess(name, data.map { it.getOrElse(c) { "" } })
            f.copy(key = name)
        }
        fields.firstOrNull { k -> k.key.length > 20 || k.key.any { it.isWhitespace() || it in "#@," } || k.key.all { it.isDigit() } }
            ?.let { return CsvSheet(error = "항목 이름 '${it.key}'은 쓸 수 없어요(20자까지, 띄어쓰기·기호 없이)") }
        fields.groupingBy { it.key }.eachCount().filterValues { it > 1 }.keys.firstOrNull()
            ?.let { return CsvSheet(error = "항목 이름 '$it'이 두 번 있어요") }
        fields.firstOrNull { it.key in levels }?.let { return CsvSheet(error = "'${it.key}'이 @분류 열과 항목 열에 같이 있어요") }

        val problems = mutableListOf<CsvProblem>()
        val rows = data.mapIndexed { i, cells ->
            val line = i + 2
            val path = (0 until levelCount).map { c ->
                val v = cells.getOrElse(c) { "" }.trim()
                stepRe.find(v)?.let { m -> CsvStep(m.groupValues[1], m.groupValues[2].trim()) } ?: CsvStep(levels[c], v)
            }
            val steps = path.filter { it.title.isNotEmpty() }
            when {
                steps.isEmpty() -> problems += CsvProblem(line, "path_empty")
                steps.any { it.title.codePointCount(0, it.title.length) > MAX_TITLE } ->
                    problems += CsvProblem(line, "title_long", steps.first { it.title.codePointCount(0, it.title.length) > MAX_TITLE }.keyword)
                steps.any { keywordProblem(it.keyword) != null } -> problems += CsvProblem(line, "keyword_bad", steps.first { keywordProblem(it.keyword) != null }.keyword)
                steps.size > 1 && fields.any { it.key == steps[steps.size - 2].keyword } -> problems += CsvProblem(line, "key_is_level", steps[steps.size - 2].keyword)
            }
            // `날짜` 열(12-09): 하루 `2026/03/04` 또는 기간 `2025/04/03~2025/04/05`(끝은 `04/05`·`05`로 줄여도 됨). 기간이면 기록의 끝.
            val whenRaw = dateIndex?.let { di -> cells.getOrElse(di) { "" }.trim().takeIf { it.isNotEmpty() } }
            val whenNorm = whenRaw?.let { com.arch.sns.core.domain.rules.Values.date(it) }
            if (whenRaw != null && whenNorm == null) problems += CsvProblem(line, "time_bad")
            val whenParts = whenNorm?.split('~')
            val at = whenParts?.get(0)?.let { dateMillis(it, zone) }
            val end = whenParts?.getOrNull(1)?.let { dateMillis(it, zone) }
            if (at != null && end != null && end - at > SPAN_MAX_MS) problems += CsvProblem(line, "period_long")
            // 요약은 한 줄로(줄바꿈은 띄어쓰기), 본문은 줄바꿈 그대로·빈 줄 셋 이상은 둘로(서버와 같은 규칙).
            val subtitle = subIndex?.let { cells.getOrElse(it) { "" } }?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() }
            val body = bodyIndex?.let { cells.getOrElse(it) { "" } }?.replace("\r\n", "\n")?.replace('\r', '\n')
                ?.replace(Regex("\n{3,}"), "\n\n")?.trim()?.takeIf { it.isNotEmpty() }
            if (subtitle != null && subtitle.codePointCount(0, subtitle.length) > SUBTITLE_MAX) problems += CsvProblem(line, "subtitle_long")
            if (body != null && body.codePointCount(0, body.length) > BODY_MAX) problems += CsvProblem(line, "body_long")
            val fieldCells = fieldCols.map { cells.getOrElse(it) { "" } }
            if (problems.none { it.line == line }) {
                fields.forEachIndexed { fi, f -> if (value(f, fieldCells[fi]) === Bad) { problems += CsvProblem(line, "value_bad", f.key); return@mapIndexed CsvRow(line, path, fieldCells, at, subtitle, body, end) } }
            }
            CsvRow(line, path, fieldCells, at, subtitle, body, end)
        }
        // 단일·다중 선택: 열에 나온 값을 옵션으로 모은다(미리보기에서 고른 뒤에도).
        val withOpts = fields.mapIndexed { i, f ->
            if (f.kind !in ScopeFields.choiceKinds) f
            else f.copy(options = optionsOf(f, rows.map { it.cells.getOrElse(i) { "" } }))
        }
        return CsvSheet(levels, withOpts, rows, problems.distinctBy { it.line })
    }

    fun problemText(p: CsvProblem): String = "${p.line}번째 줄: " + when (p.reason) {
        "path_empty" -> "@분류 칸이 모두 비었어요"
        "title_long" -> "@${p.key} 타이틀이 ${MAX_TITLE}자를 넘어요"
        "keyword_bad" -> "분류 '@${p.key}'은 쓸 수 없어요"
        "key_is_level" -> "상위 분류 '${p.key}'와 같은 이름의 항목이 있어요"
        "time_bad" -> "날짜를 읽을 수 없어요(2026/11/12나 2025/04/03~2025/04/05처럼)"
        "period_long" -> "기간은 1년까지예요"
        "subtitle_long" -> "요약이 ${SUBTITLE_MAX}자를 넘어요"
        "body_long" -> "본문이 ${BODY_MAX}자를 넘어요"
        "value_bad" -> "'${p.key}' 값이 자료형과 맞지 않아요"
        else -> "가져오지 못했어요"
    }

    /** 서버에 보낼 요청들(좋은 줄만, 200줄씩). 각 요청의 줄 번호 표(서버 row → 파일 line)와 함께. */
    fun requests(sheet: CsvSheet): List<Pair<Map<String, Any?>, List<Int>>> =
        sheet.goodRows.chunked(CHUNK).map { chunk ->
            val body = mapOf(
                "levels" to sheet.levels,
                "fields" to sheet.fields.map { it.wire() },
                "rows" to chunk.map { r ->
                    buildMap<String, Any?> {
                        put("path", r.path.mapIndexed { i, s -> if (s.keyword == sheet.levels[i]) s.title else mapOf("keyword" to s.keyword, "title" to s.title) })
                        put("values", sheet.fields.mapIndexed { i, f -> value(f, r.cells.getOrElse(i) { "" }).takeUnless { it === Empty } })
                        r.at?.let { put("at", it) }
                        r.end?.let { put("end", it) }
                        r.subtitle?.let { put("subtitle", it) }
                        r.body?.let { put("body", it) }
                    }
                },
            )
            body to chunk.map { it.line }
        }

    private fun sameTitle(t: String) = ConnectionGraph.normalize(t)

    /** UTC 그날 0시. 서버 [pickExisting]과 같게 줄 언제·회차를 같은 날로 맞춘다. */
    private fun dayKey(ms: Long): Long {
        val d = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
        return d.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    }

    /** 같은 자리 회차 중 상위(2026-11-20): 줄 언제와 같은 날 → 그 시각 이하 최근 → 전체 최근. */
    private fun pickExisting(cands: List<GraphBlock>, at: Long?): GraphBlock? {
        if (cands.isEmpty()) return null
        fun latest(list: List<GraphBlock>) = list.maxBy { it.createdAt }
        if (at == null) return latest(cands)
        val day = dayKey(at)
        val same = cands.filter { dayKey(it.createdAt) == day }
        if (same.isNotEmpty()) return latest(same)
        val before = cands.filter { it.createdAt <= at }
        if (before.isNotEmpty()) return latest(before)
        return latest(cands)
    }

    /** 미리보기: 서버와 같은 규칙으로 새로 생길 기록, 다시 쓸 기록, 같은 기록으로 추가할 기록을 센다. */
    fun preview(sheet: CsvSheet, mine: List<GraphBlock>): CsvPreview {
        fun key(parent: String?, k: String, t: String) = "${parent.orEmpty()}|$k|${sameTitle(t)}"
        val existingByKey = HashMap<String, MutableList<GraphBlock>>()
        for (b in mine) {
            val k = key(b.parentId, b.keyword, b.title)
            existingByKey.getOrPut(k) { mutableListOf() }.add(b)
        }
        val planned = HashMap<String, String>()
        val leaves = HashMap<String, String>()
        val reused = HashSet<String>()
        var created = 0
        var merged = 0
        val lines = LinkedHashMap<String, CsvTreeLine>()
        // 형제(종로·마포)가 잎보다 먼저 나와도, 들여쓰기가 어긋나지 않게 부모→자식 DFS 순으로 펼친다.
        val kids = LinkedHashMap<String, MutableList<String>>()
        val roots = mutableListOf<String>()
        for (r in sheet.goodRows) {
            val steps = r.path.filter { it.title.isNotEmpty() }
            var parent: String? = null
            var parentLine: String? = null
            steps.forEachIndexed { depth, s ->
                val k = key(parent, s.keyword, s.title)
                val leaf = depth == steps.lastIndex
                val ref: String
                var fresh = false
                if (!leaf) {
                    val p = planned[k] ?: leaves[k]
                    val found = if (p == null) pickExisting(existingByKey[k].orEmpty(), r.at) else null
                    ref = when {
                        p != null -> p
                        found != null -> { reused += found.id; found.id }
                        else -> { created++; fresh = true; "new:$k" }
                    }
                    planned[k] = ref
                } else {
                    if (k in leaves || k in planned || (existingByKey[k]?.isNotEmpty() == true)) merged++
                    created++
                    fresh = k !in leaves && k !in planned && existingByKey[k].isNullOrEmpty()
                    ref = leaves.getOrPut(k) { "new:$k" }
                }
                val lineKey = k
                val prev = lines[lineKey]
                if (prev == null) {
                    lines[lineKey] = CsvTreeLine(depth, s.keyword, s.title, fresh, leaf)
                    if (parentLine == null) roots += lineKey
                    else kids.getOrPut(parentLine) { mutableListOf() }.add(lineKey)
                } else if (leaf) {
                    lines[lineKey] = prev.copy(count = prev.count + 1)
                }
                parent = ref
                parentLine = lineKey
            }
        }
        fun walk(id: String): List<CsvTreeLine> =
            listOfNotNull(lines[id]) + kids[id].orEmpty().flatMap { walk(it) }
        return CsvPreview(created, reused.size, merged, roots.flatMap { walk(it) })
    }

    /** 안내 페이지의 예시 CSV. 캐스크·피트는 단일 선택(셀 값으로 옵션 수집). */
    val SAMPLE: String = Csv.write(
        listOf(
            listOf("@위스키", "@계열", "@지역", "@증류소", "@위스키명", "캐스크:단일 선택", "NCF:체크", "ABV:백분율", "숙성년수:숫자", "피트:단일 선택", "보유여부:체크", "날짜"),
            listOf("싱글몰트", "스카치", "아일라", "라프로익", "라프로익 10년", "버번", "아니요", "40", "10", "약피트", "네", "2026/03/04"),
            listOf("싱글몰트", "스카치", "아일라", "라프로익", "라프로익 쿼터캐스크", "버번", "네", "48", "", "피트", "아니요", ""),
            listOf("싱글몰트", "스카치", "스페이사이드", "글렌파클라스", "글렌파클라스 12년", "셰리", "아니요", "43", "12", "논피트", "네", ""),
        ),
    )
}

/**
 * 내보내기: 묶음 하나를 가져오기와 같은 모양으로. 맨 아래 기록(묶음 안에 하위가 없는 기록)마다 한 줄,
 * 단계마다 가장 많은 종류를 `@종류` 열로, 다른 종류인 칸은 `@종류 타이틀`. 항목은 `이름:자료형`.
 * 중간 단계의 항목, 기록 칸(링크), 사진은 넣지 않는다.
 */
object CsvExport {
    fun of(blocks: List<GraphBlock>, zone: ZoneId = ZoneId.systemDefault()): String {
        if (blocks.isEmpty()) return Csv.write(emptyList())
        val byId = blocks.associateBy { it.id }
        val parents = blocks.mapNotNull { it.parentId?.takeIf { p -> p in byId } }.toSet()
        fun chain(b: GraphBlock): List<GraphBlock> {
            val out = ArrayDeque<GraphBlock>()
            var cur: GraphBlock? = b
            val seen = HashSet<String>()
            while (cur != null && seen.add(cur.id)) { out.addFirst(cur); cur = cur.parentId?.let { byId[it] } }
            return out.toList()
        }
        val leaves = blocks.filter { it.id !in parents }.sortedWith(compareBy({ chain(it).joinToString("|") { c -> c.title } }, { it.createdAt }))
        val chains = leaves.map { chain(it) }
        val depth = chains.maxOf { it.size }
        val levels = (0 until depth).map { d ->
            chains.mapNotNull { it.getOrNull(d)?.keyword }.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key
        }
        // 항목 열: 나온 순서대로, 이름과 자료형
        val cols = LinkedHashMap<String, CsvField>()
        for (leaf in leaves) for (w in leaf.wire) {
            val kind = GraphWire.kindOf(w)
            if (kind in setOf("parent", "block", "place", "table", "")) continue
            val key = w["key"] as? String ?: continue
            if (key in levels || key == CsvImport.DATE_COLUMN || key == CsvImport.SUBTITLE_COLUMN || key == CsvImport.BODY_COLUMN) continue
            cols.getOrPut(key) {
                CsvField(key, kind, max = if (kind == "score") GraphWire.typeInt(w, "max") ?: 5 else null, code = if (kind == "money") GraphWire.moneyCode(w) else null)
            }
        }
        val fields = cols.values.toList()
        // 요약·본문 열(12-08): 한 줄이라도 있으면 날짜 뒤에.
        val withSub = leaves.any { !it.subtitle.isNullOrBlank() }
        val withBody = leaves.any { !it.body.isNullOrBlank() }
        val header = levels.map { "@$it" } + fields.map { "${it.key}:${CsvImport.kindLabel(it)}" } + CsvImport.DATE_COLUMN +
            listOfNotNull(CsvImport.SUBTITLE_COLUMN.takeIf { withSub }, CsvImport.BODY_COLUMN.takeIf { withBody })
        val rows = chains.map { ch ->
            val leaf = ch.last()
            // 짧은 경로는 왼쪽부터 채우고 마지막 칸을 맨 오른쪽 단계에 둔다(가운데를 비워 건너뜀).
            val placed = MutableList<GraphBlock?>(depth) { null }
            ch.dropLast(1).forEachIndexed { i, b -> placed[i] = b }
            placed[depth - 1] = leaf
            val pathCells = placed.mapIndexed { i, b -> if (b == null) "" else if (b.keyword == levels[i]) b.title else "@${b.keyword} ${b.title}" }
            val values = fields.map { f ->
                val w = leaf.wire.firstOrNull { it["key"] == f.key && GraphWire.kindOf(it) == f.kind } ?: return@map ""
                exportValue(f, w["value"])
            }
            fun day(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            // 날짜는 안내와 같은 `2026/03/04`로(12-09, 예전엔 `2026-03-04`). 기간이면 `시작~끝`, 끝 날이 시작과 같으면 하루.
            val slash = java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd")
            val date = leaf.endAt?.let { e -> day(e).takeIf { it > day(leaf.createdAt) } }
                ?.let { "${day(leaf.createdAt).format(slash)}~${it.format(slash)}" } ?: day(leaf.createdAt).format(slash)
            pathCells + values + date +
                listOfNotNull(if (withSub) leaf.subtitle.orEmpty() else null, if (withBody) leaf.body.orEmpty() else null)
        }
        return Csv.write(listOf(header) + rows)
    }

    private fun num(v: Any?): String {
        val d = (v as? Number)?.toDouble() ?: return ""
        return if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString() else d.toString()
    }

    private fun exportValue(f: CsvField, v: Any?): String = when (f.kind) {
        "check" -> when (v) { true -> "네"; false -> "아니요"; else -> "" }
        // 쉼표로(12-09). 다시 가져오면 같은 목록.
        "items", "choices" -> (v as? List<*>)?.joinToString(", ") { it.toString() } ?: ""
        "number", "percent", "score", "money" -> num(v)
        else -> v?.toString().orEmpty()
    }
}
