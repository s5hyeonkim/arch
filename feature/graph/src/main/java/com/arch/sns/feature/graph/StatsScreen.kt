package com.arch.sns.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.StatsPage
import com.arch.sns.core.domain.graph.StatsPeriod
import com.arch.sns.core.domain.graph.StatsRange
import com.arch.sns.core.domain.graph.StatsScope
import com.arch.sns.core.domain.graph.stats.Chart
import com.arch.sns.core.domain.graph.stats.ChartTab
import com.arch.sns.core.domain.graph.stats.GroupBar
import com.arch.sns.core.domain.graph.stats.GroupBy
import com.arch.sns.core.domain.graph.stats.Method
import com.arch.sns.core.domain.graph.stats.Role
import com.arch.sns.core.domain.graph.stats.Series
import com.arch.sns.core.domain.graph.stats.StatField
import com.arch.sns.core.domain.graph.stats.StatsPrefs
import com.arch.sns.core.domain.graph.stats.Summary
import com.arch.sns.core.domain.graph.stats.SummaryRow
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * 통계 화면(2026-11-14 다시, 명세 "통계 화면: 에어테이블식 요약 줄"). 기록 하나에서 연다. 전체 화면 창.
 * 위: ← 대상 이름 ▾(상위·하위로 옮기는 드롭박스), 총 N개 · [기간 ▾] [전체 ▾](나눠 보기: 전체 · 타이틀별 · 지역별 …), 바뀐 점 한두 줄.
 * 가운데: 항목마다 요약 한 줄(항목 · 요약 방법 ▾ · 값). 줄을 누르면 그래프 하나가 펼쳐지고, 묶으면 줄마다 묶음별 막대.
 * 아래: 자세히(계산으로 생기는 줄, ▾ 숨기기), 숨긴 것 칩, 이 기간의 기록.
 * 계산은 모두 core/domain `Summary`. 고른 요약 방법·역할은 계정에 저장한다(`StatsPrefs`, users/{uid}/settings/statsPrefs).
 */

private val Card = Color(0xFFFFFFFF)
private val CardLine = Color(0xFFEFEBE5)
private val Muted = Color(0xFF8E8A84)
private val Grid = Color(0xFFF1EEE9)
private val Up = Color(0xFF2F7D4F)
private val Down = Color(0xFFB4442F)
private val SeriesColors = listOf(Color(0xFF2A78D6), Color(0xFFEB6834), Color(0xFF1BAF7A), Color(0xFFEDA100))
private val OtherColor = Color(0xFFBDB8B0)
private val Blue = SeriesColors[0]

private fun num(d: Double, unit: String = ""): String =
    statNumber(if (unit == "원" || unit == "엔") Math.round(d).toDouble() else (d * 10).roundToInt() / 10.0) + unit
private fun ymd(ms: Long): String = fullDate(ms)

/** 기간 칩 글자. 나눠 보기 칩의 "전체"와 겹치지 않게 전체는 "전체 기간". */
private fun periodLabel(p: StatsPeriod) = if (p == StatsPeriod.All) "전체 기간" else p.label

