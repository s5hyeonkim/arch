package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 연결 화면 묶음 탭(2026-11-11, "관련 있는 것끼리만 묶어 보고 싶다"는 의견).
 * [전체 N] 다음에 묶음마다 탭 하나(이름은 묶음 가운데 기록의 타이틀, 점은 그 종류 색, 큰 묶음부터), 맨 뒤 [따로 N].
 * 고른 탭은 밝은 바탕. 같은 탭을 다시 누르면 전체로. 가로로 밀어 넘긴다. 기록이 있으면 늘 보인다.
 * 넘칠 때(2026-11-11): 더 밀 수 있는 쪽 끝을 흐리게 사라지게 하고, 고른 탭이 가려져 있으면 보이게 저절로 민다.
 * 묶음이 [LIST_FROM]개 이상이면 줄 끝에 "목록" 버튼: 누르면 모든 묶음을 시트로.
 */
private const val LIST_FROM = 8

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun GraphTabs(
    tabs: List<GraphTab>,
    selected: String?,
    total: Int,
    onSelect: (String?) -> Unit,
    /** 묶음 이름 바꾸기(핵 id, 새 이름 또는 null=자동). 탭을 꾹 누르거나 목록의 ✎(2026-11-11). */
    onRename: (String, String?) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var renaming by remember { mutableStateOf<GraphTab?>(null) }
    renaming?.let { t -> RenameGroupDialog(t, onDismiss = { renaming = null }) { name -> renaming = null; onRename(t.key, name) } }
    val scroll = rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // 탭마다 (왼쪽, 오른쪽) 위치(줄 안, px). 고른 탭으로 밀 때 쓴다.
    val spots = remember { mutableStateMapOf<String, Pair<Int, Int>>() }
    var viewport by remember { mutableIntStateOf(0) }
    var listOpen by remember { mutableStateOf(false) }
    val selKey = selected ?: "^all"
    LaunchedEffect(selKey, viewport, spots[selKey]) {
        val (l, r) = spots[selKey] ?: return@LaunchedEffect
        if (viewport <= 0) return@LaunchedEffect
        val pad = with(density) { 24.dp.roundToPx() }
        when {
            l < scroll.value + pad -> scroll.animateScrollTo((l - pad).coerceAtLeast(0))
            r > scroll.value + viewport - pad -> scroll.animateScrollTo((r - viewport + pad).coerceAtMost(scroll.maxValue))
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val fade = with(density) { 24.dp.toPx() }
        Row(
            Modifier.weight(1f)
                .onSizeChanged { viewport = it.width }
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    // 더 밀 수 있는 쪽 끝을 흐리게(양쪽 따로).
                    if (scroll.value < scroll.maxValue) drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = size.width - fade, endX = size.width),
                        blendMode = BlendMode.DstOut,
                    )
                    if (scroll.value > 0) drawRect(
                        Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = 0f, endX = fade),
                        blendMode = BlendMode.DstOut,
                    )
                }
                .horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            fun Modifier.spot(key: String) = onGloballyPositioned { c ->
                val x = c.positionInParent().x.toInt()
                spots[key] = x to (x + c.size.width)
            }
            TabChip("전체", null, total, selected == null, modifier = Modifier.spot("^all")) { onSelect(null) }
            tabs.forEach { t ->
                TabChip(
                    t.name, t.keyword, t.count, selected == t.key, field = t.key == FIELD_TAB, modifier = Modifier.spot(t.key),
                    onLongClick = { if (t.key != FIELD_TAB) renaming = t },
                ) { onSelect(t.key) }
            }
        }
        if (tabs.size >= LIST_FROM) {
            Row(
                Modifier.padding(start = 6.dp).clip(RoundedCornerShape(999.dp)).background(Color(0x991B2236))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(999.dp)).clickable { listOpen = true }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("목록", color = Color(0xFFE7EAF2), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(4.dp))
                Text("▾", color = Color(0x99E7EAF2), fontSize = 11.sp)
            }
        }
    }
    if (listOpen) {
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { listOpen = false }, containerColor = Paper.white) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text("묶음 ${tabs.count { it.key != FIELD_TAB }}개", color = Paper.sub, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 6.dp))
                ListRow("전체", null, total, selected == null, false) { listOpen = false; if (selected != null) onSelect(null) }
                tabs.forEach { t ->
                    ListRow(t.name, t.keyword, t.count, selected == t.key, t.key == FIELD_TAB, onEdit = if (t.key == FIELD_TAB) null else ({ listOpen = false; renaming = t })) { listOpen = false; if (selected != t.key) onSelect(t.key) }
                }
            }
        }
    }
}

