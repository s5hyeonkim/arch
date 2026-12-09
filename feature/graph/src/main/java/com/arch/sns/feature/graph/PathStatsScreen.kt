package com.arch.sns.feature.graph

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.stats.PathStats

/*
 * 길 찾기 통계(2026-11-16, 명세 "통계 화면", "이 기록 탭", 시안 "원자 길 찾기"). 앱 상단 바 없이 화면 전체.
 * 머리: 가운데 표제(타이틀 24sp). Fold·Tablet 본문은 폭을 나눠 항목 2열(2026-11-17).
 * 몸: 흰 카드. 계산은 core/domain PathStats.
 */

// 앱의 밤하늘에 맞춘 색(2026-11-17): 길 찾기와 같은 남색 바탕, 유리 카드, 별빛 글자, 분류 색 포인트.
private val StSky = Brush.verticalGradient(listOf(com.arch.sns.core.designsystem.ArchColors.skyEdge, com.arch.sns.core.designsystem.ArchColors.skyGlow))
private val StInk = com.arch.sns.core.designsystem.ArchColors.starlight
private val StBody = StInk.copy(alpha = 0.86f)
private val StSub = com.arch.sns.core.designsystem.ArchColors.mist
// 유리 카드 위 작은 글자도 대비 4.5:1 이상(2026-11-18): 흐림 단계는 따로 두지 않고 안개색 그대로(예전 60%는 2.7:1).
private val StFaint = StSub
private val StLine = com.arch.sns.core.designsystem.ArchColors.glassHairline
private val StGlassTop = com.arch.sns.core.designsystem.ArchColors.glassTop
private val StGlassBottom = com.arch.sns.core.designsystem.ArchColors.glassBottom
private val StBorder = com.arch.sns.core.designsystem.ArchColors.glassBorder
private val Up = com.arch.sns.core.designsystem.ArchColors.rise
/** 분포에서 고른 점과 그 이름(12-09): 밤하늘 위 초록(ArchColors.ok). */
private val Picked = com.arch.sns.core.designsystem.ArchColors.ok
/** 비교 분포의 이 기록 점(12-09): 금색(ArchColors.starGold). */
private val Me = com.arch.sns.core.designsystem.ArchColors.starGold
private val Down = com.arch.sns.core.designsystem.ArchColors.accentGlow
private val Gold = com.arch.sns.core.designsystem.ArchColors.medalGold
private val Silver = com.arch.sns.core.designsystem.ArchColors.medalSilver
private val Bronze = com.arch.sns.core.designsystem.ArchColors.medalBronze

