package com.arch.sns

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/**
 * 지난번에 앱이 꺼졌으면(2026-11-17, 개발용) 그 이유(스택)를 창으로 보여 준다. 복사해 전달할 수 있다. 닫으면 지운다.
 */
@Composable
fun CrashReport() {
    val context = LocalContext.current
    val file = remember { File(context.filesDir, ArchApp.CRASH_FILE) }
    var text by remember { mutableStateOf(runCatching { if (file.exists()) file.readText() else null }.getOrNull()) }
    val clipboard = LocalClipboardManager.current
    val t = text ?: return
    AlertDialog(
        onDismissRequest = {},
        title = { Text("지난번에 앱이 꺼진 이유") },
        text = {
            SelectionContainer {
                Text(
                    t.take(6000),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = { TextButton(onClick = { clipboard.setText(AnnotatedString(t)) }) { Text("복사") } },
        dismissButton = { TextButton(onClick = { runCatching { file.delete() }; text = null }) { Text("닫기") } },
    )
}
