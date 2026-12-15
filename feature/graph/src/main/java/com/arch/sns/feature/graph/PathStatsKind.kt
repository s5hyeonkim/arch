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