/** [kids]면 하위 기록 탭으로 연다(하위가 없으면 이 기록). */
@Composable
internal fun PathStatsScreen(
    graph: ConnectionGraph,
    instance: GraphBlock,
    kids: Boolean,
    prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs = com.arch.sns.core.domain.graph.stats.StatsPrefs(),
    onHide: (keyword: String, key: String) -> Unit = { _, _ -> },
    onShow: (keyword: String, key: String) -> Unit = { _, _ -> },
    onClose: () -> Unit,
) {
    val color = GraphColors.keyword(instance.keyword)
    // 어두운 바탕에서는 분류 색을 그대로(조금 밝게) 포인트로.
    val deep = lerp(color, Color.White, 0.08f)
    // 창을 열기 전에 앱 화면의 바 여백(12-08, 첫 프레임에 상단 바를 침범했다가 내려오지 않게).
    val bars = appBars()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { ProvideDialogBars(bars) {
        BoxWithConstraints(Modifier.fillMaxSize().background(StSky)) {
            StarField(Modifier.fillMaxSize())
            // Fold·Tablet: LocalPathSpec 우선, 없으면 이 칸 크기(2026-11-17).
            val spec = pathSpecOrCompute(maxWidth, maxHeight)
            val wide = spec.wide
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().dialogStatusBars()) {
                    // 상세와 같은 나가기 결(2026-11-22): 하늘색 둥근 네모.
                    Box(
                        Modifier.padding(start = 14.dp, top = 8.dp).size(32.dp).clip(RoundedCornerShape(12.dp))
                            .background(Paper.accent).clickable(onClick = onClose).semantics { contentDescription = "나가기" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(GraphIcons.Back, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(18.dp)) }
                    Column(
                        Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = if (wide) 18.dp else 22.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "@${instance.keyword} 분석", color = Paper.onKeyword,
                            fontSize = if (wide) 12.sp else 11.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(color).padding(horizontal = if (wide) 12.dp else 11.dp, vertical = 4.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            instance.title, color = StInk,
                            fontSize = 22.sp, lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold, fontFamily = SerifFamily, textAlign = TextAlign.Center,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.size(width = 28.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(deep))
                    }
                }
                PathStatsTabs(
                    graph, instance, kids, prefs, onHide, onShow,
                    wide = wide, pageMax = spec.pageMax.dp, inDialog = true,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    } }
}

/**
 * 통계 몸통(12-08): `비교 | 하위 기록` 탭과 카드들. 창([PathStatsScreen])과 보기 목록의 `통계`([inDialog] false)가 같이 쓴다.
 * 보기로 쓸 때는 밤하늘 둥근 판 안에 그려 종이 스킨에서도 카드 색이 그대로 보이게.
 */
@Composable
internal fun PathStatsTabs(
    graph: ConnectionGraph,
    instance: GraphBlock,
    kids: Boolean,
    prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs,
    onHide: (keyword: String, key: String) -> Unit,
    onShow: (keyword: String, key: String) -> Unit,
    wide: Boolean,
    pageMax: androidx.compose.ui.unit.Dp,
    inDialog: Boolean,
    modifier: Modifier = Modifier,
) {
    val childCount = graph.children[instance.id].orEmpty().size
    var tab by remember(instance.id) { mutableStateOf(if (kids && childCount > 0) 1 else 0) }
    val color = GraphColors.keyword(instance.keyword)
    val deep = lerp(color, Color.White, 0.08f)
    Column(
        modifier.then(if (inDialog) Modifier else Modifier.clip(RoundedCornerShape(18.dp)).background(StSky).border(1.dp, StBorder, RoundedCornerShape(18.dp))),
    ) {
        Row(
            Modifier.align(Alignment.CenterHorizontally).padding(top = if (inDialog) 0.dp else 12.dp)
                .clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.08f)).border(1.dp, StBorder, RoundedCornerShape(999.dp)).padding(3.dp),
        ) {
            TabPill("비교", null, tab == 0, enabled = true) { tab = 0 }
            TabPill("하위 기록", childCount, tab == 1, enabled = childCount > 0) { tab = 1 }
        }
        val bodyMod = if (wide) {
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).then(if (inDialog) Modifier.dialogNavBars() else Modifier).padding(horizontal = 20.dp, vertical = 14.dp)
        } else {
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = pageMax).fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).then(if (inDialog) Modifier.dialogNavBars() else Modifier).padding(horizontal = 14.dp, vertical = 14.dp)
        }
        Column(bodyMod) {
            if (tab == 0) {
                val card = remember(graph, instance.id) { PathStats.compare(graph, instance) }
                // 적용 범위(12-07): 처음 바꿀 때 `이 기록만`·`같은 목록 @분류 N개 모두`를 묻고, 이 화면에서는 그 답을 계속 쓴다.
                val listId = remember(graph, instance.id) { com.arch.sns.core.domain.graph.stats.Scatter.listId(graph, instance) }
                val recId = remember(graph, instance.id) { com.arch.sns.core.domain.graph.stats.Scatter.recordId(graph, instance) }
                val scopeList = remember(listId, recId) { com.arch.sns.core.domain.graph.stats.StatsPrefs.scopes(instance.keyword, listId, recId) }
                var applyAll by remember(instance.id) { mutableStateOf<Boolean?>(if (card.siblings > 1) null else false) }
                var pending by remember(instance.id) { mutableStateOf<((Boolean) -> Unit)?>(null) }
                val target = { all: Boolean -> if (all) com.arch.sns.core.domain.graph.stats.StatsPrefs.listScope(instance.keyword, listId) else com.arch.sns.core.domain.graph.stats.StatsPrefs.recordScope(instance.keyword, recId) }
                fun scoped(action: (Boolean) -> Unit) { val a = applyAll; if (a != null) action(a) else pending = action }
                // 켜기(숨기기·좋은 쪽·축): 고른 범위에. 끄기(보이기): 고른 범위와 그보다 넓은 곳에서 지워 실제로 보이게.
                val scopedHide = { name: String -> scoped { all -> onHide(target(all), name) } }
                val scopedShow = { name: String -> scoped { all -> (if (all) scopeList.drop(1) else scopeList).forEach { onShow(it, name) } } }
                pending?.let { act ->
                    ScopeDialog(
                        where = card.where, count = card.siblings,
                        onPick = { all -> applyAll = all; pending = null; act(all) },
                        onDismiss = { pending = null },
                    )
                }
                StatCard(color) {
                    val kw0 = instance.keyword
                    val keys0 = card.lines.map { it.key }
                    val hidden0 = prefs.scopedHidden(kw0, listId, recId).filter { it in keys0 }
                    // 숨기기(2026-11-30 다시): 창 없이 카드 안에서. 누르면 숨긴 항목까지 모두 나오고 줄마다 체크 상자(체크 = 숨김).
                    var editing0 by remember(instance.id) { mutableStateOf(false) }
                    val picker: @Composable () -> Unit = { HideButton(editing0, hidden0.size, keys0.size) { editing0 = !editing0 } }
                    if (card.siblings > 1) CardHead(card.where, "${card.siblings}곳과 비교", near = false, trailing = picker)
                    else if (keys0.size > 1) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) { picker() }
                    if (card.lines.isEmpty()) {
                        Column(Modifier.padding(vertical = 16.dp)) {
                            Text("비교할 기록이 아직 없어요", color = StInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("${PathStats.josa(card.where, "을", "를")} 더 남기거나 이 기록을 다시 남기면 보여요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    } else {
                        // 볼 필요 없는 항목 숨기기(2026-11-20): 꾹 눌러 숨기고, 카드 아래 `숨긴 항목 N ▾`에서 다시 보이기.
                        val keys = card.lines.map { it.key }
                        val hidden = prefs.scopedHidden(instance.keyword, listId, recId).filter { it in keys }
                        val shown = if (editing0) card.lines else card.lines.filter { it.key !in hidden }
                        val row: @Composable (PathStats.Compare) -> Unit = { c ->
                            HideRow(c.key, editing0, c.key in hidden, { scopedHide(c.key) }, { scopedShow(c.key) }) { CompareRow(c, deep) }
                        }
                        if (wide) {
                            TwoCol(shown) { c -> row(c) }
                        } else {
                            shown.forEachIndexed { i, c ->
                                if (i > 0) StDivider()
                                row(c)
                            }
                        }
                    }
                }
                // 분포(12-07): 두 숫자 항목을 가로·세로로, 좋은 쪽이 오른쪽·위.
                val axes = remember(graph, instance.id) { com.arch.sns.core.domain.graph.stats.Scatter.axes(graph, instance) }
                if (axes.size >= 2) {
                    Spacer(Modifier.height(12.dp))
                    ScatterCard(
                        key = instance.id,
                        pointsOf = { ax, ay -> com.arch.sns.core.domain.graph.stats.Scatter.points(graph, instance, ax, ay) },
                        axes = axes, color = deep,
                        prefs = prefs, scopes = scopeList,
                        // 한 번에(지우기 먼저, 그다음 켜기). 범위를 처음 물을 때도 한 묶음으로.
                        onChange = { unset, set ->
                            scoped { all ->
                                unset.forEach { n -> (if (all) scopeList.drop(1) else scopeList).forEach { onShow(it, n) } }
                                set.forEach { n -> onHide(target(all), n) }
                            }
                        },
                    )
                }
            } else {
                // 분류별 | 모두(2026-11-30): 같은 분류가 둘 이상 있으면 분류별로 시작, 없으면 모두.
                val sameKw = remember(graph, instance.id) { PathStats.descendants(graph, instance).groupBy { it.keyword }.any { it.value.size >= 2 } }
                var allView by remember(instance.id) { mutableStateOf(!sameKw) }
                Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ViewChip("분류별", !allView) { allView = false }
                    ViewChip("모두", allView) { allView = true }
                }
                // 선택 칸으로 거르기(2026-11-19): `#테마` 옵션 칩을 누르면 그 옵션을 고른 하위 기록만. 다시 누르면 풀림.
                var filter by remember(instance.id) { mutableStateOf<PathStats.Filter?>(null) }
                val filterFields = remember(graph, instance.id) { PathStats.filterFields(graph, instance) }
                if (filterFields.isNotEmpty()) {
                    FilterDrops(filterFields, filter) { filter = it }
                    Spacer(Modifier.height(12.dp))
                }
                val cards = remember(graph, instance.id, filter, allView) {
                    if (allView) listOfNotNull(PathStats.allCard(graph, instance, filter)) else PathStats.childCards(graph, instance, filter = filter)
                }
                if (allView) {
                    cards.firstOrNull()?.let { c ->
                        val ac = com.arch.sns.core.designsystem.ArchColors.accentGlow
                        AllCard(c, ac, lerp(ac, Color.White, 0.08f), prefs.hiddenLines(PathStats.ALL_KEY), onHide = { onHide(PathStats.ALL_KEY, it) }, onShow = { onShow(PathStats.ALL_KEY, it) })
                    }
                }
                if (cards.isEmpty() && filter != null) {
                    // 선택·리스트 모두 한 문구(2026-11-30).
                    Text("기록이 없어요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
                }
                if (allView) Unit
                else if (wide) {
                    TwoCol(cards, gap = 12.dp, divided = false) { c ->
                        val kc = GraphColors.keyword(c.keyword)
                        val kd = lerp(kc, Color.White, 0.08f)
                        ChildCard(c, kc, kd, prefs.hiddenLines(c.keyword), onHide = { onHide(c.keyword, it) }, onShow = { onShow(c.keyword, it) })
                    }
                } else {
                    cards.forEach { c ->
                        val kc = GraphColors.keyword(c.keyword)
                        val kd = lerp(kc, Color.White, 0.08f)
                        ChildCard(c, kc, kd, prefs.hiddenLines(c.keyword), onHide = { onHide(c.keyword, it) }, onShow = { onShow(c.keyword, it) })
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

/** 넓은 화면: 항목을 좌·우로 나눠 출력. [divided]면 칸 사이 가는 줄, 아니면 12dp 간격. */
@Composable
private fun <T> TwoCol(
    items: List<T>,
    gap: androidx.compose.ui.unit.Dp = 16.dp,
    divided: Boolean = true,
    item: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return
    val mid = (items.size + 1) / 2
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        Column(Modifier.weight(1f)) {
            items.take(mid).forEachIndexed { i, x ->
                if (i > 0) { if (divided) StDivider() else Spacer(Modifier.height(12.dp)) }
                item(x)
            }
        }
        Column(Modifier.weight(1f)) {
            items.drop(mid).forEachIndexed { i, x ->
                if (i > 0) { if (divided) StDivider() else Spacer(Modifier.height(12.dp)) }
                item(x)
            }
        }
    }
}

@Composable
private fun ChildCard(c: PathStats.Card, kc: Color, kd: Color, hiddenAll: List<String>, onHide: (String) -> Unit, onShow: (String) -> Unit) {
    StatCard(kc) {
        val keysH = c.lines.map { it.key }
        val hiddenH = hiddenAll.filter { it in keysH }
        var editing by remember(c.keyword) { mutableStateOf(false) }
        CardHead("@${c.keyword}", "${c.count}개", near = true, trailing = if (c.singleTitle == null && (keysH.size > 1 || hiddenH.isNotEmpty())) ({ HideButton(editing, hiddenH.size, keysH.size) { editing = !editing } }) else null)
        val single = c.singleTitle
        if (single != null) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(single, color = StInk, fontSize = 15.sp, fontFamily = SerifFamily, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("2개부터 통계가 보여요", color = StSub, fontSize = 11.5.sp)
            }
        } else if (c.lines.isEmpty()) {
            Text("같은 항목이 없어요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        } else {
            val keys = c.lines.map { it.key }
            val hidden = hiddenAll.filter { it in keys }
            (if (editing) c.lines else c.lines.filter { it.key !in hidden }).forEachIndexed { i, l ->
                if (i > 0) StDivider()
                HideRow(l.key, editing, l.key in hidden, { onHide(l.key) }, { onShow(l.key) }) { LineRow(l, kd) }
            }
        }
    }
}

@Composable
private fun TabPill(label: String, count: Int?, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.alpha(if (enabled) 1f else 0.35f)
            .clip(RoundedCornerShape(999.dp)).background(if (on) Paper.accent else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (on) Paper.accentInk else StSub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (count != null) Text(" $count", color = if (on) Paper.accentInk else StFaint, fontSize = 13.sp)
    }
}

/** 유리 카드(2026-11-17): 옅은 흰빛 바탕과 테두리, 위에 분류 색 빛줄(가운데가 진하고 양 끝이 흐림). */
@Composable
private fun StatCard(color: Color, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(StGlassTop, StGlassBottom)))
            .border(1.dp, StBorder, RoundedCornerShape(18.dp)),
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(Brush.horizontalGradient(listOf(color.copy(alpha = 0f), color, color.copy(alpha = 0f)))))
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) { content() }
    }
}

