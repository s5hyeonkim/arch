package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphWire

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.launch

/** 날짜 칸 값 뒤의 달력 버튼(2026-11-10). 고르면 저장 모양 `2025/04/03`으로 적는다. 직접 쳐도 된다(예시 글 `예: 2025/04/03`). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun DateButton(
    text: String,
    /** 기간 자료형이면 시작~끝을 고른다(2026-11-11). 언제처럼 하루만이면 false. */
    range: Boolean = true,
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(
        Modifier.padding(start = 4.dp).size(36.dp).clip(CircleShape).background(Paper.accentSoft).clickable { open = true },
        contentAlignment = Alignment.Center,
    ) { Icon(GraphIcons.Calendar, contentDescription = "달력에서 고르기", tint = Paper.accentInk, modifier = Modifier.size(16.dp)) }
    if (!open) return
    fun millis(d: String) = java.time.LocalDate.parse(d.replace('/', '-')).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    fun day(ms: Long): String {
        val d = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
        return "%04d/%02d/%02d".format(d.year, d.monthValue, d.dayOfMonth)
    }
    val stored = GraphWire.dateFromText(text)
    val startText = stored?.substringBefore('~')
    val endText = stored?.substringAfter('~', "")?.ifEmpty { null }
    if (range) {
        // 기간: 시작과 끝을 고른다. 끝을 안 고르면 하루.
        val picker = androidx.compose.material3.rememberDateRangePickerState(
            initialSelectedStartDateMillis = startText?.let(::millis),
            initialSelectedEndDateMillis = endText?.let(::millis),
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val s = picker.selectedStartDateMillis
                    val e = picker.selectedEndDateMillis
                    if (s != null) onPick(if (e != null && e != s) day(s) + "~" + day(e) else day(s))
                    open = false
                }) { Text("고르기") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text("취소") } },
        ) {
            androidx.compose.material3.DateRangePicker(
                state = picker,
                title = { Text("기간 고르기", modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
                modifier = Modifier.height(480.dp),
            )
        }
    } else {
        val picker = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = startText?.let(::millis))
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    picker.selectedDateMillis?.let { onPick(day(it)) }
                    open = false
                }) { Text("고르기") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text("취소") } },
        ) { androidx.compose.material3.DatePicker(state = picker) }
    }
}

