package com.arch.sns.feature.graph

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.PathSizing
import com.arch.sns.core.domain.graph.RecordPath

/**
 * 가운데 원자·시간 줄(2026-11-17). 항목·링크 띠는 [PathFieldsNotesBand], 궤도와는 SubcomposeLayout.
 * 원자 꾹 → 구슬 옆 세로 편집·복사·붙여넣기·휴지통·SNS 카드·초대·내려받기·자료형(2026-11-19·24).
 */
@Composable
internal fun BoxScope.PathCenterHead(
    graph: ConnectionGraph,
    inst: GraphBlock,
    group: RecordPath.Group?,
    spec: PathSizing.Spec,
    sideLine: Boolean,
    belowLine: Boolean,
    atomY: Dp,
    actions: PathActions,
    author: String,
    canEdit: Boolean,
    canPaste: Boolean,
    onExport: (List<GraphBlock>, String) -> Unit,
    /** 같은 기록 바로 추가(번개 배지, 2026-11-30). */
    onBolt: (() -> Unit)? = null,
) {
    var menu by remember(inst.id) { mutableStateOf(false) }
    var shareOpen by remember(inst.id) { mutableStateOf(false) }
    val openDetail = { actions.openSheet(inst.id, true) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // 꾹(2026-11-19): 진동 + 검색창 잠시 숨김(닫으면 원래대로).
    val openMenu = {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        menu = true
    }
    androidx.compose.runtime.LaunchedEffect(menu) { actions.menuOpen(menu) }
    androidx.compose.runtime.DisposableEffect(inst.id) { onDispose { actions.menuOpen(false) } }
    val invite = {
        menu = false
        val head = graph.ancestors(inst).lastOrNull() ?: inst
        actions.openShare(inst.shareId ?: head.shareId ?: head.id)
    }
    val railEdit = { menu = false; actions.open(inst.id); actions.startEdit() }
    val railDelete = { menu = false; actions.askDelete(inst.id) }
    val railShare = { menu = false; shareOpen = true }
    val railExport = {
        menu = false
        onExport(RecordPath.subtree(graph, inst, allInstances = true).reversed(), inst.title)
    }
    val railSettings = { menu = false; actions.openFields(inst.id) }
    val railCopy = { menu = false; actions.copyRecord(inst.id) }
    val railPaste = { menu = false; actions.pasteRecord(inst.id) }
    if (shareOpen) {
        RecordShareDialog(graph, inst, if (inst.mine) author else null) { shareOpen = false }
    }
    if (menu) {
        Box(Modifier.fillMaxSize().clickable { menu = false }.semantics { contentDescription = "메뉴 닫기" })
    }
    // 꾹 메뉴: 구슬 **바로 옆**(2026-11-18). 화면 왼쪽 끝·도구 줄(오른쪽 위)과 떨어뜨림.
    // 폰·가운데 원자: 구슬 오른쪽. 태블릿 sideLine: 구슬과 타이틀 사이(구슬 오른쪽, 화면 맨 오른쪽 금지).
    if (spec.wide) {
        // Fold·Tablet: 원자/시간 줄 → (항목·링크는 PathFieldsNotesBand).
        if (sideLine) {
            Row(
                Modifier.align(Alignment.TopCenter).offset(y = spec.sideTop().dp).fillMaxWidth(0.8f),
                verticalAlignment = Alignment.Top,
            ) {
                AtomWithRail(
                    inst = inst,
                    menu = menu,
                    ballOnly = true,
                    canEdit = canEdit,
                    canPaste = canPaste,
                    onDetail = openDetail,
                    onMenu = openMenu,
                    onEdit = railEdit,
                    onDelete = railDelete,
                    onShare = railShare,
                    onInvite = invite,
                    onExport = railExport,
                    onSettings = railSettings,
                    onCopy = railCopy,
                    onPaste = railPaste,
                    onBolt = onBolt,
                    onPublic = { on, ch -> actions.setPublicLink(inst.id, on, ch) },
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.width(36.dp))
                Column(Modifier.weight(1f)) {
                    CenterTitle(inst, onClick = openDetail)
                    Spacer(Modifier.height(22.dp))
                    PathTimeline(
                        group!!.instances, inst.id, actions.pickInstance, actions.askTime,
                        Modifier.fillMaxWidth(),
                        spec = spec,
                    )
                }
            }
        } else {
            AtomWithRail(
                inst = inst,
                menu = menu,
                ballOnly = false,
                canEdit = canEdit,
                canPaste = canPaste,
                onDetail = openDetail,
                onMenu = openMenu,
                onEdit = railEdit,
                onDelete = railDelete,
                onShare = railShare,
                onInvite = invite,
                onExport = railExport,
                onSettings = railSettings,
                onCopy = railCopy,
                onPaste = railPaste,
                onBolt = onBolt,
                onPublic = { on, ch -> actions.setPublicLink(inst.id, on, ch) },
                modifier = Modifier.align(Alignment.TopCenter).offset(y = spec.sideTop().dp),
            )
        }
    } else {
        // 폰·Cover: 원자 → 시간 줄 → (항목·링크 띠).
        AtomWithRail(
            inst = inst,
            menu = menu,
            ballOnly = false,
            canEdit = canEdit,
            canPaste = canPaste,
            onDetail = openDetail,
            onMenu = openMenu,
            onEdit = railEdit,
            onDelete = railDelete,
            onShare = railShare,
            onInvite = invite,
            onExport = railExport,
            onSettings = railSettings,
            onCopy = railCopy,
            onPaste = railPaste,
            onBolt = onBolt,
            onPublic = { on, ch -> actions.setPublicLink(inst.id, on, ch) },
            modifier = Modifier.align(Alignment.TopCenter).offset(y = atomY - PathSizing.Vert.PHONE_ATOM_NUDGE.dp),
        )
        if (belowLine) {
            PathTimeline(
                group!!.instances, inst.id, actions.pickInstance, actions.askTime,
                Modifier.align(Alignment.TopCenter)
                    .offset(y = spec.phoneTimelineY(atomY.value).dp)
                    .fillMaxWidth()
                    .padding(horizontal = spec.chromePad.dp),
                spec = spec,
            )
        }
    }
}

/**
 * 구슬(+타이틀)과 꾹 메뉴. 메뉴는 구슬 오른쪽에 세로로 붙인다(2026-11-18).
 * 구슬 지름 92dp → 중심에서 오른쪽으로 약 58dp(반경+여백).
 */
@Composable
private fun AtomWithRail(
    inst: GraphBlock,
    menu: Boolean,
    ballOnly: Boolean,
    canEdit: Boolean,
    canPaste: Boolean,
    onDetail: () -> Unit,
    onMenu: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onInvite: () -> Unit,
    onExport: () -> Unit,
    onSettings: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onBolt: (() -> Unit)? = null,
    onPublic: (Boolean, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var hubOpen by remember(inst.id) { mutableStateOf(false) }
    Box(modifier) {
        CenterAtom(inst, Modifier, ballOnly = ballOnly, onClick = onDetail, onLongClick = onMenu, onEditBody = if (canEdit) onEdit else null, onBolt = onBolt.takeUnless { menu })
        if (menu) {
            // 꾹 메뉴(12-08 다시): 오른쪽 세로 줄 대신 **구슬을 감싸는 고리**(궤도 칸 메뉴와 같은 모양).
            // 구슬(92dp) 가운데에서 반지름 74dp, 왼쪽 아래(150°)에서 위를 지나 오른쪽 아래(30°)까지. 아래는 타이틀 자리라 비움.
            val items = buildList {
                if (canEdit) add(RingItem(GraphIcons.Edit, "편집", Paper.accent, Paper.accentInk, onClick = onEdit))
                add(RingItem(GraphIcons.Copy, "복사", Glass.copy(alpha = 0.16f), GraphColors.label, onClick = onCopy))
                if (canPaste) add(RingItem(GraphIcons.Paste, "붙여넣기", Glass.copy(alpha = 0.16f), GraphColors.label, onClick = onPaste))
                add(RingItem(GraphIcons.ShareOut, "공유", Glass.copy(alpha = 0.16f), GraphColors.label) { hubOpen = true })
                if (canEdit) add(RingItem(GraphIcons.Trash, "삭제", StatusColors.dangerOnDark, Color.White, danger = true, onClick = onDelete))
            }
            val r = 74.dp
            val dot = 30.dp
            val cy = 46.dp
            val n = items.size
            // 간격 좁게(12-08): 위 가운데(270°)를 중심으로 34°씩.
            val step = 34f
            val from = 270f - (n - 1) * step / 2
            items.forEachIndexed { k, item ->
                val a = Math.toRadians((from + k * step).toDouble())
                val cos = kotlin.math.cos(a).toFloat(); val sin = kotlin.math.sin(a).toFloat()
                val shown = remember(inst.id) { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(inst.id) { kotlinx.coroutines.delay(k * 30L); shown.animateTo(1f, androidx.compose.animation.core.tween(160)) }
                Box(
                    Modifier.align(Alignment.TopCenter)
                        .offset { IntOffset((r * cos * shown.value).roundToPx(), (cy + r * sin * shown.value - dot / 2).roundToPx()) }
                        .graphicsLayer { alpha = shown.value }.zIndex(3f),
                ) { AtomRailDot(item.icon, item.label, item.bg, item.tint, item.onClick) }
            }
        }
        if (hubOpen) {
            ShareHubSheet(
                inst,
                onDismiss = { hubOpen = false },
                onPublic = if (inst.mine) ({ on, ch -> onPublic(on, ch) }) else null,
                onInvite = if (inst.mine) onInvite else null,
                onImage = if (inst.mine) onShare else null,
                onExport = onExport,
            )
        }
    }
}

/** 가운데 구슬 꾹 메뉴 한 칸(12-08). */
private class RingItem(val icon: ImageVector, val label: String, val bg: Color, val tint: Color, val danger: Boolean = false, val onClick: () -> Unit)

@Composable
private fun AtomRailDot(icon: ImageVector, label: String, bg: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, Glass.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp)) }
}

