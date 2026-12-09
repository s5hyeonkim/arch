package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTable

/*
 * 표 공통(색·칸·편집 상태)(2026-11-17).
 */

// 표 바탕은 앱 paper·accent(순백 없음, 2026-11-17).
internal val TableBg get() = Paper.bg
internal val Grid get() = Paper.line
internal val CellBg get() = TableBg
internal val RowH = 40.dp
internal val HeadH = 30.dp
internal val NumW = 28.dp
internal val TitleW = 132.dp
internal val AddColW = 88.dp

internal fun widthOf(c: RecordTable.Column): Dp = when (c.kind) {
    "score", "check" -> 64.dp
    "money", "number", "percent" -> 104.dp
    else -> 148.dp
}

/** 표 색(2026-11-17): 분류(원자) 색에서 뽑는다. 머리 줄은 원자 색 그대로, 번호·합계·추가 칸은 바탕에 원자 색을 옅게 섞는다. */
internal class Tone(c: Color) {
    private val dark = com.arch.sns.core.designsystem.ArchPaper.dark
    // 다크(2026-11-18 다시): 밝은 분류 색을 머리 줄에 그대로 칠하면 어두운 표 위에서 눈부신 띠가 된다.
    // 다크는 분류 색을 남색 바탕에 섞은 **물든 머리**에 글자를 분류 색으로, 번호·추가 칸·격자는 더 옅게.
    // 2026-11-19: 다크 대비를 올림(머리 0.30→0.42, 번호 0.13→0.20, 격자 0.16→0.28).
    val head = if (dark) androidx.compose.ui.graphics.lerp(TableBg, c, 0.42f) else c
    /** 머리 줄 글자: 밝은 모드는 진한 먹색, 다크는 분류 색(물든 머리 위에서 밝게). */
    val headInk = if (dark) androidx.compose.ui.graphics.lerp(c, Color.White, 0.55f) else Paper.onKeyword
    val num = androidx.compose.ui.graphics.lerp(TableBg, c, if (dark) 0.20f else 0.38f)
    /** 합계·평균 줄은 원자 색이 아닌 앱 회색(2026-11-17). */
    val sum = Paper.chip
    /** 추가 칸에 글을 쓰는 동안의 테두리. 다크는 분류 색 그대로(밝게). */
    val ring = if (dark) c else androidx.compose.ui.graphics.lerp(c, Paper.ink, 0.35f)
    val add = androidx.compose.ui.graphics.lerp(TableBg, c, if (dark) 0.11f else 0.12f)
    val grid = androidx.compose.ui.graphics.lerp(Grid, c, if (dark) 0.28f else 0.35f)
}

internal val LocalGrid = androidx.compose.runtime.compositionLocalOf { Grid }

/**
 * 표 겉면 유리 질감(2026-11-18): 종이를 조금 비치게, 위쪽에 옅은 빛, 가는 흰빛 테두리.
 * 다크(2026-11-19 반짝이게): 바탕을 더 불투명하게(94→88%) 해 글자가 잘 보이고, 테두리는 왼쪽 위 별빛에서
 * 오른쪽 아래 하늘빛으로 흐르는 빛 띠, 가장자리에 작은 별 반짝임(고정 자리, 움직이지 않음).
 */
internal fun Modifier.tableGlass(shape: androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)): Modifier {
    val dark = com.arch.sns.core.designsystem.ArchPaper.dark
    val base = this
        .clip(shape)
        .background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(TableBg.copy(alpha = if (dark) 0.94f else 0.95f), TableBg.copy(alpha = if (dark) 0.88f else 0.87f)),
            ),
        )
        .background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (dark) 0.10f else 0.22f),
                0.35f to Color.White.copy(alpha = 0f),
            ),
        )
    if (!dark) return base.border(1.dp, Color.White.copy(alpha = 0.45f), shape)
    val star = com.arch.sns.core.designsystem.ArchColors.starlight
    val glow = com.arch.sns.core.designsystem.ArchColors.accentGlow
    return base
        .border(
            1.dp,
            androidx.compose.ui.graphics.Brush.linearGradient(
                0f to star.copy(alpha = 0.75f),
                0.35f to Color.White.copy(alpha = 0.14f),
                0.7f to Color.White.copy(alpha = 0.10f),
                1f to glow.copy(alpha = 0.60f),
            ),
            shape,
        )
        .drawWithContent {
            drawContent()
            // 가장자리 반짝임: 폭에 비례한 고정 자리 몇 개. 큰 별 하나는 십자 빛.
            val d = density
            GLINTS.forEach { (fx, fy, r, a) ->
                val o = androidx.compose.ui.geometry.Offset(size.width * fx, size.height * fy)
                drawCircle(star.copy(alpha = a), radius = r * d, center = o)
            }
            val o = androidx.compose.ui.geometry.Offset(size.width * 0.06f, 2.5f * d)
            val l = 5f * d
            drawLine(star.copy(alpha = 0.8f), o.copy(x = o.x - l), o.copy(x = o.x + l), strokeWidth = 0.8f * d)
            drawLine(star.copy(alpha = 0.8f), o.copy(y = o.y - l * 0.6f), o.copy(y = o.y + l * 0.6f), strokeWidth = 0.8f * d)
            drawCircle(Color.White.copy(alpha = 0.9f), radius = 1.2f * d, center = o)
        }
}

