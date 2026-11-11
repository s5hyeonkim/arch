package com.arch.sns.feature.graph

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
import com.arch.sns.core.domain.rules.Values
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 기록 시간 바꾸기 창(2026-11-11). 같은 기록 시간 줄의 점을 꾹 누르면 뜬다. 삭제 창·같은 기록 창과 같은 모양.
 * 위에서부터: 파란 달력 원 · "기록 시간 바꾸기" · 기록 카드 · 날짜(YYYY/MM/DD, `/` 자동, 달력) · 시간(HH:MM, `:` 자동) · 설명 · 취소/저장.
 */
@Composable
internal fun RecordTimeDialog(block: GraphBlock, graph: ConnectionGraph, onCancel: () -> Unit, onSave: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(block.createdAt.takeIf { it > 0 } ?: System.currentTimeMillis()).atZone(zone)
    var date by remember(block.id) { mutableStateOf("%04d/%02d/%02d".format(start.year, start.monthValue, start.dayOfMonth)) }
    var time by remember(block.id) { mutableStateOf("%02d:%02d".format(start.hour, start.minute)) }
    val parsedDate = Values.singleDate(date)?.let { runCatching { LocalDate.parse(it.replace('/', '-')) }.getOrNull() }
    val parsedTime = parseTime(time)
    val at = if (parsedDate != null && parsedTime != null) parsedDate.atTime(parsedTime).atZone(zone).toInstant().toEpochMilli() else null
    val future = at != null && at > System.currentTimeMillis() + 86_400_000L
    val error = when {
        parsedDate == null -> "날짜를 2025/04/03처럼 적어 주세요"
        parsedTime == null -> "시간을 14:30처럼 적어 주세요"
        future -> "내일 이후로는 바꿀 수 없어요"
        else -> null
    }
    val count = graph.sameRecords(block).size

    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg).padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFEEF4F8)), contentAlignment = Alignment.Center) {
                Icon(GraphIcons.Calendar, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("기록 시간 바꾸기", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            // 바꿀 기록
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Color(0xFFE7E3DD), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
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
                        listOfNotNull(no(block), "같은 기록 ${count}개".takeIf { count > 1 }).joinToString(" · "),
                        color = Paper.sub,
                        fontSize = 11.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            // 날짜 · 시간
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, if (error != null) Paper.error else Color(0xFFE7E3DD), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                TimeRow("날짜") {
                    TypingField(date, "2025/04/03", { raw, adding -> Values.typingDate(raw, adding) }, { date = it }, Modifier.weight(1f))
                    DateButton(date, range = false) { date = it }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
                TimeRow("시간") {
                    TypingField(time, "14:30", ::typingTime, { time = it }, Modifier.weight(1f))
                }
            }
            Text(
                error ?: "같은 기록 시간 줄의 순서와 통계가 이 시간으로 바뀌어요",
                color = if (error != null) Paper.error else Paper.sub,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp, bottom = 14.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeButton("취소", Paper.chip, Paper.ink, Modifier.weight(1f), true, onCancel)
                TimeButton("저장", Paper.accent, Paper.accentInk, Modifier.weight(1f), error == null) { at?.let(onSave) }
            }
        }
    }
}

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
                if (value.isEmpty()) Text(hint, color = Color(0xFF8E8A84), fontSize = 15.sp)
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
