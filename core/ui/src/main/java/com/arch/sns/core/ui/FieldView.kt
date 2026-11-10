package com.arch.sns.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arch.sns.core.designsystem.LocalArchSpacing
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.model.Field
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue

/**
 * 자료형별 칸 표현. 명세 "화면 표현": 점수·수치 띠·칩·표·텍스트.
 */
@Composable
fun FieldView(
    field: Field,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    if (field.value is FieldValue.Empty) return
    when (field.type) {
        is FieldType.Score -> ScoreField(field, modifier, compact)
        FieldType.Items -> ItemsField(field, modifier)
        is FieldType.Table -> TableField(field, modifier)
        FieldType.Percent, FieldType.Number, is FieldType.Currency -> MetricField(field, modifier)
        FieldType.Text, FieldType.Date -> TextField(field, modifier, compact)
        FieldType.Link -> LinkField(field, modifier, compact)
        FieldType.Place -> PlaceField(field, modifier, compact)
        FieldType.BlockRef, FieldType.Parent -> BlockRefField(field, modifier, compact)
    }
}

/**
 * 블록 자료형 칸을 눌렀을 때 그 블록을 여는 일(2026-11-06). 화면(피드·글 상세)이 시트를 띄우는 함수를 넣는다.
 * 없으면 칩은 눌리지 않는다.
 */
val LocalBlockRefOpener = androidx.compose.runtime.staticCompositionLocalOf<((FieldValue.BlockRef) -> Unit)?> { null }

/**
 * 블록 자료형(명세 "블록 자료형"): 오른쪽에 `@키워드 타이틀` 칩. 확인된 블록은 누르면 그 블록 시트.
 * 확인 안 된 블록은 글자와 "확인 안 됨". 가리킨 블록의 내용은 펼치지 않는다.
 */