@Composable
internal fun StatsScreen(
    graph: ConnectionGraph,
    block: GraphBlock,
    startScope: StatsScope,
    /** 고른 항목 역할·요약 방법(계정에 저장). */
    prefs: StatsPrefs,
    onPrefs: (StatsPrefs) -> Unit,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
) {
    // 머리의 이름이 드롭박스(2026-11-14): 상위 · 지금 · 하위(하위 기록이 있는 것)로 옮겨 다닌다. 범위 칩은 두지 않는다.
    // 고른 기록에 하위 기록이 있으면 그 하위 기록들을, 없으면 같은 이름으로 남긴 기록들을 센다. 맨 아래 "분류 전체".
    var target by remember(block.id) { mutableStateOf(block) }
    val canKind = remember(graph, target) { StatsScope.Kind in StatsPage.scopes(graph, target) }
    var scope by remember(block.id) { mutableStateOf(startScope.takeIf { it == StatsScope.Same || it in StatsPage.scopes(graph, block) } ?: StatsScope.Same) }
    fun goTo(b: GraphBlock) { target = b; scope = if (StatsPage.descendants(graph, b).isNotEmpty()) StatsScope.Children else StatsScope.Same }
    val parent = target.parentId?.let { graph.byId[it] }
    val kids = remember(graph, target) { graph.children[target.id].orEmpty().filter { graph.children[it.id].orEmpty().isNotEmpty() }.take(8) }
    var period by remember(block.id) { mutableStateOf(StatsPeriod.All) }
    var custom by remember(block.id) { mutableStateOf<StatsRange?>(null) }
    var group by remember(target.id, scope) { mutableStateOf<GroupBy?>(null) }
    var open by remember(target.id, scope) { mutableStateOf<StatField?>(null) }
    var pickTarget by remember { mutableStateOf(false) }
    var moreExtras by remember(target.id, scope) { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val all = remember(graph, target, scope) { StatsPage.records(graph, target, scope) }
    val range = StatsPage.range(all, period, System.currentTimeMillis(), custom, zone)
    val recs = StatsPage.inRange(all, range)
    val prev = if (period == StatsPeriod.All) emptyList() else StatsPage.inRange(all, StatsPage.previous(range))
    val roles = prefs.roles
    val picked = prefs.methods
    val rows = remember(recs, roles, picked) { Summary.rows(recs, roles, picked, zone) }
    // 하위 기록끼리(2026-11-15): 지금 기록 바로 아래 기록 하나가 한 묶음(그 아래에 추가한 기록 포함). 하위 기록 범위에서만.
    val branchOf: ((GraphBlock) -> GraphBlock?)? = if (scope != StatsScope.Children) null else { b ->
        var x: GraphBlock? = b
        var n = 0
        while (x != null && x.parentId != null && x.parentId != target.id && n++ < 12) x = graph.byId[x.parentId]
        x?.takeIf { it.parentId == target.id }
    }
    val options = remember(recs, rows, target.id, scope) { Summary.groupOptions(recs, rows, branchOf) }
    if (group != null && group !in options) group = null
    val groups = remember(recs, group, target.id) { group?.let { g -> Summary.groups(recs, g) { b -> branchOf?.invoke(b) } } }
    val news = remember(rows, recs, prev, period) { Summary.changes(rows, recs, prev, if (period == StatsPeriod.Custom) "기간" else period.label, zone) }
    val extras = remember(recs, rows) { Summary.extras(recs, rows, zone) }
    val canMove = parent != null || kids.isNotEmpty() || canKind || scope == StatsScope.Kind

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Paper.bg)) {
            Column(Modifier.fillMaxSize()) {
                // 상단 바: 왼쪽 ←, 페이지 타이틀(이름 드롭박스)은 항상 가운데.
                Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp)) {
                    Box(Modifier.align(Alignment.CenterStart).size(44.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                        Icon(GraphIcons.Back, contentDescription = "뒤로", tint = Paper.ink, modifier = Modifier.size(20.dp))
                    }
                    Box(Modifier.align(Alignment.Center).padding(horizontal = 48.dp)) {
                        Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = canMove) { pickTarget = true }.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (scope == StatsScope.Kind) "${target.keyword} 분류" else target.title, color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (canMove) Text("  ▾", color = Muted, fontSize = 12.sp)
                        }
                        DropdownMenu(expanded = pickTarget, onDismissRequest = { pickTarget = false }) {
                            @Composable
                            fun item(label: String, note: String, on: Boolean, indent: Boolean = false, onClick: () -> Unit) = DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text((if (indent) "    " else "") + label, fontSize = 14.sp, color = if (on) Paper.accentInk else Paper.ink, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                        if (note.isNotEmpty()) Text("  $note", fontSize = 11.5.sp, color = Muted, maxLines = 1)
                                    }
                                },
                                onClick = { pickTarget = false; onClick() },
                            )
                            parent?.let { p -> item(p.title, "상위", on = false) { goTo(p) } }
                            item(target.title, "", on = scope != StatsScope.Kind) { goTo(target) }
                            kids.forEach { k -> item(k.title, "하위", on = false, indent = true) { goTo(k) } }
                            if (canKind || scope == StatsScope.Kind) item("${target.keyword} 분류 전체", "", on = scope == StatsScope.Kind) { scope = StatsScope.Kind }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEAE8E5)))
                // 칩: 기간 · 전체(나눠 보기). 그 아래 총 N개.
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MenuChip(periodLabel(period), on = false, items = StatsPeriod.entries.map { periodLabel(it) to (it == period) }) { i ->
                        val p = StatsPeriod.entries[i]
                        if (p == StatsPeriod.Custom && custom == null) custom = range
                        period = p
                    }
                    if (options.isNotEmpty()) MenuChip(group?.label ?: "전체", on = group != null, items = listOf("전체" to (group == null)) + options.map { it.label to (it == group) }) { i ->
                        group = if (i == 0) null else options[i - 1]
                    }
                }
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 28.dp)) {
                    Text("총 ${recs.size}개", color = Paper.sub, fontSize = 12.5.sp, modifier = Modifier.padding(start = 2.dp, bottom = 8.dp))
                    if (period != StatsPeriod.All) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${ymd(range.from)} – ${ymd(range.to)}", color = Muted, fontSize = 12.sp)
                        if (period == StatsPeriod.Custom) {
                            val text = "${ymd(range.from).replace('.', '/')}~${ymd(range.to).replace('.', '/')}"
                            DateButton(text, range = true) { p ->
                                val a = p.substringBefore('~')
                                val b = p.substringAfter('~', a)
                                fun ms(d: String) = java.time.LocalDate.parse(d.replace('/', '-')).atStartOfDay(zone).toInstant().toEpochMilli()
                                runCatching { custom = StatsRange(ms(a), ms(b)) }
                            }
                        }
                    }
                    if (recs.isEmpty()) {
                        Text("이 기간에는 기록이 없어요", color = Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), textAlign = TextAlign.Center)
                    } else {
                        if (news.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFEEF4F8)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                            news.forEach { Text(it, color = Paper.accentInk, fontSize = 13.sp, lineHeight = 20.sp) }
                        }
                        val table = if (group == GroupBy.Children && groups != null) remember(groups, rows) { Summary.compare(groups, rows, zone = zone) } else null
                        if (table != null) CompareCard(target.title, table)
                        else if (rows.isEmpty()) Text("통계 낼 항목이 없어요", color = Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), textAlign = TextAlign.Center)
                        else ListCard {
                            Summary.visible(rows, group).forEachIndexed { i, r ->
                                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(CardLine))
                                SummaryLine(
                                    r, expanded = open == r.field,
                                    onToggle = { open = if (open == r.field) null else r.field },
                                    onMethod = { onPrefs(prefs.pick(r.fieldKey, it, r.guess.role)) },
                                    onRole = { onPrefs(prefs.toggle(r.fieldKey, it, r.guess.role, r.field.kind)) },
                                )
                                // 타이틀별로 나눴으면 막대를 눌러 그 기록의 통계로 들어간다(같은 이름으로 남긴 기록들, 머리 드롭박스의 "상위"로 돌아옴).
                                val onBar: ((String) -> Unit)? = if (group == GroupBy.Title) { name ->
                                    recs.lastOrNull { ConnectionGraph.normalize(it.title) == ConnectionGraph.normalize(name) }?.let { goTo(it) }
                                } else null
                                groups?.let { g -> GroupBars(remember(g, r.field, r.method) { Summary.groupBars(g, r.field, r.method, zone = zone) }, onBar) }
                                if (open == r.field) Expanded(r, recs, prev, range, zone, Summary.sumFields(rows))
                            }
                        }
                        val shownExtras = extras.filter { it.name !in prefs.hidden }
                        if (shownExtras.isNotEmpty()) {
                            Text("자세히", color = Paper.sub, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp, start = 4.dp))
                            ListCard {
                                (if (moreExtras) shownExtras else shownExtras.take(2)).forEachIndexed { i, e ->
                                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(CardLine))
                                    ExtraLine(e) { onPrefs(prefs.hide(e.name)) }
                                }
                                if (!moreExtras && shownExtras.size > 2) {
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(CardLine))
                                    Text("더 보기", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clickable { moreExtras = true }.padding(11.dp))
                                }
                            }
                        }
                        // 숨긴 것: 통계에서 뺀 항목, 목표로 보지 않게 숨긴 예산, 숨긴 자세히 줄. 누르면 되돌린다.
                        val hidden = remember(recs, prefs, extras) { Summary.hidden(recs, prefs, extras) }
                        if (hidden.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("숨긴 것", color = Muted, fontSize = 12.sp)
                            hidden.forEach { h ->
                                Text("${h.label} 다시 보기", color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0xFFEEF4F8)).clickable {
                                    onPrefs(when (h) {
                                        is Summary.Hidden.Field -> prefs.withoutRole(h.key)
                                        is Summary.Hidden.Goal -> prefs.withoutRole(h.key)
                                        is Summary.Hidden.Extra -> prefs.show(h.name)
                                    })
                                }.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                        // 기록 목록은 두지 않는다(2026-11-15): 뒤로 가면 원자 보기의 시간 줄로 돌아간다.
                    }
                }
            }
        }
    }
}