/** 다크 표 반짝임 자리(가로 비율, 세로 비율, 반지름 dp, 진하기). 가장자리 근처만. */
private data class Glint(val fx: Float, val fy: Float, val r: Float, val a: Float)

private val GLINTS = listOf(
    Glint(0.22f, 0.012f, 0.9f, 0.55f),
    Glint(0.48f, 0.008f, 0.6f, 0.40f),
    Glint(0.81f, 0.015f, 0.8f, 0.50f),
    Glint(0.995f, 0.30f, 0.7f, 0.45f),
    Glint(0.94f, 0.992f, 0.9f, 0.55f),
    Glint(0.63f, 0.995f, 0.6f, 0.35f),
    Glint(0.006f, 0.62f, 0.6f, 0.35f),
)

/** 머리 줄 글자 색([Tone.headInk], 2026-11-18). */
internal val LocalHeadInk = androidx.compose.runtime.compositionLocalOf { Paper.onKeyword }


internal class TableOps {
    /** 정렬(2026-11-19): 표 열쇠 → 정렬. 앱을 쓰는 동안만. */
    var sorts by mutableStateOf<Map<String, RecordTable.Sort>>(emptyMap())
    fun sortOf(sheet: RecordTable.Sheet): RecordTable.Sort? = sorts[hideKey(sheet)]
    fun setSort(sheet: RecordTable.Sheet, s: RecordTable.Sort?) {
        sorts = if (s == null) sorts - hideKey(sheet) else sorts + (hideKey(sheet) to s)
    }
    /** 선택 열 거르기(2026-11-19): 표 열쇠([hideKey]) → 거르기. 표마다 열 하나, 앱을 쓰는 동안만. */
    var filters by mutableStateOf<Map<String, RecordTable.ChoiceFilter>>(emptyMap())
    /** 거르기 전 표의 선택 열 옵션과 줄 수(표 열쇠 → 열 → (옵션, 수)). */
    var choiceCounts: Map<String, Map<String, List<Pair<String, Int>>>> = emptyMap()
    fun filterOf(sheet: RecordTable.Sheet): RecordTable.ChoiceFilter? = filters[hideKey(sheet)]
    fun setFilter(sheet: RecordTable.Sheet, f: RecordTable.ChoiceFilter?) {
        filters = if (f == null || f.values.isEmpty()) filters - hideKey(sheet) else filters + (hideKey(sheet) to f)
    }
    /** 열지 물어볼 주소(2026-11-19): URL 칸 아이콘을 누르면. */
    var askUrl by mutableStateOf<String?>(null)
    /** 열 숨기기(2026-11-19): 표 열쇠([hideKey]) → 숨긴 열 이름. 이 기기에만 저장. */
    var hidden by mutableStateOf<Map<String, Set<String>>>(emptyMap())
    var setHidden: (String, Set<String>) -> Unit = { _, _ -> }
    fun hiddenOf(sheet: RecordTable.Sheet): List<String> = hidden[hideKey(sheet)].orEmpty().toList()
    fun hideCol(sheet: RecordTable.Sheet, key: String) = setHidden(hideKey(sheet), hidden[hideKey(sheet)].orEmpty() + key)
    /** [key]가 null이면 모두 보이기. */
    fun showCol(sheet: RecordTable.Sheet, key: String?) =
        setHidden(hideKey(sheet), if (key == null) emptySet() else hidden[hideKey(sheet)].orEmpty() - key)
    /** 열 순서(2026-11-19): 표 열쇠 → 열 이름 순서. 이 기기에만 저장. */
    var order by mutableStateOf<Map<String, List<String>>>(emptyMap())
    var setOrder: (String, List<String>) -> Unit = { _, _ -> }
    /** [sheet](지금 보이는 표)에서 [key] 열을 [delta]칸. 숨긴 열은 뒤에 이어 둔다. */
    fun moveCol(sheet: RecordTable.Sheet, key: String, delta: Int) {
        val shown = sheet.columns.filter { it.kind != RecordTable.NEW_KIND }.map { it.key }
        val next = RecordTable.moveKey(shown, key, delta)
        if (next == shown) return
        val rest = order[hideKey(sheet)].orEmpty().filter { it !in next }
        setOrder(hideKey(sheet), next + rest)
    }
    /** id로 기록 찾기(선택 칸 옵션 색을 조상 정의에서 찾을 때, 2026-11-19). */
    var blockOf: (String) -> com.arch.sns.core.domain.graph.GraphBlock? = { null }
    var canEdit: (com.arch.sns.core.domain.graph.GraphBlock) -> Boolean = { false }
    var saveCell: (String, List<Map<String, Any?>>) -> Unit = { _, _ -> }
    var renameTitle: (String, String, Boolean) -> Unit = { _, _, _ -> }
    var deleteRow: (String) -> Unit = {}
    /** 메뉴가 열린 줄(묶음 열쇠). */
    var rowMenu by mutableStateOf<String?>(null)
    var renameRow by mutableStateOf<String?>(null)
    /** 메뉴가 열린 열: (표 열쇠, 항목 이름). */
    var colMenu by mutableStateOf<Pair<String, String>?>(null)
    var renameCol by mutableStateOf<Pair<String, String>?>(null)
    var dropCol by mutableStateOf<Pair<RecordTable.Sheet, RecordTable.Column>?>(null)
    /** 자료형 바꾸기 확인(2026-11-18): 일괄 적용·변환/비움 전에 묻는다. */
    var askRetype by mutableStateOf<RetypeAsk?>(null)
    var askAll by mutableStateOf<Pair<RecordPath.Group, String>?>(null)
    /** 링크를 고치는 칸(2026-11-17). */
    var linkEdit by mutableStateOf<Triple<RecordTable.Sheet, RecordTable.Row, RecordTable.Column>?>(null)
    var search: (String) -> List<com.arch.sns.core.domain.graph.GraphBlock> = { emptyList() }

