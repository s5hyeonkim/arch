package com.arch.sns.feature.post

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind

internal data class DraftKey(
    val key: String = "",
    val kind: FieldKind = FieldKind.Text,
    val scoreMax: String = "5",
    val unit: String = "원",
    val rows: String = "2",
    val cols: String = "4",
) {
    fun toForm(): FieldForm? {
        val name = key.trim()
        if (name.isEmpty()) return null
        return when (kind) {
            FieldKind.Text, FieldKind.List, FieldKind.Percent, FieldKind.Number -> FieldForm(name, kind)
            FieldKind.Score -> FieldForm(name, kind, scoreMax = scoreMax.toIntOrNull()?.coerceAtLeast(1) ?: 5)
            FieldKind.Currency -> FieldForm(name, kind, unit = unit)
            FieldKind.Table -> FieldForm(
                name,
                kind,
                rows = rows.toIntOrNull()?.coerceAtLeast(1) ?: 2,
                cols = cols.toIntOrNull()?.coerceAtLeast(1) ?: 4,
            )
            FieldKind.Link, FieldKind.Place, FieldKind.BlockRef, FieldKind.Parent, FieldKind.Date -> FieldForm(name, kind)
        }
    }
}

internal val FormKinds = listOf(
    FieldKind.Text to "텍스트",
    FieldKind.List to "리스트",
    FieldKind.Percent to "백분율",
    FieldKind.Number to "숫자",
    FieldKind.Score to "점수",
    FieldKind.Currency to "통화",
    FieldKind.Table to "테이블",
    FieldKind.Link to "URL",
    FieldKind.Place to "장소",
    FieldKind.Date to "기간",
    FieldKind.BlockRef to "기록",
    FieldKind.Parent to "상위",
)

internal val CurrencyUnits = listOf("원", "엔", "달러", "유로", "위안")

@Composable
internal fun FormEditor(
    keyword: String,
    onDismiss: () -> Unit,
    onSave: (List<FieldForm>) -> Unit,
) {
    var rows by remember(keyword) { mutableStateOf(listOf(DraftKey())) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onSave(rows.mapNotNull { it.toForm() }.distinctBy { it.key }) }) {
                Text("저장", color = MaterialTheme.colorScheme.onSurface)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("닫기", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        },
        title = { Text("@$keyword 양식", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "키와 자료형을 적으면 다음 글에서 이 양식이 채워집니다.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                rows.forEachIndexed { index, row ->
                    DraftKeyRow(
                        row = row,
                        onChange = { next -> rows = rows.toMutableList().also { it[index] = next } },
                    )
                }
                TextButton(onClick = { rows = rows + DraftKey() }) {
                    Text("키 추가", color = MaterialTheme.colorScheme.secondary)
                }
            }
        },
    )
}

@Composable
internal fun DraftKeyRow(row: DraftKey, onChange: (DraftKey) -> Unit) {
    var kindOpen by remember { mutableStateOf(false) }
    val kindLabel = FormKinds.first { it.first == row.kind }.second
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                value = row.key,
                onValueChange = { onChange(row.copy(key = it)) },
                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                decorationBox = { inner ->
                    if (row.key.isEmpty()) Text("키", color = MaterialTheme.colorScheme.outlineVariant, fontSize = 13.sp)
                    inner()
                },
            )
            Box {
                Text(
                    text = kindLabel,
                    color = MaterialTheme.colorScheme.secondary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable { kindOpen = true }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                DropdownMenu(expanded = kindOpen, onDismissRequest = { kindOpen = false }) {
                    FormKinds.forEach { (kind, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                onChange(row.copy(kind = kind))
                                kindOpen = false
                            },
                        )
                    }
                }
            }
        }
        when (row.kind) {
            FieldKind.Score -> NumberSlot("만점", row.scoreMax) { onChange(row.copy(scoreMax = it)) }
            FieldKind.Currency -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CurrencyUnits.forEach { unit ->
                    Text(
                        text = unit,
                        color = if (unit == row.unit) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (unit == row.unit) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { onChange(row.copy(unit = unit)) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            FieldKind.Table -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberSlot("행", row.rows) { onChange(row.copy(rows = it)) }
                NumberSlot("열", row.cols) { onChange(row.copy(cols = it)) }
            }
            else -> Unit
        }
    }
}

@Composable
internal fun NumberSlot(label: String, value: String, onValue: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        BasicTextField(
            value = value,
            onValueChange = { onValue(it.filter { char -> char.isDigit() }) },
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            modifier = Modifier
                .width(56.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