// ---------- 위쪽 칩 ----------

@Composable
private fun Chip(text: String, on: Boolean = false, arrow: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        Modifier.clip(shape).background(if (on) Color(0xFFEEF4F8) else Card).border(1.dp, if (on) Color(0xFFD5E4EE) else CardLine, shape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = if (on) Paper.accentInk else Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (arrow) Text(" ▾", color = Muted, fontSize = 10.sp)
    }
}

/** 누르면 목록이 열리는 칩. [items]는 (글자, 지금 고른 것인가). */
@Composable
private fun MenuChip(text: String, on: Boolean, items: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(text, on) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEachIndexed { i, (label, picked) ->
                DropdownMenuItem(
                    text = { Text(label, fontSize = 14.sp, color = if (picked) Paper.accentInk else Paper.ink, fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal) },
                    onClick = { open = false; onPick(i) },
                )
            }
        }
    }
}

// ---------- 요약 줄 ----------

@Composable
private fun ListCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).border(1.dp, CardLine, RoundedCornerShape(16.dp))) { content() }
}

/**
 * 항목 · 값 · 요약 방법 ▾. 줄을 누르면 그래프가 펼쳐진다. ▾ 목록은 요약 방법과, 가는 선 아래 "통계에서 빼기"(2026-11-14).
 * 목표(예산) 줄은 요약 방법 대신 "숨기기"(보통 숫자처럼 합계로). 나누는 값·목표는 이름으로 앱이 정하고 화면에서 묻지 않는다.
 */