    fun rename(g: RecordPath.Group, title: String) {
        if (g.instances.size > 1) askAll = g to title else renameTitle(g.latest.id, title, false)
    }

    /** 내 기록 가운데 그 항목이 있는 기록. */
    fun owners(sheet: RecordTable.Sheet, c: RecordTable.Column) = sheet.rows.map { it.visit }.distinctBy { it.id }.filter { b ->
        canEdit(b) && b.wire.any { it["key"] == c.key && (c.kind == RecordTable.NEW_KIND || GraphWire.kindOf(it) == c.kind) }
    }

    fun renameColumn(sheet: RecordTable.Sheet, c: RecordTable.Column, name: String) {
        owners(sheet, c).forEach { b -> saveCell(b.id, RecordTable.renameKey(b, c, name)) }
    }

    /** 이름만 바꾸거나, 자료형은 확인 뒤 [confirmRetype]로. */
    fun applyColumnEdit(sheet: RecordTable.Sheet, c: RecordTable.Column, name: String, kind: String) {
        if (kind == c.kind || c.kind == RecordTable.NEW_KIND) {
            retypeColumn(sheet, c, name, kind)
            return
        }
        askRetype = RetypeAsk(sheet, c, name, kind, owners(sheet, c).size)
    }

    fun confirmRetype() {
        val a = askRetype ?: return
        askRetype = null
        retypeColumn(a.sheet, a.column, a.name, a.kind)
    }

    /** 이름과 자료형 바꾸기: 내 기록마다. 가능하면 변환, 안 되면 값 비움(2026-11-18). 선택으로 바꿀 때는 열 값을 옵션으로 모은다. */
    fun retypeColumn(sheet: RecordTable.Sheet, c: RecordTable.Column, name: String, kind: String) {
        val owned = owners(sheet, c)
        val like = RecordTable.choiceLikeOf(owned, c, name, kind)
        owned.forEach { b -> RecordTable.retype(b, c, name, kind, like)?.let { saveCell(b.id, it) } }
    }

    /** 옵션 고치기(12-09): 내 기록마다 그 선택 칸의 옵션·색·값을 [rows]대로. */
    fun editOptions(sheet: RecordTable.Sheet, c: RecordTable.Column, rows: List<com.arch.sns.core.domain.graph.OptionEdit.Row>) {
        owners(sheet, c).forEach { b ->
            val next = b.wire.map { f -> if (f["key"] == c.key) com.arch.sns.core.domain.graph.OptionEdit.apply(f, rows) else f }
            if (next != b.wire) saveCell(b.id, next)
        }
    }

    fun dropColumn(sheet: RecordTable.Sheet, c: RecordTable.Column) {
        owners(sheet, c).forEach { b -> saveCell(b.id, RecordTable.withCell(b, c, null)) }
    }
}

