package com.arch.sns.core.domain.graph

import com.arch.sns.core.domain.graph.stats.PathStats

/**
 * 표로 보기(2026-11-17, 명세 "표로 보기"). 길 찾기의 하위 줄을 엑셀 같은 표로: 분류마다 표 하나,
 * 한 줄이 회차 하나(같은 기록은 회차마다 줄, 최근 회차 위, 2026-11-19), 한 열이 항목 하나, 맨 아래 합계나 평균. 화면은 그리기만 한다.
 */
object RecordTable {
    /**
     * 맨 아래 줄 집계(2026-11-17).
     * [Auto] 점수·백분율은 평균, 그 밖은 합계(기본). [Sum]/[Average]는 숫자 열 전부 같은 방식.
     */
    enum class Agg { Auto, Sum, Average }

    /** 열: 항목 이름과 자료형. [numeric]은 합계·평균용(화면 값 정렬은 모두 왼쪽, 2026-11-24). */
    data class Column(val key: String, val kind: String) {
        val numeric: Boolean get() = kind == "money" || kind == "number" || kind == "percent" || kind == "score"
    }

    /** 칸: 보이는 글자. 체크면 [check](글자 대신 상자). 값이 없으면 칸 자체가 null. */
    data class Cell(val text: String, val check: Boolean? = null, val links: List<String> = emptyList())

    /**
     * [group]은 같은 기록 묶음(이름 바꾸기·순서 열쇠), [visit]은 이 줄의 회차(값·고치기·들어가기).
     * 회차가 하나면 [visit] == [group.latest].
     */
    data class Row(val group: RecordPath.Group, val cells: List<Cell?>, val visit: GraphBlock = group.latest)

    /**
     * 분류 하나의 표. [sums]는 열마다 맨 아래 줄 글자(`합계 47,000원`, `평균 4`), 없으면 null. 줄이 하나면 모두 null.
     * [self]면 가운데 원자(이 기록) 표(2026-11-17).
     */
    data class Sheet(val keyword: String, val columns: List<Column>, val rows: List<Row>, val sums: List<Pair<String, String>?>, val self: Boolean = false)

    // 링크(block) 칸도 열로 둔다(2026-11-17). 상위·테이블은 두지 않는다.
    private val skip = setOf("parent", "table", "")

    /**
     * [groups](줄 순서 그대로)를 분류마다 표로. 기록이 많은 분류부터.
     * [self]가 있으면 맨 앞에 이 기록 표를 둔다(가운데 원자 항목, 2026-11-17).
     * [agg]로 맨 아래 합계/평균을 고른다. [aggs]는 항목마다 고른 것([aggKey] → 방식)으로 [agg]보다 먼저다(2026-11-17).
     */
    fun sheets(
        groups: List<RecordPath.Group>,
        self: RecordPath.Group? = null,
        agg: Agg = Agg.Auto,
        aggs: Map<String, Agg> = emptyMap(),
        backlinks: (RecordPath.Group) -> List<Pair<String, GraphBlock>> = { emptyList() },
    ): List<Sheet> {
        val mine = self?.let { listOf(sheet(it.latest.keyword, listOf(it), self = true, agg = agg, aggs = aggs, backlinks = backlinks)) }.orEmpty()
        val kids = groups.groupBy { it.latest.keyword }
            .entries.sortedByDescending { it.value.size }
            .map { (kw, list) -> sheet(kw, list, agg = agg, aggs = aggs, backlinks = backlinks) }
        return mine + kids
    }

    /**
     * 보기 메뉴에 표를 둘까(2026-11-18). 하위·이 기록에 **비교·채울 항목 열**이 하나라도 있을 때만.
     * 타이틀만 있는 리스트는 궤도·타임라인으로 보고, 빈 표를 메뉴로 열지 않는다.
     */
    fun worthOpening(groups: List<RecordPath.Group>, self: RecordPath.Group? = null): Boolean =
        sheets(groups, self).any { it.columns.isNotEmpty() }

