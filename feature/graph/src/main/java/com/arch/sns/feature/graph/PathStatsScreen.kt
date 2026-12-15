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
 * 몸: 흰 카드. 계산은 core/domain PathStats. 색·부품은 PathStatsShared / Cards / Scatter / Kind.
 */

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
