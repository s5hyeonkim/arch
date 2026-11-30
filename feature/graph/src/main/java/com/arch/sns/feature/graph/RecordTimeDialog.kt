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
import androidx.compose.foundation.layout.fillMaxHeight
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
 * 기간 고르기 창(2026-11-30 다시, 예전 `언제`). 편집·새 기록의 `기간` 줄, 회차 줄 점 꾹, 타임라인 시각을 누르면 뜬다.
 * 앱의 흰 창(모서리 20, 안쪽 18)과 같은 결: 머리 `기간` + 오른쪽 `지금` 칩, 기록 한 줄, 고른 기간 글(명조),
 * 달력(날 하나 = 한때, 다른 날을 한 번 더 = 기간, 사이는 옅은 하늘 띠, 시작·끝은 하늘색 원), 시각(시작, 기간이면 끝), 취소·저장.
 * [onSave]는 (시작, 끝). 끝이 null이면 한때.
 */
@Composable
internal fun RecordTimeDialog(
    block: GraphBlock,
    graph: ConnectionGraph,
    onCancel: () -> Unit,
    onSave: (Long, Long?) -> Unit,
    /** 새 기록이면 처음 값이 `지금`. */
    startAt: Long? = null,
    endAt: Long? = block.endAt,
) {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val first = Instant.ofEpochMilli(startAt ?: block.createdAt.takeIf { it > 0 } ?: now).atZone(zone)
    val firstEnd = endAt?.let { Instant.ofEpochMilli(it).atZone(zone) }
    var day by remember(block.id) { mutableStateOf(first.toLocalDate()) }
    var endDay by remember(block.id) { mutableStateOf(firstEnd?.toLocalDate()?.takeIf { it > first.toLocalDate() }) }
    var sameDayEnd by remember(block.id) { mutableStateOf(firstEnd != null && firstEnd.toLocalDate() == first.toLocalDate()) }
    var month by remember(block.id) { mutableStateOf(java.time.YearMonth.from(first)) }
    var time by remember(block.id) { mutableStateOf("%02d:%02d".format(first.hour, first.minute)) }
    var endTime by remember(block.id) { mutableStateOf(firstEnd?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "%02d:%02d".format(first.hour, first.minute)) }
    val ranged = endDay != null || sameDayEnd
    val today = LocalDate.now(zone)
    val minDay = Instant.ofEpochMilli(PlanWhen.MIN_MS).atZone(zone).toLocalDate()
    val maxDay = Instant.ofEpochMilli(now + PlanWhen.MAX_AHEAD_MS).atZone(zone).toLocalDate()
    val pt = parseTime(time)
    val pe = parseTime(endTime)
    val at = pt?.let { day.atTime(it).atZone(zone).toInstant().toEpochMilli() }
    val end = if (!ranged) null else pe?.let { (endDay ?: day).atTime(it).atZone(zone).toInstant().toEpochMilli() }
    val error = when {
        pt == null -> "시각을 14:30처럼 적어 주세요"
        ranged && pe == null -> "끝 시각을 14:30처럼 적어 주세요"
        at!! < PlanWhen.MIN_MS -> "2000년 1월 1일부터 고를 수 있어요"
        at > now + PlanWhen.MAX_AHEAD_MS -> "1년 뒤까지만 고를 수 있어요"
        end != null && end < at -> "끝이 시작보다 앞서요"
        else -> null
    }
    fun pick(d: LocalDate) {
        val e = endDay
        when {
            e != null -> { day = d; endDay = null; sameDayEnd = false } // 기간이 있으면 새로 고르기
            d > day -> { endDay = d; sameDayEnd = false }
            else -> { day = d; sameDayEnd = false }
        }
    }

    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Paper.white)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 머리: `기간`과 `지금`.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("기간", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(
                    "지금",
                    color = Paper.accentInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accentSoft)
                        .clickable {
                            val n = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zone)
                            day = n.toLocalDate(); endDay = null; sameDayEnd = false
                            month = java.time.YearMonth.from(n)
                            time = "%02d:%02d".format(n.hour, n.minute); endTime = time
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .described("지금으로"),
                )
            }
            // 기록 한 줄 + 고른 기간.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (block.title.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(block.keyword)))
                    Spacer(Modifier.width(6.dp))
                    Text("@${block.keyword}  ${block.title}", color = Paper.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    at?.let { com.arch.sns.core.domain.graph.RecordTimeline.periodLabel(it, end, zone, now) } ?: "",
                    color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily,
                )
            }
            // 달력.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper.bg).padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    MonthArrow("‹", "이전 달", enabled = month > java.time.YearMonth.from(minDay)) { month = month.minusMonths(1) }
                    Text(
                        "${month.year}년 ${month.monthValue}월",
                        color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    MonthArrow("›", "다음 달", enabled = month < java.time.YearMonth.from(maxDay)) { month = month.plusMonths(1) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, w ->
                        Text(
                            w, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                            color = when (i) { 0 -> StatusColors.heldInk; 6 -> Paper.accentInk; else -> Paper.sub },
                        )
                    }
                }
                val lead = month.atDay(1).dayOfWeek.value % 7
                val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        (0 until 7).forEach { i ->
                            val d = week.getOrNull(i)
                            val e = endDay
                            val inBand = d != null && e != null && d >= day && d <= e
                            val isStart = d == day
                            val isEnd = d != null && d == e
                            Box(Modifier.weight(1f).height(40.dp), contentAlignment = Alignment.Center) {
                                // 기간 띠: 시작은 오른쪽 반, 끝은 왼쪽 반만.
                                if (inBand && e != day) {
                                    Row(Modifier.fillMaxWidth().height(32.dp)) {
                                        Box(Modifier.weight(1f).fillMaxHeight().background(if (isStart) Color.Transparent else Paper.accentSoft))
                                        Box(Modifier.weight(1f).fillMaxHeight().background(if (isEnd) Color.Transparent else Paper.accentSoft))
                                    }
                                }
                                if (d != null) {
                                    val ok = d in minDay..maxDay
                                    val picked = isStart || isEnd
                                    Box(
                                        Modifier.sizeIn(maxWidth = 34.dp, maxHeight = 34.dp).aspectRatio(1f).clip(CircleShape)
                                            .then(if (picked) Modifier.background(Paper.accentInk) else Modifier)
                                            .then(if (d == today && !picked) Modifier.border(1.dp, Paper.accentInk.copy(alpha = 0.5f), CircleShape) else Modifier)
                                            .clickable(enabled = ok) { pick(d) }
                                            .described("${d.monthValue}월 ${d.dayOfMonth}일" + when { isStart && ranged -> ", 시작"; isEnd -> ", 끝"; isStart -> ", 고름"; else -> "" }),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "${d.dayOfMonth}",
                                            fontSize = 14.sp,
                                            fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                            color = when {
                                                !ok -> Paper.sub.copy(alpha = 0.35f)
                                                picked -> Paper.white
                                                inBand -> Paper.accentInk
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
            }
            // 시각.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper.bg).padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                TimeLine("시작", time, pt != null, { time = it })
                if (ranged) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
                    TimeLine("끝", endTime, pe != null, { endTime = it })
                } else {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
                    // 같은 날 안에서 끝 시각만 두기(예: 06:40 ~ 08:10).
                    Text(
                        "+ 끝 시각",
                        color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sameDayEnd = true }.padding(vertical = 10.dp, horizontal = 2.dp),
                    )
                }
            }
            Text(
                error ?: if (endDay != null) "시작이나 끝 날을 다시 누르면 새로 고를 수 있어요" else "다른 날을 한 번 더 누르면 기간으로 이어져요",
                color = if (error != null) Paper.error else Paper.sub,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeButton("취소", Paper.chip, Paper.ink, Modifier.weight(1f), true, onCancel)
                TimeButton("저장", Paper.accentInk, Paper.white, Modifier.weight(1f), error == null) { at?.let { onSave(it, end) } }
            }
        }
    }
}

/** 시각 한 줄: 이름(44dp) · − · 시각 칸 · +(30분씩). */
@Composable
private fun TimeLine(label: String, value: String, ok: Boolean, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
        MonthArrow("−", "$label 30분 앞으로", enabled = ok) {
            parseTime(value)?.minusMinutes(30)?.let { onChange("%02d:%02d".format(it.hour, it.minute)) }
        }
        TypingField(value, "14:30", ::typingTime, onChange, Modifier.weight(1f).padding(horizontal = 8.dp))
        MonthArrow("+", "$label 30분 뒤로", enabled = ok) {
            parseTime(value)?.plusMinutes(30)?.let { onChange("%02d:%02d".format(it.hour, it.minute)) }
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