/** 표 열 자료형 바꾸기 확인용. */
internal data class RetypeAsk(
    val sheet: RecordTable.Sheet,
    val column: RecordTable.Column,
    val name: String,
    val kind: String,
    val count: Int,
)

internal fun sheetKey(s: RecordTable.Sheet) = "${s.keyword}|${s.self}"

internal val LocalOps = androidx.compose.runtime.staticCompositionLocalOf<TableOps?> { null }


internal class CellEdit(
    val canEdit: (com.arch.sns.core.domain.graph.GraphBlock) -> Boolean,
    val editing: Pair<String, Int>?,
    val setEditing: (Pair<String, Int>?) -> Unit,
    val save: (String, List<Map<String, Any?>>) -> Unit,
    val ring: Color,
)

@Composable
internal fun rememberCellEdit(
    keyword: String,
    canEdit: (com.arch.sns.core.domain.graph.GraphBlock) -> Boolean,
    save: (String, List<Map<String, Any?>>) -> Unit,
    ring: Color,
): CellEdit {
    var editing by remember(keyword) { mutableStateOf<Pair<String, Int>?>(null) }
    return CellEdit(canEdit, editing, { editing = it }, save, ring)
}

/**
 * 분류 하나를 골랐을 때: 번호·타이틀 열 고정, 나머지 가로 스크롤.
 * 맨 아래 새 줄(흐린 `새 타이틀`)과 맨 오른쪽 새 열(흐린 `새 항목`)이 늘 있다(2026-11-17).
 * **칸을 옮기는 즉시 서버로**: 새 줄은 타이틀이 있으면 바로 기록 줄이 되고(아래에 빈 새 줄), 새 열은 이름과 값이 있으면 바로 진짜 열이 된다(오른쪽에 빈 새 열).
 * 손가락이 가 있던 칸은 새로 생긴 줄·열의 고치기 칸으로 이어진다. 앱이 뒤로 가거나 화면을 떠날 때도 보낸다.
 */
/** 숨긴 열 저장 열쇠: 분류마다(이 기록 표는 따로). */
internal fun hideKey(sheet: RecordTable.Sheet): String = (if (sheet.self) "self:" else "kw:") + sheet.keyword

private const val HIDE_PREFS = "arch_table_hidden"
private const val ORDER_PREFS = "arch_table_order"
private const val ORDER_SEP = "\u001F"

internal fun loadOrder(context: android.content.Context): Map<String, List<String>> =
    context.getSharedPreferences(ORDER_PREFS, android.content.Context.MODE_PRIVATE).all.mapNotNull { (k, v) ->
        (v as? String)?.split(ORDER_SEP)?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }?.let { k to it }
    }.toMap()

internal fun saveOrder(context: android.content.Context, key: String, keys: List<String>) {
    val e = context.getSharedPreferences(ORDER_PREFS, android.content.Context.MODE_PRIVATE).edit()
    if (keys.isEmpty()) e.remove(key) else e.putString(key, keys.joinToString(ORDER_SEP))
    e.apply()
}

internal fun loadHidden(context: android.content.Context): Map<String, Set<String>> =
    context.getSharedPreferences(HIDE_PREFS, android.content.Context.MODE_PRIVATE).all.mapNotNull { (k, v) ->
        @Suppress("UNCHECKED_CAST")
        (v as? Set<String>)?.takeIf { it.isNotEmpty() }?.let { k to it.toSet() }
    }.toMap()

internal fun saveHidden(context: android.content.Context, key: String, cols: Set<String>) {
    val e = context.getSharedPreferences(HIDE_PREFS, android.content.Context.MODE_PRIVATE).edit()
    if (cols.isEmpty()) e.remove(key) else e.putStringSet(key, cols)
    e.apply()
}

internal fun loadAggs(context: android.content.Context): Map<String, RecordTable.Agg> =
    context.getSharedPreferences(AGG_PREFS, android.content.Context.MODE_PRIVATE).all.mapNotNull { (k, v) ->
        when (v) { "sum" -> k to RecordTable.Agg.Sum; "avg" -> k to RecordTable.Agg.Average; else -> null }
    }.toMap()

internal fun saveAgg(context: android.content.Context, key: String, agg: RecordTable.Agg) {
    context.getSharedPreferences(AGG_PREFS, android.content.Context.MODE_PRIVATE).edit()
        .putString(key, if (agg == RecordTable.Agg.Sum) "sum" else "avg").apply()
}

/** 맨 아래 줄 타이틀 칸: `총 5개`(2026-11-17). */
internal val KeyW = 140.dp
internal val ValW = 196.dp