    /** 이 기록을 링크한 기록 열(2026-11-17). 이름은 `↙ 링크 칸 이름`, 고칠 수 없다(링크한 기록에서 고친다). */
    const val BACK_KIND = "backlink"
    const val BACK_MARK = "↙ "

    /** 표에서 새 항목·자료형 바꾸기에 고를 수 있는 것(2026-11-17·19). 장소·테이블·링크는 편집·자료형 관리에서. */
    val NEW_KINDS = listOf("text", "items", "choice", "choices", "number", "percent", "money", "date", "check", "score", "url")

    /** 새 항목 자료형 짐작: `http(s)://`면 URL, 쉼표 뺀 숫자면 숫자, 아니면 텍스트(2026-11-20). */
    fun guessKind(text: String): String {
        val t = text.trim()
        if (t.startsWith("http://") || t.startsWith("https://")) return "url"
        return if (t.replace(",", "").toDoubleOrNull() != null) "number" else "text"
    }

    /** 표에서 새로 연 열(2026-11-17). 아직 어느 기록에도 없어 자료형이 없다. 처음 적은 값이 숫자면 숫자, 아니면 글자. */
    const val NEW_KIND = "new"

    private val writableKinds = setOf("text", "url", "items", "number", "percent", "money", "score", "date", NEW_KIND)

    /** 추가 줄에서 글자로 적을 수 있는 열인지(2026-11-17). 체크·장소·사진 같은 것은 편집에서. */
    fun writable(c: Column): Boolean = c.kind in writableKinds

    /**
     * 추가 줄에 적은 글자를 그 열의 칸으로(2026-11-17). 틀은 같은 표의 기존 칸에서 가져와 통화·만점을 지킨다.
     * 비었거나 읽지 못하면(숫자 칸에 글자 등) null.
     */
    fun newField(sheet: Sheet, column: Column, text: String): Map<String, Any?>? {
        val like = sheet.rows.firstNotNullOfOrNull { r ->
            r.visit.wire.firstOrNull { it["key"] == column.key && GraphWire.kindOf(it) == column.kind }
        }
        return parse(column, text, like)
    }

    /** 글자를 [column] 자료형의 칸으로. [like]가 있으면 그 틀(통화·만점)을 따른다. 읽지 못하면 null. */
    private fun parse(column: Column, text: String, like0: Map<String, Any?>?): Map<String, Any?>? {
        if (text.isBlank()) return null
        // 체크: `네`·`true` 같은 글자를 켜짐으로(새 열에서 고른 체크, 2026-11-17).
        if (column.kind == "check") return GraphWire.field(column.key, "check", GraphWire.checkOf(text))
        if (!writable(column)) return null
        if (column.kind == NEW_KIND) {
            val n = text.trim().replace(",", "").toDoubleOrNull()
            return if (n != null) GraphWire.field(column.key, "number", n) else GraphWire.field(column.key, "text", text.trim())
        }
        val like = like0 ?: GraphWire.field(column.key, column.kind, null)
        val value: Any? = when (column.kind) {
            "money" -> GraphWire.moneyFromText(GraphWire.moneyCode(like), text)
            "score" -> text.trim().toDoubleOrNull()
            else -> GraphWire.valueFromText(column.kind, text)
        }
        if (value == null || (value is String && value.isEmpty()) || (value is List<*> && value.isEmpty())) return null
        return like + ("value" to value)
    }

    private fun fieldOf(b: GraphBlock, c: Column) = b.wire.firstOrNull { it["key"] == c.key && GraphWire.kindOf(it) == c.kind }

    /** 표에서 칸을 고칠 때 처음 넣어 둘 글자(2026-11-17). 숫자는 쉼표·단위 없이, 리스트는 쉼표로. */
    fun editText(row: Row, column: Column): String {
        val v = fieldOf(row.visit, column)?.get("value") ?: return ""
        return when {
            v is List<*> -> v.joinToString(", ")
            v is Number -> v.toDouble().let { d -> if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString() else d.toString() }
            else -> v.toString()
        }
    }