/**
 * 항목·링크 띠(2026-11-17). SubcomposeLayout이 높이를 재어 궤도를 한 패스에 내린다.
 */
@Composable
internal fun PathFieldsNotesBand(
    graph: ConnectionGraph,
    inst: GraphBlock,
    spec: PathSizing.Spec,
    actions: PathActions,
    modifier: Modifier = Modifier,
    canEdit: Boolean = false,
) {
    val notes = remember(graph, inst.id) { RecordPath.notes(graph, inst, max = 8) }
    Column(
        modifier.fillMaxWidth(if (spec.wide) 0.9f else 1f),
        verticalArrangement = Arrangement.spacedBy(
            if (spec.wide) PathSizing.Vert.BAND_GAP_WIDE.dp else PathSizing.Vert.BAND_GAP_PHONE.dp,
        ),
    ) {
        FieldsBand(
            block = inst,
            onOpen = { actions.openSheet(inst.id, true) },
            maxHeight = spec.fieldsMaxH.dp,
            tablet = spec.isTablet,
            canEdit = canEdit,
            onSaveWire = if (canEdit) ({ actions.saveCell(inst.id, it) }) else null,
            graph = graph,
            onToast = actions.showToast,
        )
        NotesBand(notes, actions.go, tablet = spec.isTablet)
    }
}

