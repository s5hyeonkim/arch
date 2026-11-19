package com.arch.sns.feature.graph

import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * 조용한 반응 효과(2026-11-18). 화려한 움직임 없이 짧게만.
 * 눌림: 누르는 동안 95%로 살짝 작아졌다가 돌아온다(90ms). 체인 맨 앞에 두고, 같은 [src]로 [pressClick].
 */
@Composable
internal fun Modifier.pressScale(src: MutableInteractionSource): Modifier {
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.95f else 1f, tween(90), label = "press")
    return this.graphicsLayer { scaleX = s; scaleY = s }
}

/** [pressScale]과 짝인 누르기(같은 interactionSource, 기본 물결). */
@Composable
internal fun Modifier.pressClick(src: MutableInteractionSource, enabled: Boolean = true, onClick: () -> Unit): Modifier =
    clickable(interactionSource = src, indication = LocalIndication.current, enabled = enabled, onClick = onClick)

/** 체크 상자 채움 정도(0~1): 160ms에 걸쳐 들어오고 나간다. */
@Composable
internal fun checkProgress(on: Boolean): Float =
    animateFloatAsState(if (on) 1f else 0f, tween(160), label = "check").value

/**
 * 두 손가락 벌리기·모으기(2026-11-18). 벌리면 [onOut], 모으면 [onIn]을 한 번. 손가락 하나는 건드리지 않아
 * 표 밀기·칸 누르기는 그대로이고, 두 손가락이 닿은 동안만 표가 밀리지 않게 막는다.
 */
@Composable
internal fun Modifier.pinchToggle(onOut: () -> Unit, onIn: () -> Unit): Modifier {
    val out = androidx.compose.runtime.rememberUpdatedState(onOut)
    val inn = androidx.compose.runtime.rememberUpdatedState(onIn)
    return pinchToggleRaw({ out.value() }, { inn.value() })
}

private fun Modifier.pinchToggleRaw(onOut: () -> Unit, onIn: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var start = 0f
        var fired = false
        while (true) {
            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val pressed = ev.changes.filter { it.pressed }
            if (pressed.isEmpty()) break
            if (pressed.size >= 2) {
                val d = (pressed[0].position - pressed[1].position).getDistance()
                if (start <= 0f) start = d
                else if (!fired && d / start > 1.35f) { fired = true; onOut() }
                else if (!fired && d / start < 0.72f) { fired = true; onIn() }
                pressed.forEach { it.consume() }
            } else {
                start = 0f
            }
        }
    }
}
