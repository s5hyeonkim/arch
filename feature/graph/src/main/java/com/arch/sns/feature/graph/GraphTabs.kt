package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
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
 * 연결 화면 묶음 고르기(2026-11-11 다시: 가로 탭 줄 대신 "지금 묶음" 버튼 하나와 목록).
 * 왼쪽 위 버튼에 지금 보는 묶음(전체 · 묶음 이름 · 홀로)과 기록 수, ▾. 누르면 묶음 목록 시트(맨 위 묶음 이름 찾기).
 * 버튼을 꾹 누르면 지금 묶음 이름 바꾸기. 오른쪽에 기록 찾기(돋보기 원).
 * 목록 줄: 꾹 누르면 이름 바꾸기, 왼쪽으로 밀면 [편집] [삭제](삭제는 묶음의 기록 모두, 확인 창).
 * 묶음 이름은 정한 이름, 없으면 최상위 부모(핵)의 타이틀.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun GraphTabs(
    tabs: List<GraphTab>,
    selected: String?,
    total: Int,
    onSelect: (String?) -> Unit,
    /** 묶음 이름 바꾸기(핵 id, 새 이름 또는 null=자동). 버튼을 꾹 누르거나 목록의 ✎(2026-11-11). */
    onRename: (String, String?) -> Unit = { _, _ -> },
    /** 기록 찾기(돋보기). */
    onSearch: () -> Unit = {},
    /** 묶음의 기록 모두 지우기(핵 id, 2026-11-12). 목록 줄을 왼쪽으로 밀어 [삭제]. */
    onDeleteGroup: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var renaming by remember { mutableStateOf<GraphTab?>(null) }
    var listOpen by remember { mutableStateOf(false) }
    renaming?.let { t -> RenameGroupDialog(t, onDismiss = { renaming = null }) { name -> renaming = null; onRename(t.key, name) } }
    var deleting by remember { mutableStateOf<GraphTab?>(null) }
    deleting?.let { t -> DeleteGroupDialog(t, onDismiss = { deleting = null }) { deleting = null; onDeleteGroup(t.key) } }
    val cur = tabs.firstOrNull { it.key == selected }
    val shape = RoundedCornerShape(999.dp)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // 지금 묶음 버튼
        Row(
            Modifier.weight(1f, fill = false).shadow(8.dp, shape).clip(shape).background(Paper.bg)
                .combinedClickable(
                    onLongClick = { if (cur != null && cur.key != FIELD_TAB) renaming = cur },
                    onClick = { listOpen = true },
                )
                .padding(start = 14.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                cur?.keyword != null -> { Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(cur.keyword))); Spacer(Modifier.width(8.dp)) }
                cur?.key == FIELD_TAB -> { Box(Modifier.size(8.dp).clip(CircleShape).border(1.dp, Paper.sub, CircleShape)); Spacer(Modifier.width(8.dp)) }
            }
            Text(cur?.name ?: "전체", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(7.dp))
            Text("${cur?.count ?: total}", color = Paper.sub, fontSize = 12.sp)
            Spacer(Modifier.width(6.dp))
            Text("▾", color = Paper.sub, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        // 기록 찾기
        Box(
            Modifier.size(40.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(Paper.bg).clickable(onClick = onSearch)
                .semantics { contentDescription = "기록 찾기" },
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Icon(GraphIcons.Search, contentDescription = null, tint = Paper.ink, modifier = Modifier.size(18.dp)) }
    }
    if (listOpen) {
        var q by remember { mutableStateOf("") }
        val nq = com.arch.sns.core.domain.graph.ConnectionGraph.normalize(q)
        val shown = if (nq.isEmpty()) tabs else tabs.filter { com.arch.sns.core.domain.graph.ConnectionGraph.normalize(it.name + " " + it.auto).contains(nq) }
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { listOpen = false }, containerColor = Paper.white) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text("묶음 ${tabs.count { it.key != FIELD_TAB }}개", color = Paper.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 10.dp))
                // 묶음 찾기(2026-11-11): 이름(정한 이름·자동 이름)에 들어 있으면. 띄어쓰기·대소문자 무시.
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.chip).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(GraphIcons.Search, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (q.isEmpty()) Text("묶음 이름 찾기", color = Color(0xFF9C978F), fontSize = 15.sp)
                        androidx.compose.foundation.text.BasicTextField(
                            value = q, onValueChange = { q = it }, singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = Paper.ink, fontSize = 15.sp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (q.isNotEmpty()) Text("지우기", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { q = "" }.padding(horizontal = 6.dp, vertical = 2.dp))
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    if (nq.isEmpty()) ListRow("전체", null, total, selected == null, false) { listOpen = false; if (selected != null) onSelect(null) }
                    shown.forEach { t ->
                        val group = t.key != FIELD_TAB
                        ListRow(
                            t.name, t.keyword, t.count, selected == t.key, !group,
                            onEdit = if (group) ({ listOpen = false; renaming = t }) else null,
                            onDelete = if (group) ({ listOpen = false; deleting = t }) else null,
                        ) { listOpen = false; if (selected != t.key) onSelect(t.key) }
                    }
                    if (shown.isEmpty()) Text("맞는 묶음이 없어요", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

/**
 * 목록 시트 한 줄: 점 · 이름 · 기록 수, 고른 것은 ✓(2026-11-12: ✎ 아이콘은 없앰).
 * [onEdit]·[onDelete]가 있으면(묶음 줄) 꾹 누르면 이름 바꾸기, **왼쪽으로 밀면** 오른쪽에 [편집] [삭제]가 드러난다(2026-11-12 방향 바꿈).
 * 밀다 놓으면 절반 넘게 밀었을 때 열린 채로, 아니면 닫힌다. 열린 줄을 누르면 닫힌다.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ListRow(name: String, keyword: String?, count: Int, on: Boolean, field: Boolean, onEdit: (() -> Unit)? = null, onDelete: (() -> Unit)? = null, onClick: () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val actionsW = with(density) { 132.dp.toPx() }
    val offset = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val swipe = onEdit != null || onDelete != null
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))) {
        if (swipe && offset.value < 0f) {
            // 밀면 드러나는 동작(오른쪽)
            Row(Modifier.matchParentSize().background(Color(0xFFF4F2EE)).padding(end = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (onEdit != null) SwipeAction(GraphIcons.Edit, "편집", Paper.accentInk, Color(0xFFE3EEF5)) { scope.launch { offset.animateTo(0f) }; onEdit() }
                if (onDelete != null) SwipeAction(GraphIcons.Trash, "삭제", Color(0xFFD64545), Color(0xFFFBE9E7)) { scope.launch { offset.animateTo(0f) }; onDelete() }
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .graphicsLayer { translationX = offset.value }
                .background(if (on) Color(0xFFEEF4F8) else Paper.white)
                .then(
                    if (swipe) Modifier.pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = { scope.launch { offset.animateTo(if (offset.value < -actionsW / 2) -actionsW else 0f) } },
                            onDragCancel = { scope.launch { offset.animateTo(0f) } },
                        ) { change, dx ->
                            change.consume()
                            scope.launch { offset.snapTo((offset.value + dx).coerceIn(-actionsW, 0f)) }
                        }
                    } else Modifier,
                )
                .combinedClickable(
                    onLongClick = onEdit,
                    onClick = { if (offset.value < 0f) scope.launch { offset.animateTo(0f) } else onClick() },
                )
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                keyword != null -> Box(Modifier.size(9.dp).clip(CircleShape).background(GraphColors.keyword(keyword)))
                field -> Box(Modifier.size(9.dp).clip(CircleShape).border(1.dp, Paper.sub, CircleShape))
                else -> Box(Modifier.size(9.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(name, color = Paper.ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("$count", color = Paper.sub, fontSize = 13.sp)
            if (on) Text("  ✓", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SwipeAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, ink: Color, bg: Color, onClick: () -> Unit) {
    Column(
        Modifier.width(60.dp).padding(horizontal = 2.dp).clip(RoundedCornerShape(10.dp)).background(bg).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(17.dp))
        Text(label, color = ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

/** 묶음 삭제 확인(2026-11-12): 묶음 안 기록 N개를 모두 지운다. 되돌릴 수 없다. */
@Composable
private fun DeleteGroupDialog(tab: GraphTab, onDismiss: () -> Unit, onDelete: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Paper.bg).padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFFBE9E7)), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(GraphIcons.Trash, contentDescription = null, tint = Color(0xFFD64545), modifier = Modifier.size(22.dp))
            }
            Text("묶음을 지울까요?", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white).border(1.dp, Color(0xFFE7E3DD), RoundedCornerShape(12.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tab.keyword?.let { Box(Modifier.size(10.dp).clip(CircleShape).background(GraphColors.keyword(it))); Spacer(Modifier.width(10.dp)) }
                Text(tab.name, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("기록 ${tab.count}개", color = Paper.sub, fontSize = 12.sp)
            }
            Text(
                "이 묶음의 기록 ${tab.count}개를 모두 지워요. 다른 묶음에서 이 기록들을 가리키던 링크는 글자로 남아요.",
                color = Color(0xFF3C3A36), fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 12.dp),
            )
            Text("지우면 되돌릴 수 없어요", color = Color(0xFFD64545), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Paper.chip).clickable(onClick = onDismiss).padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text("취소", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFFD64545)).clickable(onClick = onDelete).padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text("모두 지우기", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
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