@Composable
internal fun BoxScope.PathQueryHead(
    query: String,
    inst: GraphBlock?,
    itemsEmpty: Boolean,
    searchEverywhere: Boolean,
    layoutHeight: Dp,
    onSearchEverywhere: () -> Unit,
) {
    val scoped = inst != null && !searchEverywhere
    Column(
        Modifier.align(Alignment.TopCenter)
            .offset(y = (layoutHeight.value * PathSizing.Vert.QUERY_HEAD_FRAC).dp)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 범위 안내는 찾는 말 위에(12-08).
        if (searchEverywhere && inst != null) {
            Text("전체 기록에서 찾은 결과입니다", color = GraphColors.muted, fontSize = 11.5.sp, modifier = Modifier.padding(bottom = 4.dp))
        } else if (scoped) {
            Text("현재 기록에서 찾은 결과입니다", color = GraphColors.muted, fontSize = 11.5.sp, modifier = Modifier.padding(bottom = 4.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(GraphIcons.Search, contentDescription = null, tint = GraphColors.muted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                query,
                color = GraphColors.label,
                fontSize = 22.sp,
                fontFamily = SerifFamily,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (itemsEmpty) {
            Text(
                "'${query.trim()}'이 들어간 기록이 없어요",
                color = GraphColors.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        if (scoped) {
            Text(
                if (itemsEmpty) "전체에서 찾기" else "전체에서 다시 찾기",
                // 밤하늘 위 글자는 두 모드 모두 밝은 하늘색(2026-11-18, 진한 하늘색은 남색 위에서 안 보였다).
                color = PathPaint.current.accentText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .clickable(onClick = onSearchEverywhere)
                    .semantics { contentDescription = "전체에서 찾기" },
            )
        }
    }
}
