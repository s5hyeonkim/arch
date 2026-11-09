package com.arch.sns.feature.post

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.model.FieldForm

/**
 * 글 상세에서 블록 칸 구성을 내 양식으로 저장.
 * 같은 키워드가 있으면 덮어쓰기 / 키만 더하기를 고른다.
 */
@Composable
internal fun SaveTemplateSheet(
    initialKeyword: String,
    fields: List<FieldForm>,
    alreadyExists: Boolean,
    onDismiss: () -> Unit,
    onSave: (keyword: String) -> Unit,
    onAbsorb: (keyword: String) -> Unit,
) {
    var keyword by remember(initialKeyword) { mutableStateOf(initialKeyword) }
    val trimmed = keyword.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (alreadyExists) "이미 있는 양식" else "양식으로 저장",
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (alreadyExists) {
                        "같은 키워드 양식이 있습니다. 이름을 바꾸거나, 없는 키만 더할 수 있습니다."
                    } else {
                        "키워드 이름을 정하면 다음 글에서 이 칸 구성이 채워집니다."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
                BasicTextField(
                    value = keyword,
                    onValueChange = { keyword = it.take(20) },
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    decorationBox = { inner ->
                        Column {
                            Text("@", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            inner()
                        }
                    },
                )
                fields.forEach { field ->
                    Text(
                        text = "#${field.key} · ${field.typeLabel}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            if (alreadyExists && trimmed == initialKeyword) {
                TextButton(onClick = { onAbsorb(trimmed) }, enabled = trimmed.isNotBlank()) {
                    Text("키만 더하기")
                }
            } else {
                TextButton(onClick = { onSave(trimmed) }, enabled = trimmed.isNotBlank()) {
                    Text(if (alreadyExists) "새 이름으로 저장" else "저장")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        },
    )
}