@Composable
private fun SummaryLine(r: SummaryRow, expanded: Boolean, onToggle: () -> Unit, onMethod: (Method) -> Unit, onRole: (Role) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val goal = r.method == Method.GoalProgress
    Row(Modifier.fillMaxWidth().background(if (expanded) Color(0xFFFCFBF9) else Card).clickable(onClick = onToggle).padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(r.field.key, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(r.value.text, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        Box {
            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { menu = true }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!goal) Text(r.method.label, color = Muted, fontSize = 12.sp, maxLines = 1)
                Text(" ▾", color = Muted, fontSize = 10.sp)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                @Composable
                fun item(label: String, on: Boolean, color: Color = Paper.ink, onClick: () -> Unit) = DropdownMenuItem(
                    text = { Text(label, fontSize = 14.sp, color = if (on) Paper.accentInk else color, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) },
                    onClick = { menu = false; onClick() },
                )
                if (goal) item("숨기기", false) { onRole(Role.Goal) }
                else r.methods.forEach { m -> item(m.label, m == r.method) { onMethod(m) } }
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(CardLine))
                item("통계에서 빼기", false, Paper.sub) { onRole(Role.None) }
            }
        }
    }
}

/** 자세히 줄 하나: 이름 · 요약 · 값 ▾(숨기기). */
@Composable
private fun ExtraLine(e: com.arch.sns.core.domain.graph.stats.ExtraRow, onHide: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(e.name, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(e.value, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        Box {
            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { menu = true }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e.method, color = Muted, fontSize = 12.sp, maxLines = 1)
                Text(" ▾", color = Muted, fontSize = 10.sp)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("숨기기", fontSize = 14.sp, color = Paper.ink) }, onClick = { menu = false; onHide() })
            }
        }
    }
}