/** 목록 시트 한 줄: 점 · 이름 · 기록 수, 고른 것은 ✓. */
@Composable
private fun ListRow(name: String, keyword: String?, count: Int, on: Boolean, field: Boolean, onEdit: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (on) Color(0xFFEEF4F8) else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            keyword != null -> Box(Modifier.size(9.dp).clip(CircleShape).background(GraphColors.keyword(keyword)))
            field -> Box(Modifier.size(9.dp).clip(CircleShape).border(1.dp, Paper.sub, CircleShape))
            else -> Box(Modifier.size(9.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(name, color = Paper.ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("$count", color = Paper.sub, fontSize = 13.sp)
        if (on) Text("  ✓", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (onEdit != null) {
            Box(Modifier.padding(start = 6.dp).size(32.dp).clip(CircleShape).clickable(onClick = onEdit), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(GraphIcons.Edit, contentDescription = "이름 바꾸기", tint = Paper.sub, modifier = Modifier.size(15.dp))
            }
        }
    }
}

/**
 * 묶음 이름 창(2026-11-11). 기본 이름은 최상위 부모(핵)의 타이틀. 20자까지, 비우고 저장하면 자동 이름으로.
 * 같은 이름도 허용한다.
 */
@Composable
private fun RenameGroupDialog(tab: GraphTab, onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    var text by remember(tab.key) { mutableStateOf(if (tab.custom) tab.name else "") }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper.bg).padding(horizontal = 18.dp, vertical = 18.dp)) {
            Text("탭 이름", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("비워 두면 최상위 부모 기록의 타이틀(${tab.auto})로 대체합니다.", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white).border(1.dp, Color(0xFFE7E3DD), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tab.keyword?.let { Box(Modifier.size(9.dp).clip(CircleShape).background(GraphColors.keyword(it))); Spacer(Modifier.width(10.dp)) }
                Box(Modifier.weight(1f)) {
                    if (text.isEmpty()) Text(tab.auto, color = Color(0xFFB5B1AA), fontSize = 16.sp)
                    androidx.compose.foundation.text.BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(20) },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Paper.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("${text.length}/20", color = Paper.sub, fontSize = 11.sp)
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Paper.chip).clickable(onClick = onDismiss).padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text("취소", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Paper.accent).clickable { onSave(text.trim().ifEmpty { null }) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text("저장", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TabChip(name: String, keyword: String?, count: Int, on: Boolean, field: Boolean = false, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier.then(if (on) Modifier.shadow(8.dp, shape) else Modifier).clip(shape)
            .background(if (on) Paper.bg else Color(0x991B2236))
            .border(1.dp, if (on) Color.Transparent else Color(0x33FFFFFF), shape)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 점 · 이름 · 수 사이를 넉넉히(2026-11-11): 8dp, 7dp.
        if (keyword != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(keyword)))
            Spacer(Modifier.width(8.dp))
        } else if (field) {
            Box(Modifier.size(8.dp).clip(CircleShape).border(1.dp, if (on) Paper.sub else Color(0x99FFFFFF), CircleShape))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            if (name.length > 12) name.take(11) + "…" else name,
            color = if (on) Paper.ink else Color(0xFFE7EAF2),
            fontSize = 13.sp,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(7.dp))
        Text("$count", color = if (on) Paper.sub else Color(0x99E7EAF2), fontSize = 11.sp)
    }
}
