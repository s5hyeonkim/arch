package com.arch.sns

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.data.CrashReports
import com.arch.sns.core.designsystem.ArchPaper
import kotlinx.coroutines.launch
import java.io.File

/**
 * 지난번에 앱이 꺼졌으면(2026-11-17, 2026-12-01 다시) 다음에 켤 때 앱 창(지우기 창과 같은 결)으로 알린다.
 * 종이 카드: 빨간 옅은 동그라미에 `!`, 제목 `앱 오류 보고`, `지난번에 이 오류로 앱이 멈췄어요`,
 * 오류 칸에는 **오류 이름만**(`IllegalStateException`, 아래 메시지 두 줄까지). 스택은 보이지 않는다.
 * 아래 [취소](옅은 회색, 지우고 닫기)·[보고하기](진한 하늘 채움): 서버 `crashReports`로 보내고 닫는다.
 * 서버로 못 보내면(기기 모드·로그인 전·실패) 안드로이드 공유 창으로 전체 내용을 넘긴다.
 */
@Composable
fun CrashReport() {
    val context = LocalContext.current
    val file = remember { File(context.filesDir, ArchApp.CRASH_FILE) }
    var text by remember { mutableStateOf(runCatching { if (file.exists()) file.readText() else null }.getOrNull()) }
    var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val t = text ?: return
    val h = remember(t) { CrashReports.headline(t) }
    fun close() { runCatching { file.delete() }; text = null }
    Dialog(onDismissRequest = {}) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ArchPaper.bg)
                .padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(ArchPaper.dangerSoft), contentAlignment = Alignment.Center) {
                Text("!", color = ArchPaper.error, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Text("앱 오류 보고", color = ArchPaper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("지난번에 이 오류로 앱이 멈췄어요", color = ArchPaper.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ArchPaper.white)
                    .border(1.dp, ArchPaper.border, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(h.name, color = ArchPaper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (h.message.isNotEmpty()) {
                    Text(h.message, color = ArchPaper.sub, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Text(
                "보고하면 고치는 데 도움이 돼요", color = ArchPaper.sub, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp, bottom = 14.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(ArchPaper.chip).clickable(enabled = !sending) { close() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("취소", color = ArchPaper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(ArchPaper.accentInk)
                        .clickable(enabled = !sending) {
                            sending = true
                            scope.launch {
                                val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
                                val ok = CrashReports.send(t, version, "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}", android.os.Build.VERSION.SDK_INT)
                                if (!ok) {
                                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_SUBJECT, "아치 오류 보고")
                                        putExtra(android.content.Intent.EXTRA_TEXT, t.take(20_000))
                                    }
                                    runCatching { context.startActivity(android.content.Intent.createChooser(send, "오류 보고").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                sending = false
                                close()
                            }
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(if (sending) "보내는 중" else "보고하기", color = ArchPaper.onInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