/**
 * 하위 기록끼리 비교 표(2026-11-15). 위에 한 줄 설명, 열은 하위 기록(3개까지), 줄은 기록 수와 숫자 항목(요약 방법은 이름 아래 작게),
 * 줄마다 가장 큰 값은 진하게. 글자 항목은 표에 넣지 않고 아래 안내로.
 */
@Composable
private fun CompareCard(parent: String, t: Summary.CompareTable) {
    Text(
        "$parent 의 하위 기록끼리 비교해요. 하위 기록 아래에 추가한 기록도 함께 셌어요.".replace(" 의 ", "의 "),
        color = Color(0xFF3C3A36), fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
    )
    ListCard {
        @Composable
        fun line(name: String, sub: String?, cells: List<String>, best: Int?, head: Boolean = false) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.1f)) {
                    Text(name, color = Paper.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sub != null) Text(sub, color = Muted, fontSize = 11.sp)
                }
                cells.forEachIndexed { i, c ->
                    Text(
                        c, color = if (head || i == best) Paper.accentInk.takeIf { !head } ?: Paper.ink else Color(0xFF5C5953),
                        fontSize = 13.sp, fontWeight = if (head || i == best) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 6.dp),
                    )
                }
            }
        }
        line("", null, t.names, null, head = true)
        Box(Modifier.fillMaxWidth().height(1.dp).background(CardLine))
        line("기록 수", null, t.counts.map { "${it}개" }, null)
        t.rows.forEachIndexed { i, (r, vs) ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(CardLine))
            line(r.field.key, r.method.label, vs.map { it?.text ?: "–" }, t.best(i))
        }
    }
    Text(
        "줄마다 가장 큰 값을 진하게 보여요. 글자 항목은 '전체'로 돌아가 항목별로 나눠 보세요.",
        color = Muted, fontSize = 11.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}

/** 묶음별 작은 막대(값 큰 순). 기록 2개 미만 묶음은 흐리게. */
@Composable
private fun GroupBars(bars: List<GroupBar>, onPick: ((String) -> Unit)? = null) {
    if (bars.isEmpty()) return
    val most = bars.maxOf { it.value.number }.takeIf { it > 0 } ?: 1.0
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
        bars.forEach { b ->
            Row(Modifier.fillMaxWidth().then(if (onPick != null && b.name != Summary.UNKNOWN) Modifier.clickable { onPick(b.name) } else Modifier).padding(vertical = 3.dp).alpha(if (b.thin) 0.5f else 1f), verticalAlignment = Alignment.CenterVertically) {
                Text(b.name, color = if (onPick != null) Paper.accentInk else Paper.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(72.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Grid)) {
                    val f = (b.value.number / most).toFloat().coerceIn(0f, 1f)
                    if (f > 0f) Box(Modifier.fillMaxWidth(f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Blue))
                }
                Text(b.value.text, color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(92.dp))
            }
        }
    }
}

// ---------- 펼친 그래프 ----------

@Composable
private fun Expanded(r: SummaryRow, recs: List<GraphBlock>, prev: List<GraphBlock>, range: StatsRange, zone: ZoneId, sums: List<StatField>) {
    val tabs = remember(r.field, r.method, prev.isEmpty()) { Summary.tabs(r.field, r.method, hasPrev = prev.isNotEmpty()) }
    if (tabs.isEmpty()) return
    var tab by remember(r.field, r.method) { mutableStateOf(tabs.first()) }
    val now = tab.takeIf { it in tabs } ?: tabs.first()
    val chart = remember(now, recs, prev, r.field, range) { Summary.chart(now, recs, prev, r.field, range, zone, sums) }
    Column(Modifier.fillMaxWidth().background(Color(0xFFFCFBF9)).padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
        if (tabs.size > 1) Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            tabs.forEach { t ->
                val on = t == now
                Column(Modifier.clickable { tab = t }.padding(vertical = 2.dp)) {
                    Text(t.label, color = if (on) Paper.accentInk else Muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    Box(Modifier.padding(top = 2.dp).width(if (on) 24.dp else 0.dp).height(2.dp).background(Paper.accentInk))
                }
            }
        }
        when (chart) {
            null -> Text("그릴 값이 없어요", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
            is Chart.Bars -> BarsChart(chart)
            is Chart.Lines -> LinesChart(chart)
            is Chart.Stack -> StackChart(chart)
            is Chart.Rows -> RowsChart(chart)
            is Chart.Compare -> CompareChart(chart)
            is Chart.Calendar -> CalendarChart(chart)
        }
    }
}

private fun seriesColor(names: List<String>, k: Int): Color = if (names.size == 1) Blue else if (names[k] == Series.OTHERS) OtherColor else SeriesColors[k % SeriesColors.size]

@Composable
private fun Legend(names: List<String>) {
    if (names.size < 2) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        names.forEachIndexed { k, n ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(seriesColor(names, k)))
                Text(" $n", color = Paper.sub, fontSize = 11.5.sp, maxLines = 1)
            }
        }
    }
}