    /** 체크 칸을 뒤집은 칸(없던 칸이면 네로). */
    fun toggledCheck(row: Row, column: Column): Map<String, Any?> {
        val f = fieldOf(row.visit, column) ?: GraphWire.field(column.key, "check", false)
        return f + ("value" to !GraphWire.checkOf(f["value"]))
    }

    /**
     * 표에 새 열을 붙인다(2026-11-17). 이미 같은 이름의 열이 있으면 붙이지 않는다. 칸은 모두 비고 맨 아래 줄도 비운다.
     */
    fun withNewColumns(sheet: Sheet, names: List<String>): Sheet = withNewColumnsOf(sheet, names.map { Column(it, NEW_KIND) })

    /** 자료형을 고른 새 열(2026-11-17). 이름이 같은 열이 이미 있으면 붙이지 않는다. */
    fun withNewColumnsOf(sheet: Sheet, cols: List<Column>): Sheet {
        val extra = cols.map { it.copy(key = it.key.trim()) }.filter { c -> c.key.isNotEmpty() && sheet.columns.none { it.key == c.key } }.distinctBy { it.key }
        if (extra.isEmpty()) return sheet
        return sheet.copy(
            columns = sheet.columns + extra,
            rows = sheet.rows.map { it.copy(cells = it.cells + List(extra.size) { null }) },
            sums = sheet.sums + List(extra.size) { null },
        )
    }

    /**
     * 새 줄·새 열을 적는 동안(2026-11-17) 이미 보낸 기록 줄([rowId]가 든 줄)과 열([columnKey])을 표에서 잠시 뺀다.
     * 적는 칸이 그 자리를 대신 보여 주어 같은 값이 두 번 보이지 않게.
     */
    fun hide(sheet: Sheet, rowId: String?, columnKey: String?): Sheet {
        val rows = if (rowId == null) sheet.rows else sheet.rows.filter { r -> r.group.instances.none { it.id == rowId } }
        val j = if (columnKey == null) -1 else sheet.columns.indexOfFirst { it.key == columnKey }
        if (j < 0) return if (rows.size == sheet.rows.size) sheet else sheet.copy(rows = rows)
        return sheet.copy(
            columns = sheet.columns.filterIndexed { i, _ -> i != j },
            rows = rows.map { r -> r.copy(cells = r.cells.filterIndexed { i, _ -> i != j }) },
            sums = sheet.sums.filterIndexed { i, _ -> i != j },
        )
    }

    /**
     * 열 순서(2026-11-19, 보기 설정): [order]에 있는 열을 그 순서로, 나머지는 원래 자리 순서대로 뒤에 둔다.
     * 칸·합계 줄도 같이 옮긴다. 없는 이름은 무시.
     */
    fun orderColumns(sheet: Sheet, order: List<String>): Sheet {
        if (order.isEmpty()) return sheet
        val keys = sheet.columns.map { it.key }
        val first = order.filter { it in keys }.distinct()
        val idx = (first + keys.filter { it !in first }).map { keys.indexOf(it) }
        if (idx == keys.indices.toList()) return sheet
        return sheet.copy(
            columns = idx.map { sheet.columns[it] },
            rows = sheet.rows.map { r -> r.copy(cells = idx.map { r.cells.getOrNull(it) }) },
            sums = idx.map { sheet.sums.getOrNull(it) },
        )
    }

    /** 보이는 열 이름 [keys]에서 [key]를 [delta]칸(왼쪽 -1, 오른쪽 +1) 옮긴 순서. 끝이면 그대로. */
    fun moveKey(keys: List<String>, key: String, delta: Int): List<String> {
        val i = keys.indexOf(key)
        if (i < 0) return keys
        val j = (i + delta).coerceIn(0, keys.size - 1)
        if (i == j) return keys
        return keys.toMutableList().apply { removeAt(i); add(j, key) }
    }

