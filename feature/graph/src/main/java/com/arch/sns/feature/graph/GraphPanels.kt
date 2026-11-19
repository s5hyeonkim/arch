package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import java.time.Instant
import java.time.ZoneId

/** 시트·카드·편집 판 색. [ArchPaper]가 라이트/다크를 맞춘다(2026-11-18). */
internal object Paper {
    val bg get() = com.arch.sns.core.designsystem.ArchPaper.bg
    val white get() = com.arch.sns.core.designsystem.ArchPaper.white
    val ink get() = com.arch.sns.core.designsystem.ArchPaper.ink
    val sub get() = com.arch.sns.core.designsystem.ArchPaper.sub
    val line get() = com.arch.sns.core.designsystem.ArchPaper.line
    val chip get() = com.arch.sns.core.designsystem.ArchPaper.chip
    val accent get() = com.arch.sns.core.designsystem.ArchPaper.accent
    val accentInk get() = com.arch.sns.core.designsystem.ArchPaper.accentInk
    val error get() = com.arch.sns.core.designsystem.ArchPaper.error
    val parentTag get() = com.arch.sns.core.designsystem.ArchPaper.parentTag
    val parentInk get() = com.arch.sns.core.designsystem.ArchPaper.parentInk
    /** 더 흐린 글자. 진한 흐림은 [sub]. */
    val faint get() = com.arch.sns.core.designsystem.ArchPaper.faint
    /** 빈 체크 상자 테두리. */
    val boxLine get() = com.arch.sns.core.designsystem.ArchPaper.boxLine
    val border get() = com.arch.sns.core.designsystem.ArchPaper.border
    val accentSoft get() = com.arch.sns.core.designsystem.ArchPaper.accentSoft
    val dangerSoft get() = com.arch.sns.core.designsystem.ArchPaper.dangerSoft
    val onInk get() = com.arch.sns.core.designsystem.ArchPaper.onInk
    val onKeyword get() = com.arch.sns.core.designsystem.ArchPaper.onKeyword
}

/** 상태·위험 색(2026-11-18, 화면마다 따로 있던 값을 한 곳으로). */
internal object StatusColors {
    // 브랜드 결(2026-11-18): 예정은 별자리 큰 별 금빛(43°)과 구별되는 호박색(36°), 완료는 강조색 하늘색, 위험 빨강은 차분하게.
    val planned = Color(0xFFD99A3E)
    /** 종이 위 `예정` 글자(다크는 호박색 그대로). */
    val plannedInk get() = if (com.arch.sns.core.designsystem.ArchPaper.dark) planned else Color(0xFF855714)
    val held = Color(0xFFE57373)
    /** 종이 위 `보류` 글자(다크는 밝은 빨강 그대로). */
    val heldInk get() = if (com.arch.sns.core.designsystem.ArchPaper.dark) held else Color(0xFF9A3B3B)
    /** 종이 위 상태 칩 바탕(옅게). */
    fun soft(c: Color) = c.copy(alpha = if (com.arch.sns.core.designsystem.ArchPaper.dark) 0.18f else 0.14f)
    val done = com.arch.sns.core.designsystem.ArchColors.accentGlow
    /** 밤하늘·검은 바탕 위 위험(삭제, 실패). 흰 바탕은 [Paper.error]. */
    val dangerOnDark = com.arch.sns.core.designsystem.ArchPaperDark.error
}

internal fun no(b: GraphBlock) = b.archiveNo?.let { "ARCHIVE - No.%03d".format(it) } ?: "새 기록"

@Composable
internal fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit, filled: Boolean = false, size: Int = 32) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (filled) Paper.accent else Paper.chip)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) Paper.accentInk else Paper.ink, modifier = Modifier.size(16.dp))
    }
}

/** 배경 없는 작은 아이콘 버튼(2026-11-15). 누르는 영역은 40dp. */
@Composable
internal fun PlainIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(19.dp)) }
}

/** 원자 꾹 세로 메뉴 점(2026-11-18). */
@Composable
internal fun AtomMenuDot(icon: ImageVector, label: String, bg: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, Paper.line, CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp)) }
}