/** 통화 칸 값 뒤의 통화 고르기(원 ▾). */
@Composable
internal fun CodeChip(code: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val (symbol, _, _) = MONEY_INFO[code] ?: Triple("¤", code, "")
    val name = GraphWire.moneyCodes.firstOrNull { it.first == code }?.second ?: code
    Box(Modifier.padding(start = 4.dp)) {
        ValueChip("$symbol $name") { open = true }
        // 통화 고르기(2026-11-10): 자료형 판과 같은 모양의 타일. 기호 · 이름 · 코드와 값 예시, 지금 단위는 채운 색과 ✓.
        TilePicker(open, { open = false }, "통화 단위") {
            GraphWire.moneyCodes.chunked(2).forEach { pair ->
                TileRow {
                    pair.forEach { (c, n) ->
                        val (sym, _, ex) = MONEY_INFO[c] ?: Triple("¤", c, "")
                        ChoiceTile(sym, n, ex, c == code, Modifier.weight(1f), tag = c) { open = false; onPick(c) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** 통화 단위: 코드 → (기호, 이름, 값 예시). */
internal val MONEY_INFO = mapOf(
    "KRW" to Triple("₩", "원", "18,000원"),
    "JPY" to Triple("¥", "엔", "1,500엔"),
    "USD" to Triple("$", "달러", "$12.50"),
    "EUR" to Triple("€", "유로", "€9.90"),
    "CNY" to Triple("元", "위안", "88위안"),
)

@Composable
internal fun KindChip(kind: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        val (bg, fg) = when (kind) {
            "parent" -> Paper.parentTag to Paper.parentInk
            "block" -> Paper.accentSoft to Paper.accentInk
            else -> Paper.accent.copy(alpha = 0.5f) to Paper.accentInk
        }
        Text(
            kindName(kind) + " ▾",
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.width(60.dp).clip(RoundedCornerShape(8.dp)).background(bg).clickable { open = true }.padding(horizontal = 4.dp, vertical = 6.dp),
        )
        // 자료형 고르기(2026-11-10): 묶음(글자·숫자·그 밖)마다 두 줄 타일. 타일은 기호 · 이름 · 값 예시, 지금 자료형은 채운 색과 ✓.
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(300.dp),
            shape = RoundedCornerShape(14.dp),
            containerColor = Paper.white,
        ) {
            Column(Modifier.padding(horizontal = 10.dp).padding(bottom = 6.dp)) {
                KIND_GROUPS.forEach { (group, kinds) ->
                    Text(group, color = Paper.sub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 6.dp))
                    kinds.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { k -> KindTile(k, k == kind, Modifier.weight(1f)) { open = false; onPick(k) } }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/** 자료형 묶음과 타일 글(기호, 값 예시). */
internal val KIND_GROUPS = listOf(
    "글자" to listOf("text", "items", "url"),
    "숫자" to listOf("number", "percent", "score", "money"),
    // 장소는 자료형 판에서 뺐다(2026-11-11): 상위 아래 장소 줄로만 넣는다.
    // 테이블 자료형 폐기(2026-11-18): 판에서 뺌. 예전 칸은 편집 때 텍스트로 읽음.
    "그 밖" to listOf("date", "check"),
)
internal val KIND_INFO = mapOf(
    "text" to ("Aa" to "헤르만 헤세"),
    "items" to ("≡" to "사과, 배"),
    "choice" to ("◉" to "친구 / 가족"),
    "choices" to ("▣" to "친구; 가족"),
    "url" to ("↗" to "https://…"),
    "number" to ("#" to "320"),
    "percent" to ("%" to "40%"),
    "score" to ("★" to "4.5 / 5"),
    "money" to ("₩" to "18,000원"),
    "date" to ("◷" to "2025/04/03~04/05"),
    "place" to ("⌖" to "경복궁"),
    "check" to ("☑" to "네 / 아니요"),
)

@Composable
internal fun KindTile(kind: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (icon, example) = KIND_INFO[kind] ?: ("·" to "")
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.clip(shape)
            .background(if (selected) Paper.accent else Paper.white)
            .border(1.dp, if (selected) Paper.accent else Paper.border, shape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (selected) Paper.white else Paper.accentSoft),
            contentAlignment = Alignment.Center,
        ) { Text(icon, color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(6.dp))
        Column {
            Text(kindName(kind) + if (selected) " ✓" else "", color = if (selected) Paper.accentInk else Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(example, color = Paper.sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun Input(
    value: String,
    hint: String,
    onChange: (String) -> Unit,
    style: TextStyle,
    bad: Boolean = false,
    boxed: Boolean = false,
    onFocus: () -> Unit = {},
    /** 예시 글 크기(입력한 글보다 작게 쓸 때). */
    hintSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    /** 적고 나면 칸을 없애 글자만 보이고, 누르면(초점) 칸이 다시 나온다(2026-11-10). */
    soft: Boolean = false,
    /** 날짜 칸: 숫자 키패드, 치는 동안 `/`를 넣는다(2026-11-10). */
    dateTyping: Boolean = false,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    /** 초점을 잃을 때(2026-11-17, 링크 줄 pill로 되돌리기). */
    onFocusLost: () -> Unit = {},
) {
    val shape = RoundedCornerShape(8.dp)
    var focused by remember { mutableStateOf(false) }
    val showBox = boxed && (!soft || focused || bad || value.isBlank())
    val modifier = Modifier.fillMaxWidth()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .then(if (showBox) Modifier.clip(shape).background(Paper.bg).border(1.dp, if (bad) Paper.error else Paper.border, shape) else Modifier)
        .onFocusChanged { if (focused && !it.isFocused) onFocusLost(); focused = it.isFocused; if (it.isFocused) onFocus() }
        .padding(horizontal = if (showBox) 10.dp else if (boxed) 2.dp else 4.dp, vertical = 8.dp)
    val decoration: @Composable (@Composable () -> Unit) -> Unit = { inner ->
        // 칸 높이 통일(12-07): 위아래 8dp + 글줄 20dp(가운데) = 36dp. 예시와 입력 글자가 같은 자리, 13·14sp 칸이 같은 높이.
        Box(Modifier.defaultMinSize(minHeight = 20.dp), contentAlignment = Alignment.CenterStart) {
            // 예시는 한 줄(12-07): 길면 …로 잘라 칸이 두 줄로 무너지지 않게(지난번 값을 예시로 쓸 때 특히).
            if (value.isEmpty()) Text(hint, style = style.copy(color = Paper.faint, fontWeight = FontWeight.Normal, fontSize = if (hintSize == androidx.compose.ui.unit.TextUnit.Unspecified) style.fontSize else hintSize), maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            inner()
        }
    }
    if (dateTyping) {
        // `/`를 넣으면 커서가 그 앞에 남지 않도록 늘 끝에 둔다.
        var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
        val shown = if (field.text == value) field else androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))
        BasicTextField(
            value = shown,
            onValueChange = { next ->
                val typed = com.arch.sns.core.domain.rules.Values.typingDate(next.text, adding = next.text.length > shown.text.length)
                field = androidx.compose.ui.text.input.TextFieldValue(typed, androidx.compose.ui.text.TextRange(typed.length))
                if (typed != value) onChange(typed)
            },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(Paper.ink),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            modifier = modifier,
            decorationBox = decoration,
        )
        return
    }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Paper.ink),
        modifier = modifier,
        decorationBox = decoration,
    )
}
