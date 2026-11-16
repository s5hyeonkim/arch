package com.arch.sns.feature.graph

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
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
internal fun ExtraValueEditor(
    row: EditRow,
    onRow: (EditRow) -> Unit,
    onFocus: () -> Unit,
    /** 장소 칸: 이 키에 전에 고른 장소(카카오 검색보다 위에, 2026-11-10). */
    recent: List<com.arch.sns.core.domain.graph.KeyValueHints.ValueSuggestion> = emptyList(),
) {
    when (row.kind) {
        "score" -> ScoreEditor(row, onRow, onFocus)
        "place" -> PlaceEditor(row, onRow, onFocus, recent)
        "table" -> TableEditor(row, onRow, onFocus)
        "check" -> CheckEditor(row, onRow, onFocus)
    }
}

internal fun isExtraKind(kind: String) = kind == "score" || kind == "place" || kind == "table" || kind == "check"

/**
 * 체크 칸(2026-11-13): 글자 칸 대신 누르면 켜지고 꺼지는 상자 하나와 "네"/"아니요". 값은 줄의 글자("네"/"아니요")로 둔다.
 * 처음(빈 글자)은 아니요.
 */
@Composable
private fun CheckEditor(row: EditRow, onRow: (EditRow) -> Unit, onFocus: () -> Unit) {
    val on = com.arch.sns.core.domain.graph.GraphWire.checkOf(row.text)
    // 체크 칸(2026-11-16): 네/아니요 글자 없이 체크 상자만, 값 칸 가운데.
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.clip(RoundedCornerShape(8.dp))
                .clickable(onClickLabel = if (on) "아니요로" else "네로") { onFocus(); onRow(row.copy(text = if (on) "아니요" else "네")) }
                .semantics { contentDescription = if (on) "체크됨" else "체크 안 됨" }
                .padding(6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                    .then(if (on) Modifier.background(Paper.accentInk) else Modifier.border(1.5.dp, Color(0xFFB9B4AC), RoundedCornerShape(6.dp))),
                contentAlignment = Alignment.Center,
            ) { if (on) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ScoreEditor(row: EditRow, onRow: (EditRow) -> Unit, onFocus: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            SmallInput(row.text, "4.5", { onRow(row.copy(text = it)) }, onFocus, KeyboardType.Decimal)
        }
        Box(Modifier.padding(start = 4.dp)) {
            ValueChip("/ ${row.max}") { open = true }
            // 만점 고르기(2026-11-10, 2026-11-11 6점 추가): 두 타일씩 두 줄. 큰 숫자 · "N점" · 값 예시, 지금 만점은 채운 색과 ✓.
            TilePicker(open, { open = false }, "만점") {
                SCORE_MAXES.chunked(2).forEach { pair ->
                    TileRow {
                        pair.forEach { (m, ex) ->
                            ChoiceTile("$m", "${m}점", ex, m == row.max, Modifier.weight(1f), stacked = true) { open = false; onRow(row.copy(max = m)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceEditor(row: EditRow, onRow: (EditRow) -> Unit, onFocus: () -> Unit, recent: List<com.arch.sns.core.domain.graph.KeyValueHints.ValueSuggestion>) {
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
            "예: 경복궁",
            { onRow(row.copy(text = it, place = row.place?.takeIf { p -> p["name"] == it })) },
            { focused = true; onFocus() },
            KeyboardType.Text,
            onBlur = { focused = false },
        )
        if (picked) {
            Text(listOfNotNull(row.place?.get("address") as? String, "확인된 장소").joinToString(" · "), color = Paper.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
        }
        // 최근 장소: 고르면 검색 없이 확인된 장소로.
        if (focused && !picked) recent.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clickable { onRow(row.copy(text = s.text, place = s.place)); found = emptyList() }.padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("최근 ", color = Paper.accentInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(s.text, color = Paper.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                (s.place?.get("address") as? String)?.let { Text(" · $it", color = Paper.sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        val recentIds: Set<String> = recent.mapNotNull { it.place?.get("kakaoId")?.toString() }.toSet()
        found.filter { p -> p.kakaoId.let { id -> id == null || id !in recentIds } }.forEach { p ->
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

/** 만점과 값 예시. */
internal val SCORE_MAXES = listOf(5 to "4.5 / 5", 6 to "5 / 6", 10 to "8 / 10", 100 to "92 / 100")

/** 값 옆 작은 칩(통화 단위, 만점). 누르면 [TilePicker]. */
@Composable
internal fun ValueChip(text: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFEEF4F8)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(" ▾", color = Paper.accentInk.copy(alpha = 0.6f), fontSize = 10.sp)
    }
}

/** 자료형 판과 같은 모양의 고르기 판: 흰 둥근 판, 머리 글, 아래 타일들. */
@Composable
internal fun TilePicker(open: Boolean, onDismiss: () -> Unit, title: String, content: @Composable () -> Unit) {
    DropdownMenu(
        expanded = open,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(260.dp),
        shape = RoundedCornerShape(14.dp),
        containerColor = Paper.white,
    ) {
        Column(Modifier.padding(horizontal = 10.dp).padding(bottom = 4.dp)) {
            Text(title, color = Paper.sub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 6.dp))
            content()
        }
    }
}

@Composable
internal fun TileRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

/** 타일 하나: 기호 상자 · 이름 · 예시. [stacked]면 기호를 크게 위에, 이름과 예시를 아래에. */
@Composable
internal fun ChoiceTile(symbol: String, name: String, example: String, selected: Boolean, modifier: Modifier, stacked: Boolean = false, tag: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val base = modifier.clip(shape)
        .background(if (selected) Paper.accent else Paper.white)
        .border(1.dp, if (selected) Paper.accent else Color(0xFFE3E0DB), shape)
        .clickable(onClick = onClick)
        .padding(8.dp)
    val title = name + if (selected) " ✓" else ""
    if (stacked) {
        Column(base, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(symbol, color = Paper.accentInk, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(title, color = if (selected) Paper.accentInk else Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(example, color = Paper.sub, fontSize = 10.sp, maxLines = 1)
        }
        return
    }
    Row(base, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)).background(if (selected) Paper.white else Color(0xFFEEF4F8)),
            contentAlignment = Alignment.Center,
        ) { Text(symbol, color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(6.dp))
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(name, color = if (selected) Paper.accentInk else Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                tag?.let { Text(" $it", color = Paper.sub, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
                if (selected) Text(" ✓", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Text(example, color = Paper.sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