/** 세로 막대. 0은 막대 없이 글자만. 축 글자는 6개 안팎만. */
@Composable
private fun BarsChart(c: Chart.Bars) {
    val measurer = rememberTextMeasurer()
    val ink = Paper.ink
    Canvas(Modifier.fillMaxWidth().height(132.dp)) {
        val n = c.values.size
        if (n == 0) return@Canvas
        val top = 16.dp.toPx(); val bot = 18.dp.toPx()
        val base = size.height - bot
        val most = c.values.max().takeIf { it > 0 } ?: 1.0
        val slot = size.width / n
        val bw = minOf(28.dp.toPx(), slot * 0.7f)
        val step = ceil(n / 6.0).toInt().coerceAtLeast(1)
        val iMax = c.values.indexOf(c.values.max())
        drawLine(Color(0xFFE3E0DB), Offset(0f, base), Offset(size.width, base), 1f)
        c.values.forEachIndexed { i, v ->
            val x = slot * i + (slot - bw) / 2
            val h = ((base - top) * (v / most)).toFloat()
            if (v > 0) drawRoundRect(Blue, Offset(x, base - h), Size(bw, h), CornerRadius(4.dp.toPx()))
            if (n <= 8 || i == iMax) {
                val m = measurer.measure(c.texts[i], TextStyle(color = if (v > 0) ink else Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold))
                drawText(m, topLeft = Offset((x + bw / 2 - m.size.width / 2).coerceIn(0f, size.width - m.size.width), base - h - m.size.height - 2.dp.toPx()))
            }
            if (i % step == 0) {
                val m = measurer.measure(c.labels[i].take(7), TextStyle(color = Muted, fontSize = 10.sp))
                drawText(m, topLeft = Offset((x + bw / 2 - m.size.width / 2).coerceIn(0f, size.width - m.size.width), size.height - m.size.height))
            }
        }
    }
}

