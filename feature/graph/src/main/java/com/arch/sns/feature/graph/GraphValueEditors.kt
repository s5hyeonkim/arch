package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.composer.NoPlaceSearch
import com.arch.sns.core.domain.composer.PlaceSearch
import com.arch.sns.core.domain.composer.PlaceSearchResult
import com.arch.sns.core.domain.model.FieldValue
import kotlinx.coroutines.delay

/** 장소 자료형의 검색(서버 searchPlace 또는 카카오). 화면 입구(GraphRoute·NewBlockRoute)가 넣는다(2026-11-10). */
val LocalGraphPlaceSearch = compositionLocalOf<PlaceSearch> { NoPlaceSearch }

/** 표 크기 고르기: 키·값 쌍의 수가 rows*cols/2. */
internal val TABLE_SIZES = listOf(2 to 2, 2 to 3, 2 to 4, 3 to 2, 4 to 2)

/** 점수·장소·테이블 값 칸(2026-11-10). 새 블록과 원자 보기 편집이 함께 쓴다. */
@Composable
internal fun ExtraValueEditor(row: EditRow, onRow: (EditRow) -> Unit, onFocus: () -> Unit) {
    when (row.kind) {
        "score" -> ScoreEditor(row, onRow, onFocus)
        "place" -> PlaceEditor(row, onRow, onFocus)
        "table" -> TableEditor(row, onRow, onFocus)
    }
}

internal fun isExtraKind(kind: String) = kind == "score" || kind == "place" || kind == "table"

@Composable
private fun ScoreEditor(row: EditRow, onRow: (EditRow) -> Unit, onFocus: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            SmallInput(row.text, "4.5", { onRow(row.copy(text = it)) }, onFocus, KeyboardType.Decimal)
        }
        Box(Modifier.padding(start = 4.dp)) {
            Text(
                "/ ${row.max} ▾",
                color = Paper.accentInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFEEF4F8)).clickable { open = true }.padding(horizontal = 8.dp, vertical = 6.dp),
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                listOf(5, 10, 100).forEach { m ->
                    DropdownMenuItem(text = { Text("만점 $m", fontSize = 14.sp) }, onClick = { open = false; onRow(row.copy(max = m)) })
                }
            }
        }
    }
}

@Composable
private fun PlaceEditor(row: EditRow, onRow: (EditRow) -> Unit, onFocus: () -> Unit) {
    val search = LocalGraphPlaceSearch.current
    var focused by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<FieldValue.Place>>(emptyList()) }
    val picked = row.place != null && row.place["name"] == row.text
    LaunchedEffect(row.text, focused) {
        found = emptyList()
        if (!focused || row.text.isBlank() || picked) return@LaunchedEffect
        delay(300)
        found = (search.search(row.text.trim()) as? PlaceSearchResult.Found)?.places.orEmpty().take(5)
    }
    Column {
        SmallInput(
            row.text,
            "예: 후시미 이나리",
            { onRow(row.copy(text = it, place = row.place?.takeIf { p -> p["name"] == it })) },
            { focused = true; onFocus() },
            KeyboardType.Text,
            onBlur = { focused = false },
        )
        if (picked) {
            Text(listOfNotNull(row.place?.get("address") as? String, "확인된 장소").joinToString(" · "), color = Paper.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
        }
        found.forEach { p ->
            Column(
                Modifier.fillMaxWidth().clickable {
                    onRow(
                        row.copy(
                            text = p.name,
                            place = buildMap {
                                put("name", p.name)
                                p.kakaoId?.let { put("kakaoId", it) }
                                p.address?.let { put("address", it) }
                                p.area?.let { put("area", it) }
                                p.x?.let { put("x", it) }
                                p.y?.let { put("y", it) }
                                p.category?.let { put("category", it) }
                            },
                        ),
                    )
                    found = emptyList()
                }.padding(vertical = 6.dp, horizontal = 2.dp),
            ) {
                Text(p.name, color = Paper.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                p.address?.let { Text(it, color = Paper.sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
private fun TableEditor(row: EditRow, onRow: (EditRow) -> Unit, onFocus: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val count = row.rows * row.cols / 2
    val pairs = (row.pairs + List((count - row.pairs.size).coerceAtLeast(0)) { "" to "" }).take(count)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            Text(
                "${row.rows}×${row.cols} ▾",
                color = Paper.accentInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFEEF4F8)).clickable { open = true }.padding(horizontal = 8.dp, vertical = 6.dp),
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                TABLE_SIZES.forEach { (r, c) ->
                    DropdownMenuItem(text = { Text("$r×$c · 키-값 ${r * c / 2}쌍", fontSize = 14.sp) }, onClick = { open = false; onRow(row.copy(rows = r, cols = c)) })
                }
            }
        }
        pairs.forEachIndexed { k, (key, value) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SmallInput(key, "예: 크기", { onRow(row.copy(pairs = pairs.mapIndexed { j, p -> if (j == k) it to p.second else p })) }, onFocus, KeyboardType.Text)
                }
                Text(" = ", color = Paper.sub, fontSize = 12.sp)
                Box(Modifier.weight(1f)) {
                    SmallInput(value, "예: M", { onRow(row.copy(pairs = pairs.mapIndexed { j, p -> if (j == k) p.first to it else p })) }, onFocus, KeyboardType.Text)
                }
            }
        }
    }
}

@Composable
private fun SmallInput(
    value: String,
    hint: String,
    onChange: (String) -> Unit,
    onFocus: () -> Unit,
    keyboard: KeyboardType,
    onBlur: () -> Unit = {},
) {
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(fontSize = 14.sp, color = Paper.ink),
        cursorBrush = SolidColor(Paper.ink),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().clip(shape).background(Paper.bg).border(1.dp, Color(0xFFE3E0DB), shape)
            .onFocusChanged { if (it.isFocused) onFocus() else onBlur() }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(hint, color = Color(0xFF8E8A84), fontSize = 12.sp)
                inner()
            }
        },
    )
}

/** 원자 보기 편집의 날짜 칸(2026-11-10): 예시 `예: 2025/04/03`, 숫자 키패드, 치는 동안 `/`를 넣고 커서는 끝에. */
@Composable
internal fun DateTypingField(value: String, onChange: (String) -> Unit, onFocus: () -> Unit) {
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
    val shown = if (field.text == value) field else androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = shown,
        onValueChange = { next ->
            val typed = com.arch.sns.core.domain.rules.Values.typingDate(next.text, adding = next.text.length > shown.text.length)
            field = androidx.compose.ui.text.input.TextFieldValue(typed, androidx.compose.ui.text.TextRange(typed.length))
            if (typed != value) onChange(typed)
        },
        singleLine = true,
        textStyle = TextStyle(fontSize = 13.sp, color = Paper.ink),
        cursorBrush = SolidColor(Paper.ink),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().clip(shape).background(Paper.white).border(1.dp, Color(0xFFE3E0DB), shape)
            .onFocusChanged { if (it.isFocused) onFocus() }
            .padding(horizontal = 8.dp, vertical = 7.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text("예: 2025/04/03", color = Color(0xFF8E8A84), fontSize = 13.sp)
                inner()
            }
        },
    )
}