/** 카드 머리: 이름과 개수. [near]면 개수를 이름 바로 옆에 작게, 아니면 오른쪽 끝. */
@Composable
private fun CardHead(name: String, count: String, near: Boolean, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = StInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (near) Spacer(Modifier.width(8.dp)) else Spacer(Modifier.weight(1f))
        Text(count, color = StSub, fontSize = 11.5.sp)
        // 항목 고르기(2026-11-30): 머리 오른쪽 끝.
        if (trailing != null) { if (near) Spacer(Modifier.weight(1f)) else Spacer(Modifier.width(8.dp)); trailing() }
    }
}

@Composable
private fun StDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(StLine))
}

/** 꾹 누르면 `이 항목 숨기기` 메뉴(2026-11-20). 누르기만 하면 아무 일 없다. */
@Composable
private fun HideOnHold(name: String, onHide: () -> Unit, content: @Composable () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val buzz by androidx.compose.runtime.rememberUpdatedState(withBuzz { menu = true })
    Box(
        Modifier.fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures(onLongPress = { buzz() }) }
            .semantics { onLongClick(label = "$name 숨기기") { onHide(); true } },
    ) {
        content()
        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Paper.white) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("이 항목 숨기기", color = Paper.ink, fontSize = 13.sp) },
                leadingIcon = { Icon(GraphIcons.EyeOff, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(16.dp)) },
                onClick = { menu = false; onHide() },
            )
        }
    }
}

/**
 * 카드 머리 오른쪽 `숨기기` 버튼(2026-11-30 다시, 창 없이). 테두리 알약에 눈 가림 기호와 `숨기기`, 숨긴 게 있으면 하늘빛.
 * 누르면 카드가 숨기기 모드: 버튼은 하늘색으로 채운 `완료`, 카드에는 숨긴 항목까지 **모두** 나오고 줄마다 체크 상자([HideRow]).
 * 항목이 하나뿐이고 숨긴 것도 없으면 그리지 않는다.
 */