/** 꺾은선. 선이 하나면 끝에 마지막 값, 여럿이면 4색 + 회색과 아래 범례. 빈 구간에서 선을 끊는다. */
@Composable
private fun LinesChart(c: Chart.Lines) {
    val measurer = rememberTextMeasurer()
    val ink = Paper.ink
    val single = c.names.size == 1
    Canvas(Modifier.fillMaxWidth().height(132.dp)) {
        val all = c.values.flatten().filterNotNull() + listOfNotNull(c.goal)
        val n = c.labels.size
        if (all.isEmpty() || n == 0) return@Canvas
        val last = if (single && c.last.isNotEmpty()) measurer.measure(c.last, TextStyle(color = ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)) else null
        val pl = 6.dp.toPx(); val pr = (last?.size?.width?.toFloat() ?: 0f) + 12.dp.toPx(); val top = 12.dp.toPx(); val bot = 18.dp.toPx()
        val base = size.height - bot
        val lo = all.min(); val hi = all.max()
        val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        fun x(i: Int) = if (n == 1) (pl + size.width - pr) / 2 else pl + (size.width - pl - pr) * i / (n - 1)
        fun y(v: Double) = top + (base - top) * (1f - ((v - (lo - span * 0.1)) / (span * 1.2)).toFloat())
        drawLine(Color(0xFFE3E0DB), Offset(pl, base), Offset(size.width - 6.dp.toPx(), base), 1f)
        // 목표: 가로 점선과 이름(예산 170만 원). 선을 넘으면 넘은 것이 보인다.
        c.goal?.let { g ->
            val gy = y(g)
            drawLine(Muted, Offset(pl, gy), Offset(size.width - 6.dp.toPx(), gy), 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            val m = measurer.measure(c.goalText, TextStyle(color = Muted, fontSize = 10.sp))
            drawText(m, topLeft = Offset(pl, gy - m.size.height - 2.dp.toPx()))
        }
        c.values.forEachIndexed { k, vs ->
            val color = seriesColor(c.names, k)
            val path = Path()
            var pen = false
            vs.forEachIndexed { i, v ->
                if (v == null) { pen = false; return@forEachIndexed }
                if (pen) path.lineTo(x(i), y(v)) else path.moveTo(x(i), y(v))
                pen = true
            }
            drawPath(path, color, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
            vs.forEachIndexed { i, v ->
                if (v == null) return@forEachIndexed
                val alone = vs.getOrNull(i - 1) == null && vs.getOrNull(i + 1) == null
                if (alone || n <= 12) drawCircle(color, 3.dp.toPx(), Offset(x(i), y(v)))
            }
            if (last != null) {
                val i = vs.indexOfLast { it != null }
                if (i >= 0) {
                    drawCircle(color, 4.5.dp.toPx(), Offset(x(i), y(vs[i]!!)))
                    drawText(last, topLeft = Offset((x(i) + 8.dp.toPx()).coerceAtMost(size.width - last.size.width), y(vs[i]!!) - last.size.height / 2f))
                }
            }
        }
        val axis = TextStyle(color = Muted, fontSize = 10.sp)
        val marks = if (n >= 5) listOf(0, n / 2, n - 1) else listOf(0, n - 1).distinct()
        marks.forEach { i ->
            val m = measurer.measure(c.labels[i], axis)
            drawText(m, topLeft = Offset((x(i) - m.size.width / 2).coerceIn(0f, size.width - m.size.width), size.height - m.size.height))
        }
    }
    Legend(c.names)
}

/** 쌓인 막대(칸 사이 2px). */
@Composable
private fun StackChart(c: Chart.Stack) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(132.dp)) {
        val n = c.bars.size
        if (n == 0) return@Canvas
        val top = 8.dp.toPx(); val bot = 18.dp.toPx()
        val base = size.height - bot
        val most = c.bars.maxOf { it.sum() }.takeIf { it > 0 } ?: 1
        val slot = size.width / n
        val bw = minOf(28.dp.toPx(), slot * 0.7f)
        val step = ceil(n / 6.0).toInt().coerceAtLeast(1)
        drawLine(Color(0xFFE3E0DB), Offset(0f, base), Offset(size.width, base), 1f)
        c.bars.forEachIndexed { i, bar ->
            val x = slot * i + (slot - bw) / 2
            var y = base
            bar.forEachIndexed { k, v ->
                if (v <= 0) return@forEachIndexed
                val h = (base - top) * v / most
                drawRoundRect(seriesColor(c.names, k), Offset(x, y - h + 1f), Size(bw, (h - 2f).coerceAtLeast(1f)), CornerRadius(2.dp.toPx()))
                y -= h
            }
            if (i % step == 0) {
                val m = measurer.measure(c.labels[i], TextStyle(color = Muted, fontSize = 10.sp))
                drawText(m, topLeft = Offset((x + bw / 2 - m.size.width / 2).coerceIn(0f, size.width - m.size.width), size.height - m.size.height))
            }
        }
    }
    Legend(c.names)
}

/** 가로 막대(비율). */
@Composable
private fun RowsChart(c: Chart.Rows) {
    val most = c.rows.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
    c.rows.forEach { (name, v, right) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = Paper.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(84.dp))
            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Grid)) {
                val f = (v / most).toFloat().coerceIn(0f, 1f)
                if (f > 0f) Box(Modifier.fillMaxWidth(f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Blue))
            }
            Text(right, color = Paper.sub, fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(84.dp))
        }
    }
}

