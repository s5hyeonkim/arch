package com.arch.sns.feature.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.composer.PlaceSearchResult
import com.arch.sns.core.domain.model.FieldValue
import kotlinx.coroutines.delay

/**
 * 장소 칸의 카카오 검색과 고르기(명세 "장소 자료형", 2026-11-05).
 * 값 자리에 두 글자 이상 치고 잠깐 멈추면 찾는다. 고르면 칸에는 이름이 들어가고, 장소는 작성 상태에 붙는다.
 */
internal class PlacePicker(
    val search: suspend (String) -> PlaceSearchResult,
    /** 이미 고른 장소(이름 → 장소). 칸의 글자가 이 이름과 같으면 확인된 장소. */
    val picked: Map<String, FieldValue.Place>,
    /** 양식에서 자료형이 장소인 키. `#가게 을지`처럼 자료형을 안 적어도 장소 칸으로 본다. */
    val placeKeys: Set<String>,
    val onPick: (FieldValue.Place) -> Unit,
)

internal val LocalPlacePicker = staticCompositionLocalOf<PlacePicker?> { null }

/** 커서 줄이 장소 칸이면 (줄 번호, 값 시작 위치, 값). `#가게:장소 을지면옥` 또는 양식이 장소인 `#가게 을지면옥`. */
internal data class PlaceLine(val line: Int, val valueStart: Int, val value: String)

internal fun placeLineAt(body: String, cursor: Int, placeKeys: Set<String>): PlaceLine? {
    val c = cursor.coerceIn(0, body.length)
    val lineStart = if (c == 0) 0 else body.lastIndexOf('\n', c - 1) + 1
    val newline = body.indexOf('\n', lineStart)
    val lineEnd = if (newline < 0) body.length else newline
    if (c != lineEnd) return null
    val text = body.substring(lineStart, lineEnd)
    val match = Regex("""^#([^:\s#]+)(?::(\S+))?[ \t]+(.*)$""").find(text) ?: return null
    val key = match.groupValues[1]
    val label = match.groupValues[2]
    val isPlace = label == "장소" || (label.isEmpty() && key in placeKeys)
    if (!isPlace) return null
    val valueStart = lineStart + match.groups[3]!!.range.first
    return PlaceLine(body.substring(0, lineStart).count { it == '\n' }, valueStart, match.groupValues[3])
}

@Composable
internal fun PlaceCandidateList(
    picker: PlacePicker,
    query: String,
    onPick: (FieldValue.Place) -> Unit,
    modifier: Modifier = Modifier,
) {
    val q = query.trim()
    val colors = MaterialTheme.colorScheme
    // 이미 고른 이름이면 목록 대신 확인 표시만.
    if (picker.picked[q] != null) {
        Text(
            text = "✓ 카카오맵에서 확인된 장소",
            color = colors.onSurfaceVariant,
            fontSize = 11.sp,
            modifier = modifier.padding(vertical = 4.dp),
        )
        return
    }
    if (q.codePointCount(0, q.length) < 2) return
    var result by remember { mutableStateOf<PlaceSearchResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(q) {
        delay(400) // 치는 동안 매번 부르지 않는다
        loading = true
        result = picker.search(q)
        loading = false
    }
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLowest),
    ) {
        Text(
            text = if (loading) "장소 찾는 중…" else "카카오맵 장소",
            color = colors.onSurfaceVariant,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp),
        )
        when (val r = result) {
            is PlaceSearchResult.Found -> {
                if (r.places.isEmpty()) {
                    Hint("맞는 장소가 없어요. 이름만 적어 두면 '확인 안 된 장소'로 남습니다")
                }
                r.places.take(8).forEach { place ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = "${place.name} 고르기") { onPick(place) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = place.name,
                            color = colors.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = listOfNotNull(place.category?.substringAfterLast(" > "), place.address).joinToString(" · "),
                            color = colors.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            is PlaceSearchResult.Failed -> Hint(
                when (r.reason) {
                    "place_no_key" -> "장소 검색이 꺼져 있어요. 이름만 적어 두면 '확인 안 된 장소'로 남습니다"
                    "place_rate_limited" -> "잠깐 뒤에 다시 찾아 주세요"
                    else -> "지금은 장소를 찾을 수 없어요. 이름만 적어 두면 나중에 고를 수 있어요"
                },
            )
            null -> Unit
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    )
}
