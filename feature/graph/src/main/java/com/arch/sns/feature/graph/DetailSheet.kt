package com.arch.sns.feature.graph

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.drawText
import com.arch.sns.core.domain.graph.ArchiveNo
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.CoverSlot
import com.arch.sns.core.designsystem.DayMarkSlot
import com.arch.sns.core.designsystem.FieldValueSlot
import com.arch.sns.core.designsystem.LocalArchSkin
import com.arch.sns.core.designsystem.PeriodMarkSlot
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordDetail
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.domain.graph.RecordTable
import com.arch.sns.core.ui.RemoteImage

/*
 * 상세 보기(2026-11-16, 명세 "기록 시트(상세 보기)"): 가운데 원자를 누르면 아래에서 올라오는 흰 시트, 매거진 한 쪽처럼.
 * 도구 줄(나가기, 편집, 휴지통), 대표 사진, 상위 머리글, 굵은 윗줄, 눈썹 글, 큰 명조 타이틀, 바이라인(글쓴이, 날짜 알약),
 * 항목(머리글 없음), 링크(머리글 없음). 하위 기록, 시간 줄, 이전·다음 아카이브는 두지 않는다. 시트 밖을 누르면 닫힌다.
 */

private val Sub get() = Paper.faint
private val Rule get() = Paper.line

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DetailSheet(
    graph: ConnectionGraph,
    block: GraphBlock,
    /** 크레딧 `글 sohyeon`. null이면 숨김(내 기록이고 공유 모음 밖). */
    author: String?,
    onClose: () -> Unit,
    /** 고칠 권한이 없으면 null. */
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    /** 맨 위 기록이면 공유(사람 아이콘). 아니면 null. */
    onShare: (() -> Unit)?,
    /** 기록 복사(2026-11-24). */
    onCopy: (() -> Unit)? = null,
    /** 이 기록 아래에 붙여넣기. 클립이 없으면 null. */
    onPaste: (() -> Unit)? = null,
    /** 상위 머리글과 링크를 누르면 그 기록으로. */
    onGo: (String) -> Unit,
    /** 날짜 메뉴에서 같은 기록의 다른 회차를 고르면 시트가 그 회차로. */
    onPick: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    /** 같은 분류 이전·다음 아카이브로 시트를 넘기기(2026-11-18). */
    onFlip: (String) -> Unit = {},
    /** 다른 SNS로 이미지 카드 공유(2026-11-18). null이면 버튼 없음(내 기록만). 값은 카드 크레딧. */
    shareCredit: String? = null,
    /** 위아래로 당겨 이전·다음 아카이브(2026-11-20). 전체 페이지·옆 칸만(절반 시트는 아래로 당기면 닫혀서). */
    pullFlip: Boolean = false,
    /** 링크 칸 저장(상세에서 이름·대상 고치기, 2026-11-23). null이면 링크 고치기 없음. */
    onSaveWire: ((List<Map<String, Any?>>) -> Unit)? = null,
    /** 링크 고치기 창의 기록 찾기. */
    linkSearch: (String) -> List<GraphBlock> = { emptyList() },
    /** 값 복사 뒤 알림(2026-11-24). */
    onToast: (String) -> Unit = {},
    /** 남의 기록 신고(2026-11-30). 내 기록이면 null. */
    onReport: ((reason: String, note: String?) -> Unit)? = null,
    /** 자료형 관리(2026-11-30, 꾹 메뉴에서 옮김). 고칠 권한이 없으면 null. */
    onFields: (() -> Unit)? = null,
    /** 링크로 공개(2026-12-01). 내 기록이 아니면 null. */
    onPublic: ((Boolean, Boolean) -> Unit)? = null,
) {
    var hubOpen by remember(block.id) { mutableStateOf(false) }
    var reportOpen by remember(block.id) { mutableStateOf(false) }
    if (reportOpen && onReport != null) RecordReportDialog(block.title, { reportOpen = false }, onReport)
    var shareOpen by remember(block.id) { mutableStateOf(false) }
    if (shareOpen) RecordShareDialog(graph, block, shareCredit) { shareOpen = false }
    if (hubOpen) ShareHubSheet(
        block,
        onDismiss = { hubOpen = false },
        onInvite = onShare,
        onImage = if (shareCredit != null) ({ shareOpen = true }) else null,
        onPublic = onPublic,
    )
    /** 고치는 링크 줄: 지금 이름(없으면 "")과 대상들. */
    var linkEdit by remember(block.id) { mutableStateOf<Pair<String, List<GraphBlock>>?>(null) }
    linkEdit?.let { (oldKey, targets) ->
        DetailLinkDialog(
            graph = graph,
            block = block,
            oldKey = oldKey,
            initialTargets = targets,
            search = linkSearch,
            onDismiss = { linkEdit = null },
            onSave = { newKey, picked ->
                linkEdit = null
                onSaveWire?.invoke(applyDetailLinks(block, oldKey, newKey, picked))
            },
        )
    }
    val parent = graph.parentOf(block)
    // 항목은 한 줄에 하나(2026-11-18): 짧은 값은 이름 왼쪽·값 오른쪽 한 줄, 긴 글·리스트·장소·테이블은 이름 아래.
    // 선택 칸은 옵션·색 정의를 조상에서 붙여 둔다(자손 칸에는 값만 있어서, 2026-11-19).
    val cells = remember(block, graph) {
        RecordDetail.cells(block).map { c ->
            if (c.kind !in com.arch.sns.core.domain.graph.ScopeFields.choiceKinds) c
            else {
                val def = com.arch.sns.core.domain.graph.ScopeFields.defFor(graph, block, c.key)
                if (def == null) c else c.copy(field = c.field + ("type" to def["type"]))
            }
        }
    }
    val notes = remember(graph, block.id) { RecordPath.notes(graph, block, max = 20) }
    val ink = Paper.ink
    val dark = com.arch.sns.core.designsystem.ArchPaper.dark
    /** 굵은 먹색 줄(인용 줄). 다크는 조금 낮춘다(2026-11-18). */
    val rule2 = if (dark) ink.copy(alpha = 0.55f) else ink
    val kc = GraphColors.keyword(block.keyword)
    val skin = LocalArchSkin.current
    val titleFam = skin.titleFamily
    val diary = skin.dayMark == DayMarkSlot.Stamp
    // 아카이브 번호(같은 기록은 같은 번호, 회차 `-2`)와 같은 분류 이전·다음 대상(2026-11-18).
    val archive = remember(graph, block.id) { ArchiveNo.label(graph, block) }
    val (prevNo, nextNo) = remember(graph, block.id) { ArchiveNo.neighbors(graph, block) }
    // 옆으로 밀어 넘기기: 손가락을 따라 조금 움직이고, 72dp를 넘겨 놓으면 넘김.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val flipAt = with(density) { 72.dp.toPx() }
    var dragX by remember(block.id) { mutableStateOf(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // 위아래로 넘기기(2026-11-20·24, 종이 넘기듯): 맨 위에서 더 내리면 이전, 맨 아래에서 더 올리면 다음.
    // 160dp·당김 저항(민감도↓). 넘기면 짧은 진동과 하늘색 안내, 그 상태로 놓으면 넘김.
    val pullAt = with(density) { 160.dp.toPx() }
    var pull by remember(block.id) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var flipDir by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val scroll = remember(block.id) { androidx.compose.foundation.ScrollState(0) }
    val pullConn = remember(block.id, prevNo, nextNo, pullFlip) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (pull == 0f || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
                val dy = available.y
                val c = when {
                    pull > 0f && dy < 0f -> maxOf(dy, -pull)
                    pull < 0f && dy > 0f -> minOf(dy, -pull)
                    else -> 0f
                }
                pull += c
                return androidx.compose.ui.geometry.Offset(0f, c)
            }
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (!pullFlip || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput || available.y == 0f) return androidx.compose.ui.geometry.Offset.Zero
                val dy = available.y
                val can = (dy > 0f && prevNo != null) || (dy < 0f && nextNo != null)
                val before = kotlin.math.abs(pull)
                // 손가락 이동보다 덜 쌓이게(0.55) — 끝에서 살짝 튕겨도 바로 안 넘어가게(2026-11-24).
                pull += if (can) dy * 0.55f else dy * 0.18f
                if (can && before < pullAt && kotlin.math.abs(pull) >= pullAt) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate)
                return androidx.compose.ui.geometry.Offset(0f, dy)
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (pull == 0f) return androidx.compose.ui.unit.Velocity.Zero
                val to = when {
                    pull >= pullAt -> prevNo
                    pull <= -pullAt -> nextNo
                    else -> null
                }
                val dir = if (pull > 0f) -1 else 1
                pull = 0f
                if (to != null) {
                    flipDir = dir
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureEnd)
                    onFlip(to.block.id)
                }
                return available
            }
        }
    }
    val pulled by androidx.compose.animation.core.animateFloatAsState(
        pull * 0.4f,
        if (pull == 0f) androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow) else androidx.compose.animation.core.snap(),
        label = "pull",
    )
    // 넘긴 쪽에서 들어온다: 다음이면 아래에서, 이전이면 위에서 48dp.
    val enter = remember(block.id) { androidx.compose.animation.core.Animatable(flipDir.toFloat()) }
    androidx.compose.runtime.LaunchedEffect(block.id) { enter.animateTo(0f, androidx.compose.animation.core.tween(240)); flipDir = 0 }
    val hintStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val subInk = Sub
    val onInk = Paper.accentInk
    // 내용이 짧아도 시트 높이 유지(2026-11-16). 절반에서 위로 올리면 전체 페이지(오버레이, 2026-11-23).
    // 넓은 화면은 본문을 최대 640dp로 가운데(2026-11-17).
    // 도구 줄은 스크롤 밖 고정(2026-11-22): 편집·삭제가 본문과 함께 사라지지 않게.
    Column(
        Modifier.fillMaxWidth().fillMaxHeight()
            .pinchToggle(onOut = {}, onIn = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate); onClose() }),
    ) {
    // 상단 바(2026-11-24): 공통 [PaperTopBar](자료형 관리와 같음). 분류 색 띠 + 줄, 내리면 그림자·타이틀.
    PaperTopBar(
        tint = kc,
        title = block.title,
        onBack = onClose,
        scrolled = scroll.value > 24,
        titleShown = scroll.value > 160,
        actions = {
            // 공유 하나로(2026-11-30): SNS 이미지·멤버는 `공유` 시트.
            if (shareCredit != null || onShare != null || onPublic != null) ToolIcon(GraphIcons.ShareOut, "공유", { hubOpen = true })
            if (onCopy != null) ToolIcon(GraphIcons.Copy, "복사", onCopy)
            if (onPaste != null) ToolIcon(GraphIcons.Paste, "붙여넣기", onPaste)
            if (onFields != null) ToolIcon(GraphIcons.Tune, "자료형", onFields)
            if (onEdit != null) ToolIcon(GraphIcons.Edit, "편집", onEdit, Paper.accentInk)
            if (onDelete != null) ToolIcon(GraphIcons.Trash, "삭제", onDelete, Paper.error)
            if (onReport != null) ToolIcon(GraphIcons.Flag, "신고", { reportOpen = true }, Paper.sub)
        },
        below = if (prevNo == null && nextNo == null) null else ({
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (prevNo != null) FlipLink("‹", prevNo, start = true) { onFlip(prevNo.block.id) } else Spacer(Modifier.width(1.dp))
                if (nextNo != null) FlipLink("›", nextNo, start = false) { onFlip(nextNo.block.id) }
            }
        }),
    )
    Box(
        Modifier.weight(1f).fillMaxWidth()
            .pointerInput(block.id, prevNo, nextNo) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val to = when {
                            dragX > flipAt -> prevNo
                            dragX < -flipAt -> nextNo
                            else -> null
                        }
                        dragX = 0f
                        if (to != null) {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureEnd)
                            onFlip(to.block.id)
                        }
                    },
                    onDragCancel = { dragX = 0f },
                ) { ch, dx ->
                    val can = (dx > 0 && prevNo != null) || (dx < 0 && nextNo != null)
                    dragX += if (can) dx else dx * 0.25f
                    ch.consume()
                }
            }
            .nestedScroll(pullConn)
            .drawBehind {
                if (kotlin.math.abs(pulled) < 1f) return@drawBehind
                val top = pulled > 0f
                val n = if (top) prevNo else nextNo
                val past = n != null && kotlin.math.abs(pull) >= pullAt
                val label = when {
                    n == null -> if (top) "처음 아카이브예요" else "마지막 아카이브예요"
                    else -> (if (past) "놓으면 " else "") + (if (top) "이전 아카이브  " else "다음 아카이브  ") + n.no.text + " " + n.block.title
                }
                val t = measurer.measure(label, hintStyle.copy(color = if (past) onInk else subInk), maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = (size.width - 48.dp.toPx()).toInt().coerceAtLeast(1)))
                val gap = kotlin.math.abs(pulled)
                val y = if (top) (gap - t.size.height) / 2f else size.height - (gap + t.size.height) / 2f
                drawText(t, topLeft = androidx.compose.ui.geometry.Offset((size.width - t.size.width) / 2f, y), alpha = (gap / (pullAt * 0.4f)).coerceIn(0f, 1f))
            }
            .graphicsLayer {
                translationX = dragX * 0.35f
                translationY = pulled + enter.value * 48.dp.toPx()
                alpha = (1f - (kotlin.math.abs(dragX) / (flipAt * 6)).coerceAtMost(0.25f)) * (1f - kotlin.math.abs(enter.value) * 0.6f)
            }
            .verticalScroll(scroll),
        contentAlignment = Alignment.TopCenter,
    ) {
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth()
            .drawBehind {
                if (diary) {
                    // 줄 공책 힌트(옅게).
                    val step = 28.dp.toPx()
                    var y = step
                    val line = ink.copy(alpha = 0.06f)
                    while (y < size.height) {
                        drawLine(line, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1.dp.toPx())
                        y += step
                    }
                } else {
                    drawRect(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            listOf(kc.copy(alpha = if (dark) 0.20f else 0.16f), kc.copy(alpha = 0f)),
                            center = androidx.compose.ui.geometry.Offset(size.width * 0.88f, 150.dp.toPx()),
                            radius = 280.dp.toPx(),
                        ),
                    )
                }
            }
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, bottom = 28.dp),
    ) {
        // 대표 사진(스킨: 둥근 / 폴라로이드, 2026-11-23).
        block.cover?.let { cover ->
            // 폰은 190dp 안팎, 넓으면 폭의 16:10 비율로 최대 320dp(2026-11-17).
            // 누르면 크게 보기(2026-11-19, 타임라인 사진과 같은 창). 사진이 여럿이면 옆으로 넘김.
            var viewer by remember(block.id) { mutableStateOf(false) }
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val h = (maxWidth * 0.625f).coerceIn(190.dp, 320.dp)
                val url = if (cover.startsWith("users/")) GraphWire.thumbOf(cover) else cover
                if (skin.cover == CoverSlot.Polaroid) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer { rotationZ = -1.2f }
                            .shadow(6.dp, RoundedCornerShape(2.dp))
                            .background(Color(0xFFF4F1E8))
                            .padding(top = 10.dp, start = 10.dp, end = 10.dp, bottom = 28.dp)
                            .clickable { viewer = true },
                    ) {
                        RemoteImage(
                            url,
                            Modifier.fillMaxWidth().height(h - 24.dp).clip(RoundedCornerShape(1.dp)),
                            contentDescription = "대표 사진, 눌러 크게 보기",
                        )
                    }
                } else {
                    RemoteImage(
                        url,
                        Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(12.dp)).clickable { viewer = true },
                        contentDescription = "대표 사진, 눌러 크게 보기",
                    )
                }
            }
            if (viewer) PhotoViewer(block.photos, title = block.title) { viewer = false }
            Spacer(Modifier.height(16.dp))
        }
        // 상위 머리글 줄(2026-11-17): 왼쪽 `종로 ›`(누르면 그 기록으로), 오른쪽 끝 `글 sohyeon`. 상위가 없어도 글쓴이는 오른쪽.
        if (parent != null || author != null) Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (parent != null) {
                Text(
                    "${parent.title} ›", color = Paper.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(6.dp)).clickable { onGo(parent.id) }.padding(vertical = 4.dp),
                )
            } else {
                Spacer(Modifier.width(1.dp))
            }
            if (author != null) Text(
                "글 ${author.removePrefix("@")}", color = Sub, fontSize = 11.5.sp, fontStyle = FontStyle.Italic, maxLines = 1,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        // 잡지 윗줄 / 다이어리면 분류 테이프(2026-11-23).
        if (skin.periodMark == PeriodMarkSlot.Tape) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .graphicsLayer { rotationZ = -0.8f }
                    .drawBehind {
                        drawRect(kc.copy(alpha = 0.78f))
                        val step = 6.dp.toPx()
                        var x = -size.height
                        while (x < size.width + size.height) {
                            drawLine(
                                Color.White.copy(alpha = 0.18f),
                                androidx.compose.ui.geometry.Offset(x, 0f),
                                androidx.compose.ui.geometry.Offset(x + size.height, size.height),
                                1.2.dp.toPx(),
                            )
                            x += step
                        }
                    }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    "@${block.keyword}",
                    color = com.arch.sns.core.designsystem.ArchPaper.onKeyword,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = skin.handFamily,
                    maxLines = 1,
                )
            }
        } else {
            Box(
                Modifier.fillMaxWidth().height(3.dp).background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        0f to kc, 0.28f to kc, 0.42f to rule2.copy(alpha = 0.45f), 1f to rule2.copy(alpha = 0.15f),
                    ),
                ),
            )
        }
        Spacer(Modifier.height(10.dp))
        // 눈썹·타이틀 뒤에 큰 명조 아카이브 번호(잡지 호수처럼, 분류 색 옅게).
        Box(Modifier.fillMaxWidth()) {
            ArchiveNo.of(graph, block)?.let { no ->
                Text(
                    "%03d".format(no.base), color = kc.copy(alpha = if (dark) 0.16f else 0.22f),
                    fontSize = 96.sp, lineHeight = 96.sp, fontFamily = titleFam, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).offset(y = (-14).dp),
                )
            }
            Column {
                // 눈썹 글 줄: 분류 이름 알약(기본) / 테이프일 땐 ARCHIVE만 · 날짜. 완료 도장.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (skin.periodMark != PeriodMarkSlot.Tape) {
                        Text(
                            block.keyword, color = ink, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(kc.copy(alpha = if (dark) 0.26f else 0.32f))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        archive?.let { if (skin.periodMark == PeriodMarkSlot.Tape) it else "  $it" } ?: "",
                        color = Sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    if (diary && block.planStatus == PlanStatus.Done) {
                        Box(
                            Modifier
                                .padding(end = 8.dp)
                                .size(28.dp)
                                .graphicsLayer { rotationZ = stampTilt(block.id) }
                                .clip(CircleShape)
                                .background(kc.copy(alpha = 0.92f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stampLabel(block.title),
                                color = com.arch.sns.core.designsystem.ArchPaper.onKeyword,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = skin.handFamily,
                            )
                        }
                    }
                    DatePill(graph, block, onPick)
                }
                Spacer(Modifier.height(10.dp))
                Text(block.title, color = ink, fontSize = 30.sp, lineHeight = 36.sp, fontFamily = titleFam, fontWeight = FontWeight.Bold)
                block.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                    Text(
                        sub,
                        color = Sub,
                        fontSize = 14.sp,
                        fontFamily = if (diary) skin.handFamily else null,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        // 항목
        if (cells.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = Rule)
            // 값 탭=복사(URL·장소는 열기), 꾹=메뉴(복사·편집)(2026-11-24).
            // 열기는 바깥에서 처리: 안쪽 clickable을 두면 combinedClickable에 가로막힐 수 있음.
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            var cellMenu by remember(block.id) { mutableStateOf<String?>(null) }
            fun copyCell(c: RecordDetail.Cell) {
                val t = RecordDetail.copyText(c)
                if (t.isBlank()) return
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(t))
                onToast("값을 복사했어요")
            }
            cells.forEach { c ->
                Box {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    when (c.kind) {
                                        "url" -> c.field["value"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(onOpenUrl)
                                        "place" -> mapUrlOf(listOf(c.field))?.let(onOpenUrl)
                                        else -> copyCell(c)
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    cellMenu = c.key
                                },
                            ),
                    ) {
                        // URL·장소 아이콘/칸은 바깥 탭이 열기를 받음(clickable=false).
                        if (inlineCell(c)) InlineCell(c, onOpenUrl, openInside = false) else CellView(c, onOpenUrl, Modifier.fillMaxWidth(), openInside = false)
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = cellMenu == c.key,
                        onDismissRequest = { cellMenu = null },
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("값 복사", color = Paper.ink, fontSize = 13.sp) },
                            onClick = { copyCell(c); cellMenu = null },
                        )
                        if (onEdit != null) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("편집", color = Paper.ink, fontSize = 13.sp) },
                                onClick = { cellMenu = null; onEdit() },
                            )
                        }
                    }
                }
                HorizontalDivider(color = Rule)
            }
        }
        // 본문(2026-11-30): 항목 아래 긴 글. 줄바꿈 그대로, 왼쪽 정렬. 꾹=복사·편집.
        block.body?.takeIf { it.isNotBlank() }?.let { body ->
            val bodyClip = androidx.compose.ui.platform.LocalClipboardManager.current
            var bodyMenu by remember(block.id) { mutableStateOf(false) }
            Spacer(Modifier.height(18.dp))
            Box {
                Text(
                    body,
                    color = ink,
                    fontSize = if (diary) 18.sp else 15.5.sp,
                    lineHeight = if (diary) 30.sp else 26.sp,
                    fontFamily = if (diary) skin.handFamily else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                bodyMenu = true
                            },
                        )
                        .semantics { contentDescription = "본문" },
                )
                androidx.compose.material3.DropdownMenu(expanded = bodyMenu, onDismissRequest = { bodyMenu = false }) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("본문 복사", color = Paper.ink, fontSize = 13.sp) },
                        onClick = {
                            bodyClip.setText(androidx.compose.ui.text.AnnotatedString(body))
                            onToast("본문을 복사했어요")
                            bodyMenu = false
                        },
                    )
                    if (onEdit != null) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("편집", color = Paper.ink, fontSize = 13.sp) },
                            onClick = { bodyMenu = false; onEdit() },
                        )
                    }
                }
            }
        }
        // 하위·링크: 머리글 없이. 링크는 이름마다 한 줄(이름 없으면 비움, 2026-11-23).
        val kids = remember(graph, block.id) { RecordPath.children(graph, block) }
        if (kids.isNotEmpty() || notes.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = ink.copy(alpha = 0.35f), thickness = 0.6.dp)
        }
        // 하위 기록(2026-11-18): 엿보기로 열어도 하위가 있는지 보이게. 같은 기록은 하나로, 12개까지, 넘으면 `전체 보기`(그 기록 안으로).
        if (kids.isNotEmpty()) {
            LinkPills("하위 ${kids.size}개", kids.take(12).map { RecordPath.Note("하위", it.latest) }, onGo, name = true)
            if (kids.size > 12) {
                Text(
                    "전체 보기 ›", color = Paper.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.End).padding(bottom = 8.dp).clip(RoundedCornerShape(6.dp)).clickable { onGo(block.id) }.padding(vertical = 4.dp),
                )
            }
            HorizontalDivider(color = Rule)
        }
        if (notes.isNotEmpty()) {
            // 링크 통일: 이 기록 쪽 이름끼리 묶음. 없으면 빈 이름 한 줄. 꾹=이름·대상 고치기.
            val groups = notes.groupBy { it.key }
            groups.forEach { (key, list) ->
                val linkHold = if (onSaveWire == null) Modifier else Modifier.pointerInput(key, list.map { it.block.id }) {
                    detectTapGestures(onLongPress = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        linkEdit = key to list.map { it.block }
                    })
                }
                Box(linkHold) { LinkPills(key, list, onGo, name = key.isNotBlank()) }
                HorizontalDivider(color = Rule)
            }
        }
    }
    }
    }
}