    /** 정렬 기준의 타이틀 열 열쇠(2026-11-19). 항목 이름과 겹치지 않는다. */
    const val TITLE_SORT = "\u0000title"

    /** 정렬(2026-11-19): [key] 열(또는 [TITLE_SORT]), [desc]면 거꾸로. 빈 칸은 늘 맨 아래. */
    data class Sort(val key: String, val desc: Boolean)

    /** 정렬 방식 이름: 숫자는 오름·내림, 날짜는 오래된·최근, 그 밖은 가나다·역순. */
    enum class SortKind { Text, Number, Date }

    fun sortKind(kind: String?): SortKind = when (kind) {
        "number", "money", "percent", "score" -> SortKind.Number
        "date" -> SortKind.Date
        else -> SortKind.Text
    }

    /** [sort]대로 줄을 다시 세운 표. 같은 값은 원래 순서. 값은 가장 최근 회차에서. */
    fun sortRows(sheet: Sheet, sort: Sort?): Sheet {
        if (sort == null) return sheet
        val col = sheet.columns.firstOrNull { it.key == sort.key }
        if (sort.key != TITLE_SORT && col == null) return sheet
        val kind = if (sort.key == TITLE_SORT) SortKind.Text else sortKind(col!!.kind)
        fun keyOf(r: Row): Comparable<*>? {
            val b = r.group.latest
            if (sort.key == TITLE_SORT) return b.title.trim().takeIf { it.isNotEmpty() }
            val f = b.wire.firstOrNull { it["key"] == sort.key } ?: return null
            val v = f["value"] ?: return null
            return when (kind) {
                SortKind.Number -> (v as? Number)?.toDouble()
                SortKind.Date -> (v as? String)?.replace('-', '/')?.take(10)?.takeIf { it.isNotBlank() }
                SortKind.Text -> when (v) {
                    is Boolean -> if (v) "네" else "아니요"
                    is List<*> -> v.joinToString(", ") { it.toString() }.takeIf { it.isNotBlank() }
                    is Map<*, *> -> (v["name"] as? String)?.takeIf { it.isNotBlank() }
                    else -> v.toString().trim().takeIf { it.isNotEmpty() }
                }
            }
        }
        val collator = java.text.Collator.getInstance(java.util.Locale.KOREAN)
        @Suppress("UNCHECKED_CAST")
        val cmp = Comparator<Comparable<*>> { a, b ->
            if (a is String && b is String) collator.compare(a, b) else (a as Comparable<Any>).compareTo(b)
        }
        val keyed = sheet.rows.map { it to keyOf(it) }
        val filled = keyed.filter { it.second != null }.sortedWith { x, y -> cmp.compare(x.second!!, y.second!!) }
        val ordered = (if (sort.desc) filled.reversed() else filled) + keyed.filter { it.second == null }
        return sheet.copy(rows = ordered.map { it.first })
    }

    /** 선택 열 거르기(2026-11-19): [key] 열에서 [values] 중 하나라도 고른 기록만. */
    data class ChoiceFilter(val key: String, val values: Set<String>)

    /** 칩으로 거를 수 있는 열(2026-11-30): 단일·다중 선택에 **리스트**(`items`, 항목 하나하나가 칩). */
    val filterKinds: Set<String> = ScopeFields.choiceKinds + "items"

    /** 칸에서 거르기 값: 선택이면 고른 옵션, 리스트면 항목들(앞뒤 공백 지움, 빈 것·겹친 것 뺌). */
    fun filterValues(field: Map<String, Any?>): List<String> = when (GraphWire.kindOf(field)) {
        in ScopeFields.choiceKinds -> ScopeFields.picked(field)
        "items" -> when (val v = field["value"]) {
            is List<*> -> v.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            is String -> v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            else -> emptyList()
        }.distinct()
        else -> emptyList()
    }