@Composable
private fun BlockRefField(field: Field, modifier: Modifier, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val ref = field.value as? FieldValue.BlockRef ?: return
    val opener = LocalBlockRefOpener.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        KeyName(field.key, compact, KeyColumn)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(
                text = ref.label,
                color = colors.onSurface,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                textAlign = TextAlign.End,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .background(if (ref.verified) colors.surfaceContainerLow else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(enabled = ref.verified && opener != null, onClickLabel = "가리킨 기록 보기") { opener?.invoke(ref) }
                    .padding(horizontal = if (ref.verified) 8.dp else 0.dp, vertical = 3.dp),
            )
            if (!ref.verified) {
                Text(
                    text = "확인 안 됨",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ScoreField(field: Field, modifier: Modifier, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val score = field.value as? FieldValue.Score ?: return
    val max = (field.type as FieldType.Score).max
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyName(field.key, compact, KeyColumn)
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(LocalArchSpacing.current.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatPlain(score.value),
                color = colors.onSurface,
                fontFamily = SerifFamily,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.SemiBold,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                maxLines = 1,
            )
            Text(
                text = "/ $max",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .background(colors.surfaceContainerLow, MaterialTheme.shapes.extraSmall)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemsField(field: Field, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val items = (field.value as? FieldValue.Items)?.items.orEmpty()
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = LocalArchSpacing.current.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyName(field.key, compact = false, KeyColumn)
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items.forEach { item ->
                Text(
                    text = item,
                    color = colors.onSurface,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .background(colors.surfaceContainerLow, MaterialTheme.shapes.extraSmall)
                        .border(1.dp, colors.surfaceContainerHigh, MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun MetricField(field: Field, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyName(field.key, compact = true, KeyColumn)
        Text(
            text = field.displayText(),
            modifier = Modifier.weight(1f),
            color = colors.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun LinkField(field: Field, modifier: Modifier, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val href = (field.value as? FieldValue.Link)?.href.orEmpty()
    val uris = LocalUriHandler.current
    val style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
    KeyAndValue(field.key, href, style, compact, modifier) { sideBySide ->
        Text(
            text = href,
            color = colors.secondary,
            style = style,
            textDecoration = TextDecoration.Underline,
            textAlign = if (sideBySide) TextAlign.End else TextAlign.Start,
            maxLines = if (compact) 1 else Int.MAX_VALUE,
            overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = Modifier.clickable(enabled = href.isNotEmpty()) {
                runCatching { uris.openUri(href) }
            },
        )
    }
}

/**
 * 장소(명세 "화면 표현"): 오른쪽에 이름, 그 아래 작게 동네. 확인된 장소는 누르면 카카오맵 장소 페이지.
 * 확인 안 된 장소는 이름과 "확인 안 됨".
 */
@Composable
private fun PlaceField(field: Field, modifier: Modifier, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val place = field.value as? FieldValue.Place ?: return
    val uris = LocalUriHandler.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        KeyName(field.key, compact, KeyColumn)
        Column(
            Modifier
                .weight(1f)
                .clickable(enabled = place.url != null) { place.url?.let { runCatching { uris.openUri(it) } } },
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = place.name,
                color = colors.onSurface,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                textAlign = TextAlign.End,
                textDecoration = if (place.verified) TextDecoration.Underline else null,
                maxLines = if (compact) 1 else Int.MAX_VALUE,
                overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
            val sub = if (place.verified) place.neighborhood() else "확인 안 됨"
            if (sub != null) {
                Text(
                    text = sub,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TextField(field: Field, modifier: Modifier, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val text = (field.value as? FieldValue.Text)?.value.orEmpty()
    val style = MaterialTheme.typography.bodyLarge.copy(fontFamily = SerifFamily, fontStyle = FontStyle.Italic)
    KeyAndValue(field.key, text, style, compact, modifier) { sideBySide ->
        Text(
            text = text,
            color = colors.onSurface,
            style = style,
            textAlign = if (sideBySide) TextAlign.End else TextAlign.Start,
            maxLines = if (compact) 1 else Int.MAX_VALUE,
            overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip,
        )
    }
}

/**
 * 명세 "화면 표현"(2026-11-05): 키는 왼쪽, 값은 오른쪽으로 나눈다. 값이 길면 오른쪽 영역 안에서 줄을 바꾼다.
 * 피드처럼 짧게 볼 때(compact)는 한 줄(넘치면 …).
 */
@Composable
private fun KeyAndValue(
    key: String,
    @Suppress("UNUSED_PARAMETER") value: String,
    @Suppress("UNUSED_PARAMETER") valueStyle: androidx.compose.ui.text.TextStyle,
    compact: Boolean,
    modifier: Modifier,
    content: @Composable (sideBySide: Boolean) -> Unit,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        KeyName(key, compact, KeyColumn)
        Box(Modifier.weight(1f), contentAlignment = Alignment.TopEnd) { content(true) }
    }
}

@Composable
private fun TableField(field: Field, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val table = field.type as? FieldType.Table ?: return
    val pairs = (field.value as? FieldValue.Pairs)?.pairs.orEmpty()
    val horizontal = table.rows == 2
    // 키는 왼쪽, 표는 오른쪽 영역(2026-11-05). 2×n은 오른쪽 영역 안에서 가로로 넘긴다.
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        KeyName(field.key, compact = false, KeyColumn)
        Box(Modifier.weight(1f)) {
        if (horizontal) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(LocalArchSpacing.current.sm),
            ) {
                pairs.forEach { (key, value) ->
                    TableCell(key = key, value = value, modifier = Modifier)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(LocalArchSpacing.current.xs)) {
                pairs.forEach { (key, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(text = key, color = colors.outline, style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = value,
                            color = colors.onSurface,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f, fill = false).padding(start = 8.dp),
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun TableCell(key: String, value: String, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .background(colors.surfaceContainerLow, MaterialTheme.shapes.extraSmall)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.2f), MaterialTheme.shapes.extraSmall)
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = key, color = colors.outline, style = MaterialTheme.typography.labelSmall)
        Text(text = value, color = colors.onSurface, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
    }
}

/** 키 이름은 줄 폭의 20%. 넘치면 그 안에서 줄을 바꾼다. */
@Composable
private fun KeyName(
    text: String,
    @Suppress("UNUSED_PARAMETER") compact: Boolean,
    modifier: Modifier = Modifier,
) {
    // 키는 6글자마다 줄을 바꾼다(2026-11-05). 키 칸 너비는 가장 긴 줄(최대 6글자)만큼.
    Text(
        text = wrapKey(text),
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
        softWrap = false,
    )
}

/** 키 이름 한 줄의 최대 글자 수. 넘으면 다음 줄로. */
const val KEY_LINE_CHARS = 6

/** 키와 값을 나란히 둘 때 키 칸: 내용 너비(최대 6글자), 최소 40dp, 값과 12dp 띄움. */
private val KeyColumn: Modifier = Modifier.widthIn(min = 40.dp).padding(end = 12.dp)

/** 글자(코드 포인트) 6개마다 줄바꿈. */
internal fun wrapKey(key: String): String {
    val points = key.codePoints().toArray()
    if (points.size <= KEY_LINE_CHARS) return key
    return points.toList().chunked(KEY_LINE_CHARS).joinToString("\n") { chunk ->
        String(chunk.toIntArray(), 0, chunk.size)
    }
}

private fun formatPlain(value: Double): String =
    java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
