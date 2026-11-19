package com.arch.sns.feature.graph

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.PlanWhen
import com.arch.sns.core.domain.rules.Values
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 언제 고르기 창(2026-11-17 다시: 달력). 회차 줄 점을 꾹, 타임라인 시각을 누르면 뜬다.
 * 위에서부터: 기록 카드 · 달력(달 넘기기, 고른 날 하늘색 원, 오늘 테두리, 고를 수 없는 날 흐리게) · 시간(HH:MM, `:` 자동,
 * 앞뒤 버튼으로 30분씩) · 설명 · 취소/저장. 제목 글은 두지 않는다.
 */
@Composable
internal fun RecordTimeDialog(block: GraphBlock, graph: ConnectionGraph, onCancel: () -> Unit, onSave: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(block.createdAt.takeIf { it > 0 } ?: System.currentTimeMillis()).atZone(zone)
    var day by remember(block.id) { mutableStateOf(start.toLocalDate()) }
    var month by remember(block.id) { mutableStateOf(java.time.YearMonth.from(start)) }
    var time by remember(block.id) { mutableStateOf("%02d:%02d".format(start.hour, start.minute)) }
    val parsedTime = parseTime(time)
    val now = System.currentTimeMillis()
    val today = LocalDate.now(zone)
    val minDay = Instant.ofEpochMilli(PlanWhen.MIN_MS).atZone(zone).toLocalDate()
    val maxDay = Instant.ofEpochMilli(now + PlanWhen.MAX_AHEAD_MS).atZone(zone).toLocalDate()
    val at = parsedTime?.let { day.atTime(it).atZone(zone).toInstant().toEpochMilli() }
    val error = when {
        parsedTime == null -> "시간을 14:30처럼 적어 주세요"
        at!! < PlanWhen.MIN_MS -> "2000년 1월 1일부터 고를 수 있어요"
        at > now + PlanWhen.MAX_AHEAD_MS -> "1년 뒤까지만 고를 수 있어요"
        else -> null
    }
    val count = graph.sameRecords(block).size

    Dialog(onDismissRequest = onCancel) {
        // 반응형(2026-11-17): 넓은 화면은 폭 420dp까지, 낮은 화면(가로 폰)은 창 안에서 밀기.
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 바꿀 기록
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Paper.border, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape).background(GraphColors.keyword(block.keyword)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("@${block.keyword}", color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(block.title, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        listOfNotNull(com.arch.sns.core.domain.graph.ArchiveNo.label(graph, block) ?: no(block), "같은 기록 ${count}개".takeIf { count > 1 }).joinToString("   "),
                        color = Paper.sub,
                        fontSize = 11.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            // 달력
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Paper.border, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    MonthArrow("‹", "이전 달", enabled = month > java.time.YearMonth.from(minDay)) { month = month.minusMonths(1) }
                    Text(
                        "${month.year}년 ${month.monthValue}월",
                        color = Paper.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    MonthArrow("›", "다음 달", enabled = month < java.time.YearMonth.from(maxDay)) { month = month.plusMonths(1) }
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, w ->
                        Text(
                            w, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                            color = when (i) { 0 -> StatusColors.heldInk; 6 -> Paper.accentInk; else -> Paper.sub },
                        )
                    }
                }
                // 일요일 시작. 앞뒤 빈칸.
                val first = month.atDay(1)
                val lead = first.dayOfWeek.value % 7
                val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        (0 until 7).forEach { i ->
                            val d = week.getOrNull(i)
                            Box(Modifier.weight(1f).height(40.dp), contentAlignment = Alignment.Center) {
                                if (d != null) {
                                    val ok = d in minDay..maxDay
                                    val picked = d == day
                                    Box(
                                        // 좁은 화면(Cover)에서 칸이 36dp보다 좁으면 원도 줄인다(타원이 되지 않게).
                                        Modifier.sizeIn(maxWidth = 36.dp, maxHeight = 36.dp).aspectRatio(1f).clip(CircleShape)
                                            .then(if (picked) Modifier.background(Paper.accent) else Modifier)
                                            .then(if (d == today && !picked) Modifier.border(1.dp, Paper.accentInk.copy(alpha = 0.5f), CircleShape) else Modifier)
                                            .clickable(enabled = ok) { day = d }
                                            .described("${d.monthValue}월 ${d.dayOfMonth}일"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "${d.dayOfMonth}",
                                            fontSize = 14.sp,
                                            fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                            color = when {
                                                !ok -> Paper.sub.copy(alpha = 0.35f)
                                                picked -> Paper.accentInk
                                                i == 0 -> StatusColors.heldInk
                                                else -> Paper.ink
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(Paper.line))
                // 시간: 적거나 앞뒤 버튼으로 30분씩.
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("시간", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                    MonthArrow("−", "30분 앞으로", enabled = parsedTime != null) {
                        parsedTime?.minusMinutes(30)?.let { time = "%02d:%02d".format(it.hour, it.minute) }
                    }
                    TypingField(time, "14:30", ::typingTime, { time = it }, Modifier.weight(1f).padding(horizontal = 8.dp))
                    MonthArrow("+", "30분 뒤로", enabled = parsedTime != null) {
                        parsedTime?.plusMinutes(30)?.let { time = "%02d:%02d".format(it.hour, it.minute) }
                    }
                }
            }
            Text(
                error ?: "${day.year}년 ${day.monthValue}월 ${day.dayOfMonth}일 ${time}  회차 줄 순서와 통계가 이 시간으로 바뀌어요",
                color = if (error != null) Paper.error else Paper.sub,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp, bottom = 12.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeButton("취소", Paper.chip, Paper.ink, Modifier.weight(1f), true, onCancel)
                TimeButton("저장", Paper.accentInk, Paper.white, Modifier.weight(1f), error == null) { at?.let(onSave) }
            }
        }
    }
}

/** 달 넘기기·시간 앞뒤 둥근 버튼. */
@Composable
private fun MonthArrow(text: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(if (enabled) Paper.accentSoft else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .described(label),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) Paper.accentInk else Paper.sub.copy(alpha = 0.4f), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}

private fun Modifier.described(label: String): Modifier =
    this.then(Modifier.semantics { contentDescription = label })

@Composable
private fun TimeRow(label: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(48.dp))
        content()
    }
}

/** 숫자 칸: 치는 동안 [format]으로 `/`·`:`를 넣고 커서는 늘 끝에. */
@Composable
private fun TypingField(value: String, hint: String, format: (String, Boolean) -> String, onChange: (String) -> Unit, modifier: Modifier) {
    val shown = TextFieldValue(value, TextRange(value.length))
    BasicTextField(
        value = shown,
        onValueChange = { next ->
            val typed = format(next.text, next.text.length > value.length)
            if (typed != value) onChange(typed)
        },
        singleLine = true,
        textStyle = TextStyle(fontSize = 17.sp, color = Paper.ink, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(Paper.ink),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.padding(vertical = 8.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(hint, color = Paper.faint, fontSize = 15.sp)
                inner()
            }
        },
    )
}

@Composable
private fun TimeButton(text: String, bg: Color, fg: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (enabled) bg else bg.copy(alpha = 0.5f)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) fg else fg.copy(alpha = 0.5f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}

/** `1430` → `14:30`. 숫자만 받고 두 자리 뒤에 `:`를 넣는다(지울 때는 넣지 않음). */
internal fun typingTime(raw: String, adding: Boolean): String {
    val digits = raw.filter { it.isDigit() }.take(4)
    return when {
        digits.length > 2 -> digits.substring(0, 2) + ":" + digits.substring(2)
        digits.length == 2 && adding -> "$digits:"
        else -> digits
    }
}

/** `14:30` → 14시 30분. 0~23시, 0~59분. */
internal fun parseTime(text: String): LocalTime? {
    val m = Regex("^(\\d{1,2}):(\\d{2})$").find(text.trim()) ?: return null
    val h = m.groupValues[1].toInt()
    val min = m.groupValues[2].toInt()
    return if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
}