    /** 이 기록이 [filter]를 통과하나(없으면 통과). 그 칸이 없으면 탈락. 고른 값 중 하나라도 있으면 통과. */
    fun passes(b: GraphBlock, filter: ChoiceFilter?): Boolean {
        if (filter == null || filter.values.isEmpty()) return true
        val f = b.wire.firstOrNull { it["key"] == filter.key && GraphWire.kindOf(it) in filterKinds } ?: return false
        return filterValues(f).any { it in filter.values }
    }

    /** 표의 선택·리스트 열마다 값과 그 값이 든 줄 수(많은 것부터, 같으면 이름순). 거르기 메뉴용. */
    fun choiceCounts(sheet: Sheet): Map<String, List<Pair<String, Int>>> =
        sheet.columns.filter { it.kind in filterKinds }.associate { c ->
            val counts = sheet.rows.flatMap { r ->
                r.group.latest.wire.firstOrNull { it["key"] == c.key && GraphWire.kindOf(it) in filterKinds }
                    ?.let { filterValues(it) }.orEmpty()
            }.groupingBy { it }.eachCount()
            c.key to counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value }
        }

    /** 열 숨기기(2026-11-19): [keys] 열을 뺀 표(칸·합계 줄도 같이). 없는 이름은 무시. */
    fun hideColumns(sheet: Sheet, keys: Set<String>): Sheet {
        if (keys.isEmpty()) return sheet
        val keep = sheet.columns.indices.filter { sheet.columns[it].key !in keys }
        if (keep.size == sheet.columns.size) return sheet
        return sheet.copy(
            columns = keep.map { sheet.columns[it] },
            rows = sheet.rows.map { r -> r.copy(cells = keep.map { r.cells.getOrNull(it) }) },
            sums = keep.map { sheet.sums.getOrNull(it) },
        )
    }

    /**
     * 항목 이름 바꾸기(2026-11-17, 표 열 머리). 그 열의 칸 이름만 바꾸고 자리·값·자료형은 그대로. 없으면 그대로.
     */
    fun renameKey(block: GraphBlock, column: Column, newKey: String): List<Map<String, Any?>> {
        val k = newKey.trim()
        if (k.isEmpty() || k == column.key) return block.wire
        return block.wire.map { f ->
            if (f["key"] == column.key && (column.kind == NEW_KIND || GraphWire.kindOf(f) == column.kind)) f + ("key" to k) else f
        }
    }

    /** 칸 값을 고칠 때 쓰는 글자(체크는 `네`·`아니요`). */
    private fun textOf(f: Map<String, Any?>): String {
        val v = f["value"] ?: return ""
        return when {
            GraphWire.kindOf(f) == "check" -> GraphWire.checkText(v)
            v is List<*> -> v.joinToString(", ")
            v is Number -> v.toDouble().let { d -> if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString() else d.toString() }
            else -> v.toString()
        }
    }

    /**
     * 이름·자료형 바꾸기(2026-11-17·18).
     * 자료형이 같으면 이름만. 다르면 [FieldKindConvert]로 **가능하면 값 변환**, 안 맞으면 칸은 남기고 값만 비움.
     * 바꾼 칸이 없으면 null.
     */
    /**
     * [like]가 있으면 그 칸 속성을 따른다(선택 옵션 일괄 등). 없으면 같은 기록의 같은 자료형 칸을 본다.
     */
    fun retype(
        block: GraphBlock,
        column: Column,
        newKey: String,
        newKind: String,
        like: Map<String, Any?>? = null,
    ): List<Map<String, Any?>>? {
        val k = newKey.trim().ifEmpty { column.key }
        val i = block.wire.indexOfFirst { it["key"] == column.key && (column.kind == NEW_KIND || GraphWire.kindOf(it) == column.kind) }
        if (i < 0) return null
        val f = block.wire[i]
        val sameKind = newKind == column.kind || newKind == GraphWire.kindOf(f)
        if (sameKind && k == column.key) return null
        val likeField = like
            ?: block.wire.firstOrNull { it["key"] == k && GraphWire.kindOf(it) == newKind }
            ?: block.wire.firstOrNull { GraphWire.kindOf(it) == newKind && it !== f }
        val out = when {
            sameKind -> f + ("key" to k)
            else -> FieldKindConvert.convert(f, newKind, k, likeField)
        }
        return block.wire.toMutableList().also { it[i] = out }
    }

    /** 표 열의 값·기존 옵션을 모아 선택 칸 틀을 만든다(리스트→다중 선택 변환). */
    fun choiceLikeOf(blocks: List<GraphBlock>, column: Column, key: String, kind: String): Map<String, Any?>? {
        if (kind !in ScopeFields.choiceKinds) return null
        val opts = LinkedHashSet<String>()
        for (b in blocks) {
            val f = b.wire.firstOrNull { it["key"] == column.key && (column.kind == NEW_KIND || GraphWire.kindOf(it) == column.kind) } ?: continue
            GraphWire.optionsOf(f).forEach { opts += it.take(20) }
            when (val v = f["value"]) {
                is List<*> -> v.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }.forEach { opts += it.take(20) }
                is String -> v.trim().takeIf { it.isNotEmpty() }?.let { opts += it.take(20) }
            }
            if (opts.size >= 30) break
        }
        return GraphWire.choiceField(key.trim().ifEmpty { column.key }, opts.take(30), multi = kind == "choices")
    }

    /** 링크 칸의 지금 값(2026-11-17, 표에서 링크 고치기): 이어진 기록 id들과 글자만 적은 이름들. */
    fun linksOf(row: Row, column: Column): Pair<List<String>, List<String>> {
        val f = fieldOf(row.visit, column) ?: return emptyList<String>() to emptyList()
        val refs = GraphWire.refsOf(f["value"])
        val ids = refs.mapNotNull { it["blockId"] as? String }
        val labels = refs.filter { it["blockId"] == null }.mapNotNull { (it["label"] as? String)?.trim()?.takeIf { l -> l.isNotEmpty() } }
        return ids to labels
    }

    /** 고친 링크 칸(10개까지). 기록과 글자 이름을 함께 담고, 모두 비면 null(칸을 뺀다). */
    fun linkField(key: String, targets: List<GraphBlock>, labels: List<String> = emptyList()): Map<String, Any?>? {
        val refs = (targets.map { GraphWire.ref(it) } + labels.map { mapOf("label" to it) }).take(10)
        if (refs.isEmpty()) return null
        return GraphWire.field(key, "block", if (refs.size == 1) refs[0] else refs)
    }

    /** 칸 하나만 바꾼 기록의 칸 목록. [field]가 null이면 그 칸을 뺀다. 순서는 지킨다. 새 열이면 같은 이름 칸을 찾는다. */
    fun withCell(block: GraphBlock, column: Column, field: Map<String, Any?>?): List<Map<String, Any?>> {
        val i = block.wire.indexOfFirst { it["key"] == column.key && (column.kind == NEW_KIND || GraphWire.kindOf(it) == column.kind) }
        return when {
            i < 0 && field == null -> block.wire
            i < 0 -> block.wire + field!!
            field == null -> block.wire.filterIndexed { j, _ -> j != i }
            else -> block.wire.toMutableList().also { it[i] = field }
        }
    }

    /**
     * 칸 하나를 보이는 글자로(2026-11-17, 표와 타임라인 공통). 값이 없으면 null.
     * 체크는 [Cell.check], 링크는 이어진 기록 타이틀(`@분류` 뺌)을 쉼표로와 [Cell.links], 날짜 `25.04.03`, URL은 도메인.
     */
    fun cellOf(f: Map<String, Any?>): Cell? {
        val v = f["value"]
        val kind = GraphWire.kindOf(f)
        return when {
            v == null || (v is String && v.isBlank()) || (v is List<*> && v.isEmpty()) -> null
            kind == "check" -> Cell("", GraphWire.checkOf(v))
            kind == "block" -> GraphWire.refsOf(v).let { refs ->
                val names = refs.mapNotNull { (it["label"] as? String)?.let(::linkTitle) }.filter { it.isNotBlank() }
                if (names.isEmpty()) null else Cell(names.joinToString(", "), links = refs.mapNotNull { it["blockId"] as? String })
            }
            kind == "date" -> Cell(RecordDetail.dateLabel(v as? String ?: v.toString()))
            kind == "url" -> Cell(RecordDetail.domainOf(v.toString()))
            else -> Cell(GraphWire.valueText(f))
        }
    }

    /** 링크 이름표 `@맛집 빈대떡` → `빈대떡`. `@`로 시작하지 않으면 그대로. */
    fun linkTitle(label: String): String {
        val t = label.trim()
        return if (t.startsWith("@") && ' ' in t) t.substringAfter(' ').trim() else t
    }

    /** 항목마다 고른 집계를 찾는 열쇠: 분류와 항목 이름. */
    fun aggKey(keyword: String, column: String): String = "$keyword:$column"

    private fun sheet(
        keyword: String,
        list: List<RecordPath.Group>,
        self: Boolean = false,
        agg: Agg = Agg.Auto,
        aggs: Map<String, Agg> = emptyMap(),
        backlinks: (RecordPath.Group) -> List<Pair<String, GraphBlock>> = { emptyList() },
    ): Sheet {
        // 회차마다 한 줄(최근 회차 먼저, 2026-11-19). 묶음·이름 바꾸기는 group 유지.
        val visits = list.flatMap { g -> g.instances.asReversed().map { g to it } }
        val columns = LinkedHashSet<Column>()
        for ((_, b) in visits) for (f in b.wire) {
            val kind = GraphWire.kindOf(f)
            val key = f["key"] as? String ?: continue
            if (kind !in skip) columns += Column(key, kind)
        }
        val cols = columns.toList()
        fun field(b: GraphBlock, c: Column) = b.wire.firstOrNull { it["key"] == c.key && GraphWire.kindOf(it) == c.kind }
        val rows = visits.map { (g, b) ->
            Row(g, cols.map { c -> field(b, c)?.let(::cellOf) }, visit = b)
        }
        val sums = cols.map { c ->
            if (!c.numeric || visits.size < 2) return@map null
            val fs = visits.mapNotNull { (_, b) -> field(b, c) }
            val ns = fs.mapNotNull { (it["value"] as? Number)?.toDouble() }
            if (ns.isEmpty()) return@map null
            val code = GraphWire.moneyCode(fs.first())
            val avg = when (aggs[aggKey(keyword, c.key)] ?: agg) {
                Agg.Sum -> false
                Agg.Average -> true
                // 점수와 백분율은 평균, 그 밖은 합계. 값이 있는 회차끼리만.
                Agg.Auto -> c.kind == "score" || c.kind == "percent"
            }
            val kind = if (c.kind == "score") "number" else c.kind
            if (avg) "평균" to PathStats.format(ns.average(), kind, code)
            else "합계" to PathStats.format(ns.sum(), kind, code)
        }
        // 남이(다른 기록이) 이 기록을 링크한 것: 링크 칸 이름마다 열 하나, 맨 뒤에(2026-11-17).
        val back = list.associateWith(backlinks)
        val backKeys = back.values.flatten().map { it.first }.distinct()
        if (backKeys.isEmpty()) return Sheet(keyword, cols, rows, sums, self)
        val backCols = backKeys.map { Column(BACK_MARK + it, BACK_KIND) }
        val rows2 = rows.map { r ->
            val mineBack = back[r.group].orEmpty()
            r.copy(cells = r.cells + backKeys.map { k ->
                val bs = mineBack.filter { it.first == k }.map { it.second }.distinctBy { it.id }
                if (bs.isEmpty()) null else Cell(bs.joinToString(", ") { it.title }, links = bs.map { it.id })
            })
        }
        return Sheet(keyword, cols + backCols, rows2, sums + backCols.map { null }, self)
    }
}
