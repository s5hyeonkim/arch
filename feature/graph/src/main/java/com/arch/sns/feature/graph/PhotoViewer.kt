package com.arch.sns.feature.graph

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arch.sns.core.ui.RemoteImage

/**
 * 사진 크게 보기(2026-11-19): 어두운 막 위, 화면 가로 80%·세로 80% 상자 안에 비율 그대로(작은 쪽에 맞춤). 여럿이면 옆으로 넘김(`1 / 3`).
 * 두 손가락으로 벌려 4배까지 확대, 확대한 채로 끌어 옮김, 두 번 누르면 2배 ↔ 원래. 확대 안 했을 때 한 번 누르거나 ×면 닫힘.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhotoViewer(photos: List<String>, start: Int = 0, title: String? = null, onClose: () -> Unit) {
    if (photos.isEmpty()) return
    val pager = rememberPagerState(initialPage = start.coerceIn(0, photos.size - 1)) { photos.size }
    var zoomed by remember { mutableStateOf(false) }
    // 전체 화면이 아니라 지금 화면의 80%(가로 80%와 세로 80% 중 작은 쪽에 맞춤) 안에서 비율 유지(2026-11-19).
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = { if (!zoomed) onClose() },
            ),
            contentAlignment = Alignment.Center,
        ) {
            val boxW = maxWidth * 0.8f
            val boxH = maxHeight * 0.8f
            androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(boxW, boxH)) {
                    HorizontalPager(state = pager, userScrollEnabled = !zoomed, modifier = Modifier.fillMaxSize()) { i ->
                        ZoomPhoto(photos[i], onZoom = { zoomed = it }, onTap = onClose)
                    }
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(40.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClose).semantics { contentDescription = "닫기" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(GraphIcons.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
                if (title != null || photos.size > 1) {
                    Text(
                        listOfNotNull(title, if (photos.size > 1) "${pager.currentPage + 1} / ${photos.size}" else null).joinToString("   "),
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 10.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(999.dp)).background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomPhoto(path: String, onZoom: (Boolean) -> Unit, onTap: () -> Unit) {
    var scale by remember(path) { mutableFloatStateOf(1f) }
    var offset by remember(path) { mutableStateOf(Offset.Zero) }
    fun set(s: Float, o: Offset) {
        scale = s.coerceIn(1f, 4f)
        offset = if (scale <= 1.01f) Offset.Zero else o
        onZoom(scale > 1.01f)
    }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(path) {
                detectTapGestures(
                    onDoubleTap = { if (scale > 1.01f) set(1f, Offset.Zero) else set(2f, Offset.Zero) },
                    onTap = { if (scale <= 1.01f) onTap() },
                )
            }
            .pointerInput(path) {
                // 두 손가락이거나 이미 확대했을 때만 확대·옮기기를 먹는다. 아니면 옆 사진 넘기기에 넘긴다.
                val bounds = size
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val pressed = ev.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2 || scale > 1.01f) {
                            val zoom = ev.calculateZoom()
                            val pan = ev.calculatePan()
                            val s = scale * zoom
                            val maxX = bounds.width * (s - 1f) / 2f
                            val maxY = bounds.height * (s - 1f) / 2f
                            val o = offset + pan
                            set(s, Offset(o.x.coerceIn(-maxX.coerceAtLeast(0f), maxX.coerceAtLeast(0f)), o.y.coerceIn(-maxY.coerceAtLeast(0f), maxY.coerceAtLeast(0f))))
                            ev.changes.forEach { it.consume() }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        RemoteImage(
            path,
            Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
            contentDescription = "사진",
            contentScale = ContentScale.Fit,
            bare = true,
        )
    }
}