/** 원자 보기 나가기(2026-11-15): 나가는 화살표 아이콘만(글자 없음), 하늘색 모깎기 네모로 다른 아이콘과 구분. 카드 왼쪽 맨 앞. */
@Composable
internal fun ExitButton(onClick: () -> Unit) {
    // 완전한 원 대신 모서리를 깎은 네모(2026-11-15): 다른 둥근 버튼과 구분된다.
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Paper.accent).clickable(onClick = onClick)
            .semantics { contentDescription = "나가기" },
        contentAlignment = Alignment.Center,
    ) { Icon(GraphIcons.Exit, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(16.dp)) }
}

/** 원자 보기 위 카드: 도구 줄(← · 위치 보기 · ×), 경로(조부모 › 부모 ›), 키워드·번호·글, 타이틀. 누르면 상세, 꾹이면 메뉴(2026-11-18). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun AtomCard(
    block: GraphBlock,
    path: List<GraphBlock>,
    author: String,
    canBack: Boolean,
    editing: Boolean,
    onBack: () -> Unit,
    onLocate: () -> Unit,
    /** 지울 권한이 없으면 null(공유 묶음의 남의 기록, 2026-11-13). 꾹 메뉴로 옮김(2026-11-18). */
    onDelete: (() -> Unit)?,
    onClose: () -> Unit,
    onOpen: (String) -> Unit,
    onSheet: () -> Unit,
    modifier: Modifier = Modifier,
    /** 종류 점을 눌러 색 바꾸기(2026-11-10). */
    onKeywordColor: (Int) -> Unit = {},
    onLongPress: (() -> Unit)? = null,
) {
    Column(
        modifier
            .shadow(12.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(Paper.bg)
            .combinedClickable(
                enabled = !editing && !block.id.isEmpty(),
                onClick = onSheet,
                onLongClick = onLongPress,
            )
            .semantics { contentDescription = "기록 시트 열기" }
            .padding(bottom = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // 나가기는 왼쪽 맨 앞, 하늘색 원(2026-11-15). 이전 기록 ←은 그 옆.
            ExitButton(onClose)
            if (canBack && !editing) RoundIcon(GraphIcons.Back, "이전 기록", onBack)
            Spacer(Modifier.weight(1f))
            if (!editing) {
                // 위치만 카드에 두고, 삭제·공유·내려받기는 꾹 메뉴(2026-11-18).
                PlainIcon(GraphIcons.Locate, "위치 보기", onLocate)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
        Column(Modifier.padding(horizontal = 12.dp).padding(top = 10.dp)) {
            if (path.isNotEmpty()) {
                Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    path.forEach { p ->
                        Text(p.title, color = Paper.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp).clickable(enabled = !editing) { onOpen(p.id) })
                        Text("  ›  ", color = Paper.faint, fontSize = 12.sp)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                KeywordDot(block.keyword, enabled = !editing, onPick = onKeywordColor)
                Text(block.keyword.ifBlank { "분류" }, color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("  ${no(block)}", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("글 $author", color = Paper.sub, fontSize = 12.sp)
            }
            Text(
                block.title.ifBlank { "새 기록" },
                color = Paper.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = SerifFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** EditorContent가 GraphViewModel 타입에 묶이지 않도록 넘기는 동작. */
internal data class EditActions(
    val discard: () -> Unit,
    val save: () -> Unit,
    val cancelSame: () -> Unit,
    val saveSame: (all: Boolean) -> Unit,
    val askTime: (String) -> Unit,
    val setPlanStatus: (com.arch.sns.core.domain.graph.PlanStatus) -> Unit,
    val setSubtitle: (String) -> Unit,
    val form: RecordForm,
)

/**
 * 기록 편집(2026-11-10): 새 기록 화면과 같은 양식 카드를 채워서 쓴다. 종류는 고정.
 * 머리: 왼쪽 "취소"(저장 안 하고 닫기), 가운데 "기록 편집", 오른쪽 "저장".
 */
@Composable
internal fun EditorContent(
    draft: EditDraft,
    graph: ConnectionGraph,
    actions: EditActions,
) {
    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp)) {
            Text(
                "취소",
                color = Paper.sub,
                fontSize = 15.sp,
                modifier = Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(8.dp)).clickable(onClick = actions.discard).padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Text("기록 편집", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
            Pill(
                // 주요 버튼(2026-11-18): 진한 하늘색 바탕에 흰 글자.
                if (draft.saving) "저장 중" else "저장", Paper.accentInk, Paper.white, { if (!draft.saving) actions.save() },
                Modifier.align(Alignment.CenterEnd), enabled = draft.title.isNotBlank(),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
        // 이름이나 상위를 바꿨는데 같은 기록이 더 있으면 한 번만 묻는다(2026-11-16).
        draft.sameAsk?.let { n ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = actions.cancelSame,
                title = { Text("다른 시간대의 같은 기록들도 한번에 바꿀까요?", fontSize = 16.sp) },
                text = { Text("같은 기록이 ${n}개 있어요. 아니오를 고르면 이 기록만 바뀌고 같은 기록에서 빠져요.", fontSize = 13.sp, lineHeight = 19.sp) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { actions.saveSame(true) }) { Text("예") } },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { actions.saveSame(false) }) { Text("아니오") } },
            )
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            // 언제·상태(2026-11-16): 고치는 일은 편집에 모은다. 새 기록도 상태를 고른다.
            val saved = graph.byId[draft.blockId]
            if (!draft.isNew && saved != null) {
                val at = java.time.Instant.ofEpochMilli(saved.createdAt).atZone(java.time.ZoneId.systemDefault())
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(Paper.white)
                        .border(1.dp, Paper.line, RoundedCornerShape(12.dp))
                        .clickable { actions.askTime(draft.blockId) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(GraphIcons.Calendar, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("언제", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("%02d.%02d.%02d %02d:%02d".format(at.year % 100, at.monthValue, at.dayOfMonth, at.hour, at.minute), color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("  ›", color = Paper.sub, fontSize = 14.sp)
                }
            }
            PlanStatusRow(draft.planStatus, draft.subtitle, actions.setPlanStatus, actions.setSubtitle)
            RecordFormCard(
                RecordFormState(
                    graph, draft, keywordLocked = true, keywordEditable = true,
                    keywordColorIndex = com.arch.sns.core.domain.graph.KeywordColors.indexOf(draft.keyword, GraphColors.assigned),
                    showColor = draft.colorOpen,
                    askRetypeKind = draft.askRetypeKind,
                ),
                actions.form,
            )
        }
    }
}

@Composable
internal fun Pill(text: String, bg: Color, fg: Color, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // 주요 버튼(진한 하늘색 바탕)은 글자를 조금 굵게(2026-11-18). 누르면 살짝 작아짐.
    val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        modifier.pressScale(src).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.clip(RoundedCornerShape(12.dp)).background(bg).pressClick(src, enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = 13.sp, fontWeight = if (bg == Paper.accentInk) FontWeight.SemiBold else FontWeight.Medium) }
}

/** 빈 상태: 문구와 블록 만들기 버튼만. */
@Composable
internal fun EmptyState(onCreate: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("첫 기록을 만들어 보세요", color = GraphColors.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
        Text(
            "기록은 무엇에 대해 남긴 한 번의 메모예요. 기록끼리 상위나 링크로 이으면 여기에 기록 모음이 생겨요.",
            color = GraphColors.muted,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp),
        )
        Box(
            Modifier.padding(top = 6.dp).clip(RoundedCornerShape(999.dp)).background(Paper.bg).clickable(onClick = onCreate).padding(horizontal = 18.dp, vertical = 10.dp),
        ) { Text("기록 만들기", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
internal fun StatsIconButton(onClick: () -> Unit, onDark: Boolean = false) {
    Box(
        Modifier.size(30.dp).clip(CircleShape)
            .background(if (onDark) Paper.bg.copy(alpha = 0.95f) else Paper.accentSoft)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "통계" },
        contentAlignment = Alignment.Center,
    ) { Icon(GraphIcons.Chart, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(17.dp)) }
}

/** 같은 기록 회차 줄(원자 보기 아래). 처음·마지막·지금만 날짜. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun RecordLine(
    records: List<GraphBlock>,
    current: String,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 점을 꾹 누르면 그 기록의 시간 바꾸기(2026-11-11). */
    onEditTime: (String) -> Unit = {},
    /** 머리 오른쪽 "통계 ›"(2026-11-11). */
    onStats: (() -> Unit)? = null,
) {
    val i = records.indexOfFirst { it.id == current }.coerceAtLeast(0)
    // 시간대 6개(2026-11-15): 지금 기록은 넷째 자리(앞 3 · 뒤 2), 끝이면 끝에 붙여서. 날짜는 짧게 한 줄.
    val start = (i - 3).coerceIn(0, (records.size - 6).coerceAtLeast(0))
    val shown = records.drop(start).take(6)
    val col = GraphColors.keyword(records.firstOrNull()?.keyword.orEmpty())
    val n = shown.size
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("총 ${records.size}개", color = GraphColors.label.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            // "총 N개"와 통계 버튼을 한 줄 양 끝에(2026-11-15): 글자는 첫 점, 버튼은 마지막 점 위
            if (onStats != null) StatsIconButton(onStats, onDark = true)
        }
        // 통계 버튼과 점 줄 사이(2026-11-15)
        Spacer(Modifier.height(8.dp))
        // 점마다 날짜 YYYY.MM.DD(넷보다 많으면 두 줄로 번갈아), 지금 보는 기록은 동그라미 두 개(2026-11-10).
        androidx.compose.ui.layout.Layout(
            content = {
                shown.forEach { b ->
                    val cur = b.id == current
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).combinedClickable(
                            onClickLabel = "이 기록 보기",
                            onLongClickLabel = "언제 바꾸기",
                            onLongClick = { onEditTime(b.id) },
                            onClick = { if (!cur) onOpen(b.id) },
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.Canvas(Modifier.size(28.dp)) {
                            val c = center
                            drawCircle(if (cur) col else col.copy(alpha = 0.6f), (if (cur) 5f else 4f) * density, c)
                            if (cur) {
                                drawCircle(Color.White, 8.5f * density, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.3f * density))
                                drawCircle(Color.White.copy(alpha = 0.55f), 12.5f * density, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.3f * density))
                            }
                        }
                    }
                }
                shown.forEach { b ->
                    val cur = b.id == current
                    Text(
                        fullDate(b.createdAt).drop(2),
                        color = if (cur) GraphColors.label else GraphColors.muted,
                        fontSize = 10.sp,
                        fontWeight = if (cur) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).drawBehind {
                val y = 14.dp.toPx()
                drawLine(col.copy(alpha = 0.45f), androidx.compose.ui.geometry.Offset(14.dp.toPx(), y), androidx.compose.ui.geometry.Offset(size.width - 14.dp.toPx(), y), 1.dp.toPx())
            },
        ) { ms, c ->
            val w = c.maxWidth
            val loose = androidx.compose.ui.unit.Constraints()
            val dots = ms.take(n).map { it.measure(loose) }
            val labels = ms.drop(n).map { it.measure(loose) }
            val pad = 14.dp.roundToPx()
            fun x(k: Int) = if (n == 1) w / 2 else pad + (w - 2 * pad) * k / (n - 1)
            val dotH = 28.dp.roundToPx()
            val row = labels.maxOfOrNull { it.height } ?: 0
            val twoRows = false // 2026-11-15: 6개 + 짧은 날짜(YY.MM.DD)라 한 줄
            val h = dotH + row * (if (twoRows) 2 else 1) + 2.dp.roundToPx()
            layout(w, h) {
                dots.forEachIndexed { k, p -> p.place(x(k) - p.width / 2, 0) }
                labels.forEachIndexed { k, p ->
                    val lx = (x(k) - p.width / 2).coerceIn(0, (w - p.width).coerceAtLeast(0))
                    p.place(lx, dotH + (if (twoRows && k % 2 == 1) row else 0))
                }
            }
        }
    }
}

/** 같은 기록의 날짜: YYYY.MM.DD(2026-11-10). */
internal fun fullDate(millis: Long): String {
    if (millis <= 0L) return ""
    val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    return "%04d.%02d.%02d".format(d.year, d.monthValue, d.dayOfMonth)
}