@Composable
private fun HideButton(editing: Boolean, hiddenCount: Int, total: Int, onClick: () -> Unit) {
    if (total < 2 && hiddenCount == 0 && !editing) return
    val accent = com.arch.sns.core.designsystem.ArchColors.accent
    val on = hiddenCount > 0
    val c = when { editing -> com.arch.sns.core.designsystem.ArchColors.accentInk; on -> accent; else -> StSub }
    Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(999.dp))
            .background(if (editing) accent else Color.Transparent)
            .border(1.dp, if (editing) accent else if (on) accent.copy(alpha = 0.7f) else StBorder, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp)
            .semantics { contentDescription = if (editing) "숨기기 끝내기" else "항목 숨기기" + if (on) ", 숨긴 항목 ${hiddenCount}개" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!editing) { Icon(GraphIcons.EyeOff, contentDescription = null, tint = c, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
        Text(if (editing) "완료" else "숨기기", color = c, fontSize = 11.5.sp, fontWeight = if (editing) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}

/**
 * 통계 한 줄(2026-11-30). 숨기기 모드가 아니면 그대로(꾹 눌러 숨기기도 그대로).
 * 숨기기 모드면 왼쪽에 둥근 체크 상자(체크 = 숨김, 하늘색 채움에 ✓), 숨긴 줄은 흐리게. 줄 어디를 눌러도 바뀌고 바로 저장.
 */
@Composable
private fun HideRow(key: String, editing: Boolean, hidden: Boolean, onHide: () -> Unit, onShow: () -> Unit, content: @Composable () -> Unit) {
    if (!editing) { HideOnHold(key, onHide, content); return }
    Row(
        Modifier.fillMaxWidth().clickable { if (hidden) onShow() else onHide() }
            .semantics { contentDescription = if (hidden) "$key 숨김, 눌러 보이기" else "$key 보임, 눌러 숨기기" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBoxMark(hidden, fill = com.arch.sns.core.designsystem.ArchColors.accent, line = StSub, mark = com.arch.sns.core.designsystem.ArchColors.accentInk, size = 22.dp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).alpha(if (hidden) 0.4f else 1f)) { content() }
    }
}

/** 이 기록 탭 한 줄: 이름, 큰 값과 단위, 견준 말(높고 낮음 색), 범위 막대 또는 비율 막대, 지난번. */
@Composable
private fun CompareRow(c: PathStats.Compare, deep: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Text(c.key, color = StSub, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
            // 체크(2026-11-20): 네/아니요 글자 대신 체크 상자.
            val ck = c.check
            if (ck != null) CheckBoxMark(ck, fill = StInk, line = StSub, mark = com.arch.sns.core.designsystem.ArchColors.skyEdge, size = 24.dp)
            else Text(c.valueText, color = StInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
            if (c.unit.isNotEmpty()) Text(" ${c.unit}", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
        c.compare?.let { t ->
            // "평균보다" 뒤의 값과 높고 낮음을 굵게(높으면 붉은 갈색, 낮으면 푸른색).
            val hot = when (c.direction) { 1 -> Up; -1 -> Down; else -> StInk }
            val cut = t.indexOf("평균보다 ").takeIf { it >= 0 }?.plus(5)
            Text(
                buildAnnotatedString {
                    if (cut != null) {
                        append(t.substring(0, cut))
                        withStyle(SpanStyle(color = hot, fontWeight = FontWeight.Bold)) { append(t.substring(cut)) }
                    } else {
                        append(t)
                    }
                },
                color = StBody, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
        c.range?.let { RangeBar(it, deep) }
        c.checkRatio?.let { RatioBar(it, deep) }
        c.previous?.let { Text(it, color = StSub, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** 범위 막대: 가는 선, 형제 점, 평균 눈금, 이 기록 큰 점, 아래 양 끝 값과 평균. */
@Composable
private fun RangeBar(r: PathStats.Range, deep: Color) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            val pad = 10.dp.toPx()
            val w = size.width - pad * 2
            val y = size.height / 2
            fun x(v: Double) = pad + (if (r.max == r.min) 0.5f else ((v - r.min) / (r.max - r.min)).toFloat()) * w
            drawLine(Color.White.copy(alpha = 0.14f), Offset(pad, y), Offset(size.width - pad, y), 3.dp.toPx())
            r.values.forEach { drawCircle(Color.White.copy(alpha = 0.35f), 3.5.dp.toPx(), Offset(x(it), y)) }
            drawLine(StSub, Offset(x(r.average), y - 7.dp.toPx()), Offset(x(r.average), y + 7.dp.toPx()), 1.5.dp.toPx())
            // 이 기록: 분류 색 점과 은은한 빛.
            drawCircle(deep.copy(alpha = 0.25f), 13.dp.toPx(), Offset(x(r.me), y))
            drawCircle(deep, 8.dp.toPx(), Offset(x(r.me), y))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(r.minText, color = StFaint, fontSize = 11.5.sp)
            Text(r.averageText, color = StFaint, fontSize = 11.5.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text(r.maxText, color = StFaint, fontSize = 11.5.sp)
        }
    }
}

@Composable
private fun RatioBar(ratio: Double, deep: Color) {
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.12f))) {
        Box(Modifier.fillMaxWidth(ratio.toFloat().coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(deep))
    }
}

/** 하위 기록 탭 한 줄: 이름과 `N개 비교`, 문장과 괄호 글, 비율 막대 또는 순위 막대. */
@Composable
private fun LineRow(l: PathStats.Line, deep: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(l.key, color = StSub, fontSize = 13.sp)
            Text("  ${l.compared}개 비교", color = StFaint, fontSize = 11.5.sp)
        }
        Text(
            buildAnnotatedString {
                append(l.sentence)
                l.note?.let { withStyle(SpanStyle(color = StSub, fontSize = 11.5.sp, fontWeight = FontWeight.Normal)) { append(" ($it)") } }
            },
            color = StInk, fontSize = 15.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily,
            modifier = Modifier.padding(top = 6.dp),
        )
        l.ratio?.let { RatioBar(it, deep) }
        if (l.bars.isNotEmpty()) RankBars(l, deep)
        if (l.shares.isNotEmpty()) ShareBars(l.shares)
    }
}

/** 순위 막대: 큰 값부터 5개, 1~3등 금은동 왕관, 평균은 점선과 위 먹색 알약. 칸 폭이 같아 평균 자리가 줄마다 맞는다. */
@Composable
private fun RankBars(l: PathStats.Line, deep: Color) {
    val avgFrac = ((l.average ?: 0.0) / l.max.coerceAtLeast(1e-9)).toFloat().coerceIn(0f, 1f)
    val mixed = l.bars.mapNotNull { it.keyword }.distinct().size > 1
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        // 평균이 없는 순위(자주 방문한 곳, 2026-11-30)는 평균 알약·점선 없이.
        if (l.average != null) RankGrid(rank = {}, title = {}, bar = { AvgPill(l.averageText.orEmpty(), avgFrac) }, value = {})
        l.bars.forEach { b ->
            RankGrid(
                rank = {
                    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                        when (b.rank) {
                            1 -> Crown(Gold)
                            2 -> Crown(Silver)
                            3 -> Crown(Bronze)
                            else -> Text("${b.rank}", color = StFaint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // `모두` 보기(2026-11-30): 어느 분류에서 왔는지 분류 색 점.
                        b.keyword?.takeIf { mixed }?.let { k -> Box(Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape).background(GraphColors.keyword(k))); Spacer(Modifier.width(5.dp)) }
                        Column {
                            Text(b.title, color = if (b.rank <= 3) StInk else StSub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // 상위 이름(12-08): 여러 상위(집)에서 모였을 때만.
                            b.sub?.let { Text(it, color = StFaint, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                },
                bar = {
                    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                        val y = size.height / 2
                        val h = 8.dp.toPx()
                        drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
                        val frac = (b.value / l.max.coerceAtLeast(1e-9)).toFloat().coerceIn(0.04f, 1f)
                        drawRoundRect(deep, Offset(0f, y - h / 2), Size(size.width * frac, h), CornerRadius(h / 2))
                        val ax = size.width * avgFrac
                        if (l.average != null) drawLine(Color.White.copy(alpha = 0.55f), Offset(ax, 0f), Offset(ax, size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
                    }
                },
                value = { Text(b.text, color = StInk, fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 1) },
            )
        }
    }
}

/** 순위 한 줄의 칸 폭: 순위 20dp, 타이틀 96dp, 막대 나머지, 값 64dp. */
@Composable
private fun RankGrid(rank: @Composable () -> Unit, title: @Composable () -> Unit, bar: @Composable () -> Unit, value: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(20.dp)) { rank() }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(96.dp)) { title() }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) { bar() }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) { value() }
    }
}

/** 막대 칸 안 [frac] 자리에 가운데를 맞춘 먹색 알약. */
@Composable
private fun AvgPill(text: String, frac: Float) {
    Layout(
        content = {
            Text(
                text, color = Paper.accentInk, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accent).padding(horizontal = 7.dp, vertical = 1.dp),
            )
        },
        modifier = Modifier.fillMaxWidth(),
    ) { ms, cs ->
        val p = ms.first().measure(cs.copy(minWidth = 0))
        val x = (cs.maxWidth * frac - p.width / 2f).toInt().coerceIn(0, (cs.maxWidth - p.width).coerceAtLeast(0))
        layout(cs.maxWidth, p.height) { p.place(x, 0) }
    }
}

/** 왕관(1~3등). */
@Composable
private fun Crown(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(w * 0.12f, h * 0.36f)
            lineTo(w * 0.31f, h * 0.52f)
            lineTo(w * 0.5f, h * 0.22f)
            lineTo(w * 0.69f, h * 0.52f)
            lineTo(w * 0.88f, h * 0.36f)
            lineTo(w * 0.8f, h * 0.8f)
            lineTo(w * 0.2f, h * 0.8f)
            close()
        }
        drawPath(p, color)
        listOf(0.12f to 0.36f, 0.5f to 0.22f, 0.88f to 0.36f).forEach { (x, y) -> drawCircle(color, w * 0.07f, Offset(w * x, h * y)) }
    }
}

/** 선택 칸 옵션 몫 막대(2026-11-19): 옵션 이름, 옵션 색 막대(그 항목이 있는 기록 중 비율), 오른쪽 `3회`. */
@Composable
private fun ShareBars(shares: List<PathStats.Share>) {
    Column(Modifier.padding(top = 12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shares.forEach { sh ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sh.name, color = StBody, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.width(84.dp))
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.10f))) {
                    Box(Modifier.fillMaxWidth(sh.ratio.toFloat().coerceIn(0.02f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(skyOptionColor(sh.color)))
                }
                Text("${sh.count}회", color = StSub, fontSize = 11.5.sp, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
            }
        }
    }
}

