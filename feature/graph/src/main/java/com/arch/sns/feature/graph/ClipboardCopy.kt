package com.arch.sns.feature.graph

import android.content.ClipData
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch

/** 글을 클립보드에 넣는 함수. 새 클립보드 API(LocalClipboard)는 suspend라서 코루틴 범위를 함께 쥔다. */
@Composable
internal fun rememberCopyText(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) {
        { text: String -> scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("", text))) } }
    }
}
