package com.arch.sns.feature.graph

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.arch.sns.core.designsystem.ArchPaperLight
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ArchiveNo
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordDetail
import com.arch.sns.core.ui.RemoteImage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 기록 하나를 다른 SNS로(2026-11-18): 잡지 한 쪽 모양의 **이미지 카드**(4:5)를 만들어 공유 시트로 넘긴다.
 * 서버·링크 없이 PNG만. 카드는 다크 모드와 관계없이 밝은 종이(밖에서 보는 결과물이라 한 모양으로).
 */
@Composable
internal fun RecordShareDialog(graph: ConnectionGraph, block: GraphBlock, credit: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var busy by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 미리보기 그대로가 이미지가 된다.
            Box(
                Modifier.shadow(16.dp, RoundedCornerShape(6.dp)).drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
            ) { RecordShareCard(graph, block, credit) }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.width(320.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("취소", Paper.chip, Paper.ink, onDismiss, Modifier.weight(1f))
                Pill(if (busy) "만드는 중" else "공유하기", Paper.accentInk, Paper.white, {
                    if (busy) return@Pill
                    busy = true
                    scope.launch {
                        runCatching {
                            val bmp = layer.toImageBitmap().asAndroidBitmap()
                            shareBitmap(context, bmp, "arch_${block.id}")
                        }.onFailure { android.util.Log.w("ArchShare", "공유 이미지 실패", it) }
                        busy = false
                        onDismiss()
                    }
                }, Modifier.weight(1f))
            }
        }
    }
}

/** 카드(320 x 400dp, 4:5). 사진이 있으면 위에, 아래로 눈썹 글·타이틀·항목 넷·크레딧. */
@Composable
private fun RecordShareCard(graph: ConnectionGraph, block: GraphBlock, credit: String?) {
    val P = ArchPaperLight
    val kc = GraphColors.keyword(block.keyword)
    val archive = remember(graph, block.id) { ArchiveNo.label(graph, block) }
    val cells = remember(block) { RecordDetail.cells(block).take(4) }
    Column(
        Modifier.size(width = 320.dp, height = 400.dp).clip(RoundedCornerShape(6.dp)).background(P.bg)
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        block.cover?.let { cover ->
            RemoteImage(
                if (cover.startsWith("users/")) GraphWire.thumbOf(cover) else cover,
                Modifier.fillMaxWidth().height(if (cells.size > 2) 120.dp else 150.dp).clip(RoundedCornerShape(6.dp)),
                contentDescription = null,
            )
            Spacer(Modifier.height(14.dp))
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(P.ink))
        Spacer(Modifier.height(9.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(kc))
            Spacer(Modifier.width(6.dp))
            Text(
                block.keyword + (archive?.let { " — $it" } ?: ""),
                color = P.faint, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(RecordDetail.shortDate(block.createdAt), color = P.faint, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            block.title, color = P.ink, fontSize = 26.sp, lineHeight = 31.sp, fontFamily = SerifFamily, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (cells.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            cells.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    row.forEach { c ->
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            // URL(2026-11-20 다시): 위에 이름, 아래 호스트 아이콘(상세와 같게).
                            if (c.kind == "url") {
                                Text(c.key, color = P.faint, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                UrlHostIcon(c.field["value"].toString(), {}, size = 18, clickable = false, tint = P.ink)
                            } else {
                                Text(c.key, color = P.faint, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                // 체크(2026-11-20): 네/아니요 글자 대신 체크 상자.
                                if (c.kind == "check") {
                                    CheckBoxMark(GraphWire.checkOf(c.field["value"]), fill = P.ink, line = P.faint, mark = P.bg, size = 18.dp)
                                } else Text(
                                    c.text,
                                    color = P.ink, fontSize = 15.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))
        Spacer(Modifier.height(9.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (credit != null) Text("글 ${credit.removePrefix("@")}", color = P.faint, fontSize = 11.5.sp, fontStyle = FontStyle.Italic, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text("아치", color = P.ink, fontSize = 13.sp, fontFamily = SerifFamily, fontWeight = FontWeight.Bold)
            Text("  ARCHIVE", color = P.faint, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
        }
    }
}

/** PNG를 캐시 share/에 쓰고 공유 시트(다른 앱 고르기)를 연다. */
private suspend fun shareBitmap(context: Context, bmp: Bitmap, name: String) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        File(dir, "$name.png").also { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".share", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "공유하기").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