/** 달력(2026-11-14): 달마다 월~일 7칸, 기간에 든 날은 파란 칸. 최근 3달까지. */
@Composable
private fun CalendarChart(c: Chart.Calendar) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        c.months.forEach { m ->
            Column(Modifier.width(196.dp)) {
                Text(m.label, color = Paper.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
                Row { listOf("월", "화", "수", "목", "금", "토", "일").forEach { Text(it, color = Muted, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp)) } }
                val cells = List(m.firstDow) { 0 } + (1..m.days).toList()
                cells.chunked(7).forEach { week ->
                    Row {
                        week.forEach { d ->
                            val on = d in m.marked
                            Box(Modifier.size(28.dp).padding(2.dp).clip(RoundedCornerShape(6.dp)).background(if (on) Blue else Color.Transparent), contentAlignment = Alignment.Center) {
                                if (d > 0) Text("$d", color = if (on) Color.White else Paper.sub, fontSize = 10.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 기간 비교: 이전과 이번 합계 막대 두 개, 막대 안은 달마다 칸. 칸을 누르면 그 달 값. */
@Composable
private fun CompareChart(c: Chart.Compare) {
    var picked by remember(c) { mutableStateOf<String?>(null) }
    val most = maxOf(c.prev.sumOf { it.second }, c.cur.sumOf { it.second }).takeIf { it > 0 } ?: 1.0
    @Composable
    fun bar(label: String, cells: List<Triple<String, Double, String>>, text: String, color: Color) {
        val total = cells.sumOf { it.second }
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Paper.sub, fontSize = 12.sp, modifier = Modifier.width(36.dp))
            Box(Modifier.weight(1f).height(22.dp)) {
                if (total > 0) Row(Modifier.fillMaxWidth((total / most).toFloat().coerceIn(0.02f, 1f)).height(22.dp).clip(RoundedCornerShape(5.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    cells.filter { it.second > 0 }.forEachIndexed { i, cell ->
                        Box(Modifier.weight((cell.second / total).toFloat().coerceAtLeast(0.01f)).fillMaxSize().background(color.copy(alpha = if (i % 2 == 0) 1f else 0.78f)).clickable { picked = "${cell.first} ${cell.third}" })
                    }
                }
            }
            Text(if (total > 0) text else "0", color = Paper.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(84.dp))
        }
    }
    bar("이전", c.prev, c.prevText, OtherColor)
    bar("이번", c.cur, c.curText, Blue)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(picked ?: "칸을 누르면 그 달 값을 보여줘요", color = if (picked != null) Paper.ink else Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        c.change?.let { d -> Text("${if (d > 0) "+" else if (d < 0) "−" else ""}${kotlin.math.abs(d)}%", color = if (d > 0) Up else if (d < 0) Down else Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    }
}

// ---------- 기록 목록 ----------

@Composable
private fun RecordRow(m: GraphBlock, current: Boolean, scope: StatsScope, onOpen: (String) -> Unit) {
    val money = StatsPage.money(m).groupBy { it.unit }.map { (u, l) -> num(l.sumOf { it.amount }, u) }.joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp)).background(Card)
            .border(1.dp, if (current) Paper.accentInk else CardLine, RoundedCornerShape(12.dp)).clickable { onOpen(m.id) }.padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(ymd(m.createdAt), color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(88.dp))
        val body = if (scope == StatsScope.Same) m.fields.joinToString(" · ") { "${it.key} ${it.text}" }.ifEmpty { "항목 없음" } else "${m.title} · @${m.keyword}"
        Text(body, color = Color(0xFF5C5953), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (scope != StatsScope.Same && money.isNotEmpty()) Text("  $money", color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (current) Text("  지금", color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** 이름이 가격 같은 숫자 항목(통화 자료형이 아니어도 합계를 보여 준다, 2026-11-12). */
internal fun isPriceKey(key: String): Boolean {
    val k = key.replace(" ", "")
    return listOf("가격", "금액", "비용", "요금", "값", "가격(원)", "지출", "결제").any { k.contains(it) } || k.endsWith("비") || k.endsWith("료")
}