/** 거르기 줄: 선택 칸마다 `#테마` 이름과 옵션 칩(옵션 색 점). 고른 칩은 옵션 색 바탕. */
/** `분류별 | 모두` 알약(2026-11-30). 고른 것은 하늘색으로 채움. */
@Composable
private fun ViewChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (on) Paper.accentInk else StSub,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(999.dp))
            .then(if (on) Modifier.background(Paper.accent) else Modifier.border(1.dp, StBorder, RoundedCornerShape(999.dp)))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .semantics { contentDescription = "$label 보기" + if (on) ", 지금" else "" },
    )
}

/**
 * `모두` 카드(2026-11-30): 머리 `모든 하위 N개`와 항목 고르기. 분류끼리 견준 줄([CatRow]) 먼저, 그다음 합친 줄.
 */
@Composable
private fun AllCard(c: PathStats.Card, kc: Color, kd: Color, hiddenAll: List<String>, onHide: (String) -> Unit, onShow: (String) -> Unit) {
    StatCard(kc) {
        val keys = c.lines.map { it.key }
        val hidden = hiddenAll.filter { it in keys }
        var editing by remember { mutableStateOf(false) }
        CardHead("모든 하위", "${c.count}개", near = true, trailing = if (c.singleTitle == null && (keys.size > 1 || hidden.isNotEmpty())) ({ HideButton(editing, hidden.size, keys.size) { editing = !editing } }) else null)
        val single = c.singleTitle
        when {
            single != null -> Text("2개부터 통계가 보여요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
            c.lines.isEmpty() -> Text("같은 항목이 없어요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
            else -> (if (editing) c.lines else c.lines.filter { it.key !in hidden }).forEachIndexed { i, l ->
                if (i > 0) StDivider()
                HideRow(l.key, editing, l.key in hidden, { onHide(l.key) }, { onShow(l.key) }) { if (l.cats.isNotEmpty()) CatRow(l) else LineRow(l, kd) }
            }
        }
    }
}

/** 분류끼리 견준 줄(2026-11-30): 이름, 문장(명조), 분류마다 막대(분류 색), 뒤에 `합계 중 숙소 71%`. */
@Composable
private fun CatRow(l: PathStats.Line) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(l.key, color = StSub, fontSize = 13.sp)
            Text("  분류 ${l.cats.size}개 견주기", color = StFaint, fontSize = 11.5.sp)
        }
        Text(l.sentence, color = StInk, fontSize = 15.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily, modifier = Modifier.padding(top = 6.dp))
        val max = l.cats.maxOf { it.value }.coerceAtLeast(1e-9)
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            l.cats.forEach { cb ->
                val col = GraphColors.keyword(cb.keyword)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(col))
                    Spacer(Modifier.width(6.dp))
                    Text(cb.keyword, color = StInk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(72.dp))
                    Canvas(Modifier.weight(1f).height(18.dp)) {
                        val y = size.height / 2
                        val h = 8.dp.toPx()
                        drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
                        val frac = (cb.value / max).toFloat().coerceIn(0.04f, 1f)
                        drawRoundRect(col, Offset(0f, y - h / 2), Size(size.width * frac, h), CornerRadius(h / 2))
                    }
                    Text(cb.text, color = StInk, fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.widthIn(min = 64.dp))
                }
            }
        }
        l.note?.let { Text(it, color = StSub, fontSize = 11.5.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/**
 * 거르기 드롭다운(2026-11-30, 칩 줄 대신). 칸마다 알약 하나 `#테마  전체 ▾`, 고르면 `#테마  ● 궁궐 ▾`(하늘빛 테두리·글자, 옵션 색 점).
 * 누르면 흰 메뉴가 **알약 줄 왼쪽 끝에서** 펼쳐진다(어느 알약을 눌러도 같은 자리, 폭은 화면에 맞춰 넓게, 옵션 이름은 줄이지 않고 다 보임).
 * 메뉴 머리는 `#테마`, 그다음 `전체`와 옵션마다 한 줄(옵션 색 점, 고른 것 ✓). 한 번에 칸 하나만 거른다.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterDrops(fields: List<PathStats.FilterField>, filter: PathStats.Filter?, onPick: (PathStats.Filter?) -> Unit) {
    var openKey by remember { mutableStateOf<String?>(null) }
    val accent = com.arch.sns.core.designsystem.ArchColors.accent
    Box(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fields.forEach { ff ->
                val picked = filter?.takeIf { it.key == ff.key }?.value
                Row(
                    Modifier.height(32.dp).clip(RoundedCornerShape(999.dp))
                        .background(if (picked != null) accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f))
                        .border(1.dp, if (picked != null || openKey == ff.key) accent.copy(alpha = 0.7f) else StBorder, RoundedCornerShape(999.dp))
                        .clickable { openKey = ff.key }
                        .padding(horizontal = 12.dp)
                        .semantics { contentDescription = "#${ff.key} 거르기, 지금 ${picked ?: "전체"}" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("#${ff.key}", color = StSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                    if (picked != null) {
                        val hex = ff.options.firstOrNull { it.first == picked }?.second
                        if (hex != null) { Box(Modifier.size(8.dp).clip(CircleShape).background(skyOptionColor(hex))); Spacer(Modifier.width(5.dp)) }
                    }
                    Text(picked ?: "전체", color = if (picked != null) accent else StInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
                    Text(if (openKey == ff.key) " ▴" else " ▾", color = StSub, fontSize = 10.5.sp)
                }
            }
        }
        val ff = fields.firstOrNull { it.key == openKey }
        androidx.compose.material3.DropdownMenu(
            expanded = ff != null,
            onDismissRequest = { openKey = null },
            containerColor = Paper.white,
            modifier = Modifier.widthIn(min = 220.dp, max = 340.dp),
        ) {
            if (ff != null) {
                val picked = filter?.takeIf { it.key == ff.key }?.value
                Text("#${ff.key}", color = Paper.ink.copy(alpha = 0.55f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp))
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("전체", color = Paper.ink, fontSize = 14.sp, fontWeight = if (picked == null) FontWeight.Bold else FontWeight.Normal) },
                    trailingIcon = { if (picked == null) Text("✓", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
                    onClick = { openKey = null; if (picked != null) onPick(null) },
                )
                ff.options.forEach { (o, hex) ->
                    val on = o == picked
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(o, color = Paper.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) },
                        leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(optionColor(hex))) },
                        trailingIcon = { if (on) Text("✓", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
                        onClick = { openKey = null; onPick(if (on) null else PathStats.Filter(ff.key, o)) },
                    )
                }
            }
        }
    }
}

/** 적용 범위 묻기(2026-12-07): 이 기록만 / 같은 목록의 같은 분류 모두. */
@Composable
private fun ScopeDialog(where: String, count: Int, onPick: (Boolean) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper.white,
        text = { Text("$where ${count}개에 모두 적용할까요?", color = Paper.ink, fontSize = 15.sp) },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { onPick(false) }) { Text("이 기록만", color = Paper.sub) } },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onPick(true) }) { Text("모두 적용", color = Paper.accentInk, fontWeight = FontWeight.SemiBold) } },
    )
}