@Composable
internal fun ToolIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, tint: Color = Sub) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
}

/**
 * 날짜 알약(2026-11-19): 탭=회차 고르기(둘 이상)만. crumbs와 같음.
 * 언제 고치기는 편집·회차 줄 점 꾹. 회차 하나면 흐린 날짜 글자만.
 */
@Composable
private fun DatePill(graph: ConnectionGraph, block: GraphBlock, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val all = remember(graph, block.id) { graph.sameRecords(block).ifEmpty { listOf(block) }.reversed() }
    Box {
        val many = all.size > 1
        Row(
            Modifier
                .then(
                    if (many) Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (open) Paper.accent else Paper.chip)
                        .clickable { open = !open }
                        .padding(start = 11.dp, end = 8.dp, top = 5.dp, bottom = 5.dp)
                    else Modifier.padding(vertical = 5.dp),
                )
                .semantics {
                    contentDescription = if (many) "회차 고르기" else "기록 날짜"
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (many) {
                Text("회차", color = if (open) Paper.accentInk else Sub, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(5.dp))
            }
            Text(RecordDetail.shortDate(block.createdAt), color = if (many) Paper.ink else Sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            if (many) {
                Text(if (open) " ▴" else " ▾", color = Sub, fontSize = 11.5.sp)
            }
        }
        if (open && many) {
            androidx.compose.ui.window.Popup(
                alignment = Alignment.TopEnd,
                offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.roundToPx() }),
                onDismissRequest = { open = false },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
            ) {
                Column(
                    Modifier.width(212.dp)
                        .shadow(14.dp, RoundedCornerShape(14.dp))
                        // 다크에서는 시트와 같은 색이라 한 단 밝은 칸과 가는 테두리로 떠 보이게(2026-11-18).
                        .clip(RoundedCornerShape(14.dp)).background(if (com.arch.sns.core.designsystem.ArchPaper.dark) Paper.chip else Paper.white)
                        .border(1.dp, Paper.border, RoundedCornerShape(14.dp))
                        .padding(vertical = 6.dp),
                ) {
                    Text(
                        "회차 ${all.size}",
                        color = Paper.sub,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 6.dp),
                    )
                    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                        all.forEachIndexed { i, b ->
                            val cur = b.id == block.id
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(12.dp))
                                    .background(if (cur) Paper.accent.copy(alpha = 0.55f) else Color.Transparent)
                                    .clickable { open = false; if (!cur) onPick(b.id) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(RecordDetail.shortDate(b.createdAt), color = Paper.ink, fontSize = 15.sp, fontFamily = SerifFamily, fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal)
                                if (i == 0) Text("  최근", color = Paper.accentInk, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f))
                                if (cur) Text("✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 주소 열기 전에 묻기(2026-11-20). 모양은 [UrlOpenDialog](2026-11-24). */
@Composable
internal fun UrlAskDialog(url: String?, onDismiss: () -> Unit) = UrlOpenDialog(url, onDismiss)

/** URL 호스트 아이콘만(2026-11-20). 이름·도메인 글자는 안 씀. [clickable] false면 표 칸처럼 바깥이 누름을 받는다. */
@Composable
internal fun UrlHostIcon(
    url: String,
    onOpen: (String) -> Unit,
    size: Int = 22,
    clickable: Boolean = true,
    tint: Color = Paper.accentInk,
) {
    val raw = url.trim()
    val host = RecordDetail.urlHost(raw)
    val icon = when (host) {
        RecordDetail.UrlHost.Instagram -> GraphIcons.Instagram
        RecordDetail.UrlHost.YouTube -> GraphIcons.YouTube
        RecordDetail.UrlHost.Other -> GraphIcons.Link
    }
    val label = when (host) {
        RecordDetail.UrlHost.Instagram -> "Instagram"
        RecordDetail.UrlHost.YouTube -> "YouTube"
        RecordDetail.UrlHost.Other -> RecordDetail.domainOf(raw).ifBlank { "링크" }
    }
    Icon(
        icon, contentDescription = label,
        tint = tint,
        modifier = Modifier.size(size.dp).clip(RoundedCornerShape(6.dp))
            .then(if (clickable) Modifier.clickable { onOpen(raw) } else Modifier)
            .semantics { contentDescription = label },
    )
}

/** 항목 칸 하나: 위에 이름(11sp 흐리게), 아래 자료형별 값. URL은 이름 아래 호스트 아이콘. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CellView(
    c: RecordDetail.Cell,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier,
    /** false면 URL·장소 탭을 부모가 받음(상세 복사 줄, 2026-11-24). */
    openInside: Boolean = true,
) {
    val skin = LocalArchSkin.current
    val valueFam = if (skin.handValues || skin.fieldValue == FieldValueSlot.Hand) skin.handFamily else skin.titleFamily
    val ink = Paper.ink
    val rule2 = if (com.arch.sns.core.designsystem.ArchPaper.dark) ink.copy(alpha = 0.55f) else ink
    // URL(2026-11-20 다시): 위에 항목 이름, 아래 주소 대신 호스트 아이콘.
    if (c.kind == "url") {
        Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.End) {
            Text(c.key, color = Sub, fontSize = 11.5.sp, modifier = Modifier.align(Alignment.Start))
            Spacer(Modifier.height(4.dp))
            UrlHostIcon(c.field["value"].toString(), onOpenUrl, clickable = openInside)
        }
        return
    }
    // 오른쪽 정렬(2026-11-20): 이름은 왼쪽 위, 값은 오른쪽 끝(긴 글도 오른쪽 맞춤).
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.End) {
        Text(c.key, color = Sub, fontSize = 11.5.sp, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(4.dp))
        when (c.kind) {
            "score" -> Row(verticalAlignment = Alignment.Bottom) {
                Text(c.text.substringBefore(" /"), color = ink, fontSize = 26.sp, fontFamily = valueFam, fontWeight = FontWeight.Bold)
                Text(" / " + c.text.substringAfter("/ ", "5"), color = Sub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp))
            }
            "items" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ((c.field["value"] as? List<*>).orEmpty()).mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }.forEach { v ->
                    Text(v, color = ink, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.chip).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            "check" -> {
                // 체크(2026-11-16): 글자 없이 상자만. 네면 채운 상자에 ✓, 아니요면 빈 상자.
                val yes = GraphWire.checkOf(c.field["value"])
                Box(
                    Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                        .then(if (yes) Modifier.background(ink) else Modifier.border(1.5.dp, Paper.boxLine, RoundedCornerShape(6.dp)))
                        .semantics { contentDescription = if (yes) "네" else "아니요" },
                    contentAlignment = Alignment.Center,
                ) { if (yes) Text("✓", color = Paper.onInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            "place" -> {
                val v = c.field["value"] as? Map<*, *>
                val area = ((v?.get("area") as? String) ?: (v?.get("address") as? String))?.takeIf { it.isNotBlank() }
                val url = mapUrlOf(listOf(c.field))
                val placeMod = if (openInside && url != null) {
                    Modifier.clip(RoundedCornerShape(6.dp)).clickable { onOpenUrl(url) }
                } else Modifier
                Column(placeMod, horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(GraphIcons.Locate, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(c.text, color = ink, fontSize = 15.sp, fontFamily = valueFam, fontWeight = FontWeight.SemiBold)
                    }
                    if (area != null) Text(area, color = Sub, fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            // 테이블 폐기(2026-11-18): 예전 값은 글자처럼(valueText).
            "table", "text" -> {
                val body = if (c.kind == "table") GraphWire.valueText(c.field) else c.text
                if (c.wide || c.kind == "table") {
                    // 인용 줄은 오른쪽 끝으로(글 오른쪽 맞춤).
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Text(body, color = ink, fontSize = 15.sp, lineHeight = 23.sp, fontFamily = valueFam, fontStyle = FontStyle.Italic, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.width(2.dp).fillMaxHeight().background(rule2))
                    }
                } else {
                    Text(body, color = ink, fontSize = 15.sp, fontFamily = valueFam, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            else -> Text(c.text, color = ink, fontSize = 17.sp, fontFamily = valueFam, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

/** 상세 링크 한 줄: 왼쪽 이름(없으면 빈 칸), 오른쪽에 기록 pill. 누르면 그 기록으로. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LinkPills(label: String, list: List<RecordPath.Note>, onGo: (String) -> Unit, name: Boolean = false) {
    val dark = com.arch.sns.core.designsystem.ArchPaper.dark
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Text(
            label, color = if (name) Paper.ink else Sub, fontSize = if (name) 12.sp else 11.sp,
            fontWeight = if (name) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(84.dp).padding(top = 6.dp, end = 8.dp),
        )
        // 오른쪽 정렬(2026-11-20): 항목 값과 같게 기록 pill이 오른쪽 끝에 맞는다.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { n ->
                val kc = GraphColors.keyword(n.block.keyword)
                val src = remember { MutableInteractionSource() }
                Row(
                    Modifier.pressScale(src).clip(RoundedCornerShape(999.dp)).background(kc.copy(alpha = if (dark) 0.14f else 0.16f))
                        // 다크에서는 밝은 분류 색 테두리가 튀어 낮춘다(2026-11-18).
                        .border(1.dp, kc.copy(alpha = if (dark) 0.32f else 0.45f), RoundedCornerShape(999.dp))
                        .pressClick(src) { onGo(n.block.id) }
                        .padding(start = 9.dp, end = 11.dp, top = 5.dp, bottom = 5.dp)
                        .semantics { contentDescription = "${n.block.title} 기록으로" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(kc))
                    Spacer(Modifier.width(6.dp))
                    Text(n.block.title, color = Paper.ink, fontSize = 13.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
                }
            }
        }
    }
}

/** 이전·다음 아카이브 한 쪽(한 줄): `‹ 003 광장시장 빈대떡` / `토속촌 삼계탕 005 ›`. 누르면 시트가 그 기록으로. */
@Composable
private fun FlipLink(arrow: String, n: ArchiveNo.Neighbor, start: Boolean, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        Modifier.pressScale(src).widthIn(max = 168.dp).clip(RoundedCornerShape(12.dp)).pressClick(src, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .semantics { contentDescription = (if (start) "이전 아카이브 " else "다음 아카이브 ") + n.block.title },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (start) Text("$arrow ", color = Sub, fontSize = 13.sp)
        if (start) Text(n.no.text + " ", color = Sub, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
        Text(n.block.title, color = Sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (!start) Text(" " + n.no.text, color = Sub, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
        if (!start) Text(" $arrow", color = Sub, fontSize = 13.sp)
    }
}

/** 한 줄로 그리는 항목(2026-11-18): 숫자·통화·점수·백분율·날짜·체크·URL·짧은 글(16자까지). 리스트·장소·긴 글·예전 테이블은 이름 아래. */
private fun inlineCell(c: RecordDetail.Cell): Boolean = when (c.kind) {
    // 리스트도 사양표 줄로(2026-11-19): 이름 왼쪽, 칩은 오른쪽 정렬(넘치면 줄바꿈).
    "place", "table" -> false
    "text" -> c.text.length <= 16
    else -> true
}

/**
 * 사양표 한 줄(2026-11-18): 왼쪽 항목 이름(흐리게), 오른쪽 값(오른쪽 정렬). 숫자끼리 오른쪽 끝이 맞는다.
 * 체크는 오른쪽 끝 상자(22dp), 점수는 `4 / 5`, URL은 이름 왼쪽, 오른쪽 호스트 아이콘(누르면 열기, 2026-11-20 다시).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineCell(c: RecordDetail.Cell, onOpenUrl: (String) -> Unit, openInside: Boolean = true) {
    val skin = LocalArchSkin.current
    val valueFam = if (skin.handValues || skin.fieldValue == FieldValueSlot.Hand) skin.handFamily else skin.titleFamily
    val ink = Paper.ink
    if (c.kind == "url") {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(c.key, color = Sub, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
            UrlHostIcon(c.field["value"].toString(), onOpenUrl, clickable = openInside)
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(c.key, color = Sub, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
        when (c.kind) {
            "check" -> {
                val yes = GraphWire.checkOf(c.field["value"])
                // 이름과 한 줄일 때 상자가 위로 떠 보여 위에 4dp를 줘 아래로 내린다(2026-11-24, 글자 중심과 맞춤).
                Box(
                    Modifier.padding(top = 4.dp).size(22.dp).clip(RoundedCornerShape(6.dp))
                        .then(if (yes) Modifier.background(ink) else Modifier.border(1.5.dp, Paper.boxLine, RoundedCornerShape(6.dp)))
                        .semantics { contentDescription = if (yes) "네" else "아니요" },
                    contentAlignment = Alignment.Center,
                ) { if (yes) Text("✓", color = Paper.onInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            "score" -> Row(verticalAlignment = Alignment.Bottom) {
                Text(c.text.substringBefore(" /"), color = ink, fontSize = 17.sp, fontFamily = valueFam, fontWeight = FontWeight.Bold)
                Text(" / " + c.text.substringAfter("/ ", "5"), color = Sub, fontSize = 11.5.sp, modifier = Modifier.padding(bottom = 2.dp))
            }
            // 선택 칸(2026-11-19): 옵션 색 칩, 오른쪽 정렬.
            "choice", "choices" -> Box(Modifier.widthIn(max = 240.dp)) {
                ChoiceValueChips(c.field, com.arch.sns.core.domain.graph.ScopeFields.picked(c.field), end = true)
            }
            "items" -> FlowRow(
                Modifier.widthIn(max = 240.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ((c.field["value"] as? List<*>).orEmpty()).mapNotNull { it?.toString()?.takeIf { v -> v.isNotBlank() } }.forEach { v ->
                    Text(v, color = ink, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.chip).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            else -> Text(
                c.text, color = ink, fontSize = 15.sp, fontFamily = valueFam, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.widthIn(max = 240.dp),
            )
        }
    }
}

/** 상세 링크 저장: [oldKey] 칸을 빼고 [newKey]로 대상을 씀. 이름 비우면 첫 대상 분류를 씀. 대상 없으면 칸만 뺌. */
internal fun applyDetailLinks(
    block: GraphBlock,
    oldKey: String,
    newKey: String,
    targets: List<GraphBlock>,
): List<Map<String, Any?>> {
    var wire = block.wire
    if (oldKey.isNotBlank()) {
        wire = wire.filterNot { it["key"] == oldKey && GraphWire.kindOf(it) == "block" }
    }
    if (targets.isEmpty()) return wire
    val key = newKey.trim().ifEmpty { targets.first().keyword.trim() }.ifEmpty { return wire }
    val field = RecordTable.linkField(key, targets) ?: return wire
    // 같은 이름 칸이 있으면 덮어씀.
    wire = wire.filterNot { it["key"] == key && GraphWire.kindOf(it) == "block" }
    return wire + field
}

/**
 * 상세 링크 고치기(2026-11-23): 이름(없으면 비움→저장 시 분류) · 대상 칩 · 찾기.
 * 상대만 걸어 둔 줄도 여기서 이름을 붙이면 이 기록에 칸이 생김.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailLinkDialog(
    @Suppress("UNUSED_PARAMETER") graph: ConnectionGraph,
    block: GraphBlock,
    oldKey: String,
    initialTargets: List<GraphBlock>,
    search: (String) -> List<GraphBlock>,
    onDismiss: () -> Unit,
    onSave: (String, List<GraphBlock>) -> Unit,
) {
    var name by remember(oldKey) { mutableStateOf(oldKey) }
    val picked = remember(initialTargets) { mutableStateListOf<GraphBlock>().apply { addAll(initialTargets) } }
    var q by remember { mutableStateOf("") }
    val found = remember(q, picked.toList()) { search(q).filter { f -> f.id != block.id } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper.white,
        title = { Text("링크", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("이름", color = Sub, fontSize = 11.5.sp)
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    singleLine = true,
                    textStyle = TextStyle(color = Paper.ink, fontSize = 14.sp),
                    cursorBrush = SolidColor(Paper.ink),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Paper.chip)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .semantics { contentDescription = "링크 이름" },
                    decorationBox = { inner ->
                        Box {
                            if (name.isEmpty()) Text("없으면 비워 두어요", color = Paper.sub, fontSize = 13.sp)
                            inner()
                        }
                    },
                )
                if (picked.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        picked.toList().forEach { t ->
                            LinkChip(t.title, GraphColors.keyword(t.keyword)) { picked.remove(t) }
                        }
                    }
                }
                BasicTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Paper.ink, fontSize = 13.sp),
                    cursorBrush = SolidColor(Paper.ink),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Paper.chip)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .semantics { contentDescription = "기록 찾기" },
                    decorationBox = { inner ->
                        Box {
                            if (q.isEmpty()) Text("기록 찾기", color = Paper.sub, fontSize = 13.sp)
                            inner()
                        }
                    },
                )
                Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    found.forEach { f ->
                        val on = picked.any { it.id == f.id }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) Paper.accent.copy(alpha = 0.6f) else Color.Transparent)
                                .clickable {
                                    if (on) picked.removeAll { it.id == f.id }
                                    else if (picked.size < 10) picked += f
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(f.keyword)))
                            Spacer(Modifier.width(8.dp))
                            Text(f.title, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("@${f.keyword}", color = Paper.sub, fontSize = 11.5.sp, maxLines = 1)
                            if (on) Text("  ✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onSave(name, picked.toList()) }) {
                Text("저장", color = Paper.accentInk, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("취소", color = Paper.sub) }
        },
    )
}
