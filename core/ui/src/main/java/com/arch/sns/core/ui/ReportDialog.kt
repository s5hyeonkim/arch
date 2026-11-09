package com.arch.sns.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.arch.sns.core.model.ReportReason

@Composable
fun ReportDialog(
    onDismiss: () -> Unit,
    onSubmit: (ReportReason, String) -> Unit,
) {
    var reason by remember { mutableStateOf<ReportReason?>(null) }
    var note by remember { mutableStateOf("") }
    val ready = reason != null && (reason != ReportReason.Other || note.isNotBlank())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("신고") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "같은 대상은 한 번만 신고할 수 있고, 신고한 뒤에는 나에게 보이지 않습니다.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
                ReportReason.entries.forEach { item ->
                    TextButton(
                        onClick = { reason = item },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (reason == item) "● ${item.label}" else item.label,
                            modifier = Modifier.fillMaxWidth(),
                            fontWeight = if (reason == item) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
                if (reason == ReportReason.Other) {
                    BasicTextField(
                        value = note,
                        onValueChange = { note = it.take(200) },
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (note.isEmpty()) {
                                Text("사유", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                            }
                            inner()
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { reason?.let { onSubmit(it, note.trim()) } },
                enabled = ready,
            ) { Text("신고") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        },
    )
}

@Composable
fun AppealDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("이의 제기") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "한 번만 낼 수 있습니다. 운영자가 7일 안에 답합니다.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(200) },
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (text.isEmpty()) {
                            Text("내용", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                        }
                        inner()
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(text.trim()) }, enabled = text.isNotBlank()) { Text("보내기") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        },
    )
}