/**
 * 분포 카드(2026-12-07): 형제 기록을 점으로. 머리에 가로·세로 항목 고르기와 좋은 쪽(높을수록·낮을수록 좋음).
 * 좋은 쪽이 오른쪽·위가 되게 그려 오른쪽 위가 둘 다 좋은 기록. 이 기록은 크게, 이름표. 점을 누르면 아래에 그 기록 값.
 */
@Composable
private fun ScatterCard(
    /** 화면이 바뀌면 고른 축·점을 새로(기록 id나 분류). */
    key: String,
    /** 두 축으로 점 만들기. */
    pointsOf: (com.arch.sns.core.domain.graph.stats.Scatter.Axis, com.arch.sns.core.domain.graph.stats.Scatter.Axis) -> List<com.arch.sns.core.domain.graph.stats.Scatter.Point>,
    axes: List<com.arch.sns.core.domain.graph.stats.Scatter.Axis>,
    color: Color,
    prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs,
    scopes: List<String>,
    onChange: (unset: List<String>, set: List<String>) -> Unit,
) {
    val S = com.arch.sns.core.domain.graph.stats.Scatter
    val P = com.arch.sns.core.domain.graph.stats.StatsPrefs
    val start = remember(axes, prefs, scopes) { S.initial(axes, prefs.axisX(scopes), prefs.axisY(scopes)) } ?: return
    var x by remember(key, start) { mutableStateOf(start.first) }
    var y by remember(key, start) { mutableStateOf(start.second) }
    // 좋은 쪽 뒤집기는 뺌(12-09): `높을수록·낮을수록 좋음` 글자가 없으니 늘 작은 값이 왼쪽·아래, 큰 값이 오른쪽·위.
    val lowX = false
    val lowY = false
    val points = remember(key, x, y) { pointsOf(x, y) }
    var picked by remember(key, x, y) { mutableStateOf(points.firstOrNull { it.me }) }
    fun pickAxis(isX: Boolean, a: com.arch.sns.core.domain.graph.stats.Scatter.Axis) {
        val old = if (isX) x else y
        if (a.key == old.key) return
        if (isX) { if (a.key == y.key) y = x; x = a } else { if (a.key == x.key) x = y; y = a }
        // 두 축을 함께 적어 둔다(자리를 바꿨을 수도 있어서).
        onChange(listOf(P.AX + old.key, P.AY + old.key, P.AX + a.key, P.AY + a.key, P.AX + x.key, P.AY + y.key).distinct(), listOf(P.AX + x.key, P.AY + y.key))
    }
    StatCard(color) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("분포", color = StInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("${points.size}개", color = StSub, fontSize = 11.5.sp)
        }
        // 배치(12-09): 세로 축 고르기는 그래프 위 왼쪽, 가로 축 고르기는 그래프 아래 오른쪽.
        // 축 옆 눈금은 셋(작은 값 끝, 가운데, 큰 값 끝). 범례는 두지 않는다.
        // 세로 축 고르기는 눈금 줄(왼쪽 46dp) 가운데에 맞춘다(12-09). 눈금 글자도 가운데 정렬이라 한 줄로 서 보인다.
        Box(Modifier.width(46.dp).padding(top = 2.dp, bottom = 4.dp)) {
            AxisPicker(y, axes, lowY, { pickAxis(false, it) }, Modifier.align(Alignment.Center).wrapContentWidth(unbounded = true))
        }
        if (points.size < 3) {
            Text("두 항목이 모두 있는 기록이 3개부터 보여요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
            Box(Modifier.fillMaxWidth()) { AxisPicker(x, axes, lowX, { pickAxis(true, it) }, Modifier.align(Alignment.CenterEnd)) }
            return@StatCard
        }
        val minX = points.minOf { it.x }; val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }; val maxY = points.maxOf { it.y }
        val density = androidx.compose.ui.platform.LocalDensity.current
        val dot = with(density) { 4.dp.toPx() }
        val meDot = with(density) { 7.dp.toPx() }
        val pad = with(density) { 6.dp.toPx() }
        val tickW = 46.dp
        // 눈금 값: 좋은 쪽이 위·오른쪽이라 낮을수록 좋으면 끝 값이 뒤집힌다. 가운데는 범위의 가운데(십자선 자리).
        val yTop = if (lowY) minY else maxY; val yBottom = if (lowY) maxY else minY
        val xLeft = if (lowX) maxX else minX; val xRight = if (lowX) minX else maxX
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val plotW = maxWidth - tickW
            val plotH = plotW / 1.25f
            Row {
                Box(Modifier.width(tickW).height(plotH).padding(end = 4.dp)) {
                    Box(Modifier.align(Alignment.TopCenter)) { AxisTick(y.format(yTop)) }
                    Box(Modifier.align(Alignment.Center)) { AxisTick(y.format((minY + maxY) / 2)) }
                    Box(Modifier.align(Alignment.BottomCenter)) { AxisTick(y.format(yBottom)) }
                }
                val meLabel = androidx.compose.ui.text.rememberTextMeasurer()
                val meStyle = androidx.compose.ui.text.TextStyle(color = Me, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                Canvas(
                    Modifier.width(plotW).height(plotH).pointerInput(points, lowX, lowY) {
                        detectTapGestures { o ->
                            val w = size.width - pad * 2; val h = size.height - pad * 2
                            picked = points.minByOrNull { p ->
                                val px = pad + S.position(p.x, minX, maxX, lowX).toFloat() * w
                                val py = pad + (1 - S.position(p.y, minY, maxY, lowY).toFloat()) * h
                                (px - o.x) * (px - o.x) + (py - o.y) * (py - o.y)
                            }
                        }
                    },
                ) {
                    val w = size.width - pad * 2; val h = size.height - pad * 2
                    // 가운데 십자(사분면), 테두리.
                    drawRect(StLine, topLeft = Offset(pad, pad), size = androidx.compose.ui.geometry.Size(w, h), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
                    drawLine(StLine, Offset(pad + w / 2, pad), Offset(pad + w / 2, pad + h), 1f)
                    drawLine(StLine, Offset(pad, pad + h / 2), Offset(pad + w, pad + h / 2), 1f)
                    points.sortedBy { it.me }.forEach { p ->
                        val c = Offset(pad + S.position(p.x, minX, maxX, lowX).toFloat() * w, pad + (1 - S.position(p.y, minY, maxY, lowY).toFloat()) * h)
                        if (p.me) {
                            // 이 기록(12-09): 금색 점 + 흰 테두리 + 옅은 금빛 고리, 위에 `이 기록` 글자. 다른 점과 섞이지 않게.
                            drawCircle(Me.copy(alpha = 0.22f), meDot * 2f, c)
                            drawCircle(Me, meDot, c)
                            drawCircle(StInk, meDot, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                            val t = meLabel.measure("이 기록", meStyle)
                            val lx = (c.x - t.size.width / 2f).coerceIn(0f, size.width - t.size.width)
                            val ly = (c.y - meDot * 2f - t.size.height).let { if (it < 0f) c.y + meDot * 2f else it }
                            drawText(t, topLeft = Offset(lx, ly))
                        } else {
                            // 고른 점(12-09): 초록 계열로 크게. 나머지는 흐린 흰 점.
                            if (picked?.id == p.id) drawCircle(Picked, dot * 1.6f, c)
                            else drawCircle(StInk.copy(alpha = 0.55f), dot, c)
                        }
                    }
                }
            }
        }
        // 가로 축 눈금: 왼쪽 끝, 가운데, 오른쪽 끝.
        Box(Modifier.fillMaxWidth().padding(start = tickW, top = 2.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) { AxisTick(x.format(xLeft)) }
            Box(Modifier.align(Alignment.Center)) { AxisTick(x.format((minX + maxX) / 2)) }
            Box(Modifier.align(Alignment.CenterEnd)) { AxisTick(x.format(xRight)) }
        }
        Box(Modifier.fillMaxWidth().padding(top = 6.dp)) { AxisPicker(x, axes, lowX, { pickAxis(true, it) }, Modifier.align(Alignment.CenterEnd)) }
        picked?.let { p ->
            // 고른 점 정보(12-09): 가운데 정렬, 타이틀은 점과 같은 초록.
            Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    if (p.me) Text("이 기록  ", color = Me, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(p.title.ifBlank { "제목 없음" }, color = if (p.me) Me else Picked, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    p.sub?.let { Text("  $it", color = StSub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Text("${x.key} ${x.format(p.x)}   ${y.key} ${y.format(p.y)}" + (if (p.visits > 1) "   ${p.visits}회 평균" else ""), color = StSub, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** 축 눈금 글자(12-09). */
@Composable
private fun AxisTick(t: String) = Text(t, color = StFaint, fontSize = 10.5.sp, maxLines = 1)

/** 축 고르기(12-09): [항목 ▾]. 좋은 쪽 바꾸기는 뺌(금액은 낮을수록, 나머지는 높을수록 좋음 그대로). 세로는 그래프 위 왼쪽, 가로는 그래프 아래 오른쪽에 둔다. */
@Composable
private fun AxisPicker(
    axis: com.arch.sns.core.domain.graph.stats.Scatter.Axis,
    axes: List<com.arch.sns.core.domain.graph.stats.Scatter.Axis>,
    @Suppress("UNUSED_PARAMETER") lowerBetter: Boolean,
    onPick: (com.arch.sns.core.domain.graph.stats.Scatter.Axis) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box {
            Row(
                // 작게(12-09): 높이 24, 글자 12.
                Modifier.height(24.dp).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, StBorder, RoundedCornerShape(999.dp)).clickable { open = true }.padding(horizontal = 9.dp)
                    .semantics { contentDescription = "축 항목 ${axis.key}, 눌러 바꾸기" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(axis.key, color = StInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
                Text(" ▾", color = StSub, fontSize = 10.5.sp)
            }
            // 펼친 목록(12-09): 흰 기본 메뉴 대신 통계 화면과 같은 밤하늘 판(둥근 14, 유리 테두리).
            // 줄 높이 36, 지금 항목은 옅은 유리 바탕에 굵게 + 오른쪽 초록 체크.
            androidx.compose.material3.DropdownMenu(
                expanded = open, onDismissRequest = { open = false },
                shape = RoundedCornerShape(14.dp),
                containerColor = com.arch.sns.core.designsystem.ArchColors.panelSolid,
                border = androidx.compose.foundation.BorderStroke(1.dp, StBorder),
                shadowElevation = 10.dp,
                modifier = Modifier.widthIn(min = 140.dp),
            ) {
                axes.forEach { a ->
                    val on = a.key == axis.key
                    androidx.compose.material3.DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(a.key, color = StInk, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (on) Text("✓", color = Picked, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        onClick = { open = false; onPick(a) },
                        modifier = Modifier.height(36.dp).padding(horizontal = 6.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (on) Color.White.copy(alpha = 0.08f) else Color.Transparent),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    )
                }
            }
        }
    }
}

/**
 * 분류 통계(2026-12-08): 폴더가 아니라 **분류**로 모아 본다. 처음 화면 도구 줄 통계 기호로 연다.
 * 위에 분류 칩(`맛집 24`, 많은 분류부터)을 고르면, 그 분류 기록이 어느 폴더에 있든 모아 **잎**으로 통계
 * ([PathStats.kindLeaves]: 하위가 없으면 자기, 있으면 그 아래 잎). 카드는 하위 기록 탭과 같고(분류별 | 모두),
 * 막대·점에 상위 이름(여러 상위일 때만), 분포는 같은 기록 회차를 평균 낸 점 하나.
 */
@Composable
internal fun KindStatsScreen(
    graph: ConnectionGraph,
    initial: String?,
    prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs = com.arch.sns.core.domain.graph.stats.StatsPrefs(),
    onHide: (keyword: String, key: String) -> Unit = { _, _ -> },
    onShow: (keyword: String, key: String) -> Unit = { _, _ -> },
    onClose: () -> Unit,
) {
    // 창을 열기 전에 앱 화면의 바 여백(12-08, 첫 프레임에 상단 바를 침범했다가 내려오지 않게).
    val bars = appBars()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { ProvideDialogBars(bars) {
        BoxWithConstraints(Modifier.fillMaxSize().background(StSky)) {
            StarField(Modifier.fillMaxSize())
            val spec = pathSpecOrCompute(maxWidth, maxHeight)
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().dialogStatusBars()) {
                    Box(
                        Modifier.padding(start = 14.dp, top = 8.dp).size(32.dp).clip(RoundedCornerShape(12.dp))
                            .background(Paper.accent).clickable(onClick = onClose).semantics { contentDescription = "나가기" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(GraphIcons.Back, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(18.dp)) }
                    Text(
                        "분류 통계", color = StInk, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = SerifFamily,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                    )
                }
                KindStatsPane(graph, initial, prefs, onHide, onShow, pageMax = spec.pageMax.dp, inDialog = true, modifier = Modifier.fillMaxWidth().weight(1f))
            }
        }
    } }
}

/**
 * 분류 통계 몸통(12-08): 분류 칩 선반과 카드. 창([KindStatsScreen])과 처음 화면 보기 목록의 `통계`([inDialog] false)가 같이 쓴다.
 * 보기로 쓸 때는 밤하늘 둥근 판 안에.
 */
@Composable
internal fun KindStatsPane(
    graph: ConnectionGraph,
    initial: String?,
    prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs,
    onHide: (keyword: String, key: String) -> Unit,
    onShow: (keyword: String, key: String) -> Unit,
    pageMax: androidx.compose.ui.unit.Dp,
    inDialog: Boolean,
    modifier: Modifier = Modifier,
) {
    val kinds = remember(graph) { PathStats.kinds(graph) }
    var keyword by remember { mutableStateOf(initial?.takeIf { k -> kinds.any { it.keyword == k } } ?: kinds.firstOrNull()?.keyword) }
    Column(
        modifier.then(if (inDialog) Modifier else Modifier.clip(RoundedCornerShape(18.dp)).background(StSky).border(1.dp, StBorder, RoundedCornerShape(18.dp))),
    ) {
        // 분류 칩(분류 선반): 가로로 밀기.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            kinds.forEach { k ->
                val on = k.keyword == keyword
                val kc = GraphColors.keyword(k.keyword)
                Row(
                    Modifier.height(32.dp).clip(RoundedCornerShape(999.dp))
                        .background(if (on) kc else Color.White.copy(alpha = 0.08f))
                        .border(1.dp, if (on) kc else StBorder, RoundedCornerShape(999.dp))
                        .clickable { keyword = k.keyword }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(k.keyword, color = if (on) Paper.onKeyword else StInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(" ${k.count}", color = if (on) Paper.onKeyword.copy(alpha = 0.75f) else StSub, fontSize = 12.sp)
                }
            }
        }
        val kw = keyword
        Column(
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = pageMax).fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState()).then(if (inDialog) Modifier.dialogNavBars() else Modifier).padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (kw == null) {
                Text("기록이 아직 없어요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
                return@Column
            }
            val leaves = remember(graph, kw) { PathStats.kindLeaves(graph, kw) }
            val sameKw = remember(leaves) { leaves.groupBy { it.keyword }.any { it.value.size >= 2 } }
            var allView by remember(kw) { mutableStateOf(!sameKw) }
            Text(
                "${kw} 기록과 그 안의 기록 ${leaves.size}개", color = StSub, fontSize = 12.sp,
                modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
            )
            // 분포: 잎 중 가장 많은 분류로(같은 기록은 회차 평균 점 하나).
            val main = remember(leaves) { leaves.groupBy { it.keyword }.maxByOrNull { it.value.size }?.value.orEmpty() }
            val axes = remember(main) { com.arch.sns.core.domain.graph.stats.Scatter.axesOf(main) }
            if (axes.size >= 2) {
                val scopes = listOf(main.first().keyword)
                ScatterCard(
                    key = "kind:$kw",
                    pointsOf = { ax, ay -> com.arch.sns.core.domain.graph.stats.Scatter.pointsOf(graph, main, ax, ay) },
                    axes = axes, color = lerp(GraphColors.keyword(main.first().keyword), Color.White, 0.08f),
                    prefs = prefs, scopes = scopes,
                    onChange = { unset, set ->
                        unset.forEach { n -> onShow(scopes.first(), n) }
                        set.forEach { n -> onHide(scopes.first(), n) }
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
            Row(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ViewChip("분류별", !allView) { allView = false }
                ViewChip("모두", allView) { allView = true }
            }
            val cards = remember(graph, kw, allView) {
                if (allView) listOfNotNull(PathStats.kindAllCard(graph, kw)) else PathStats.kindCards(graph, kw)
            }
            if (cards.isEmpty()) Text("기록이 없어요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
            if (allView) {
                cards.firstOrNull()?.let { c ->
                    val ac = com.arch.sns.core.designsystem.ArchColors.accentGlow
                    AllCard(c, ac, lerp(ac, Color.White, 0.08f), prefs.hiddenLines(PathStats.ALL_KEY), onHide = { onHide(PathStats.ALL_KEY, it) }, onShow = { onShow(PathStats.ALL_KEY, it) })
                }
            } else {
                cards.forEach { c ->
                    val kc = GraphColors.keyword(c.keyword)
                    ChildCard(c, kc, lerp(kc, Color.White, 0.08f), prefs.hiddenLines(c.keyword), onHide = { onHide(c.keyword, it) }, onShow = { onShow(c.keyword, it) })
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
