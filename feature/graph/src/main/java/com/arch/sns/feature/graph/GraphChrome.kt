package com.arch.sns.feature.graph

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.domain.graph.GraphRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min

/** + 메뉴 한 줄: 왼쪽 둥근 네모 기호, 이름(굵게)과 설명(작게). [strong]이면 기호를 하늘색으로 채운다. */
@Composable
internal fun AddMenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, strong: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp).then(if (enabled) Modifier else Modifier.alpha(0.4f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(if (strong) Paper.accent else Paper.chip),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = if (strong) Paper.accentInk else Paper.ink, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Paper.sub, fontSize = 11.5.sp)
        }
    }
}

/** 지우기 알림 띠: 지우는 중(흐르는 막대), 지웠어요(✓, 2초 뒤 사라짐), 지우지 못했어요(붉은 !, 3.5초 뒤 사라짐). */
@Composable
internal fun DeleteNoteBar(note: DeleteNote, onGone: () -> Unit, modifier: Modifier) {
    var showRunning by remember(note) { mutableStateOf(false) }
    LaunchedEffect(note) {
        when (note.step) {
            DeleteNote.Step.Running -> { delay(700); showRunning = true }
            DeleteNote.Step.Done -> { delay(2000); onGone() }
            DeleteNote.Step.Failed -> { delay(3500); onGone() }
        }
    }
    if (note.step == DeleteNote.Step.Running && !showRunning) return
    // 서버 알림과 같은 모양(2026-11-18): 지우는 중·지웠어요는 검은 pill, 실패는 흰 카드에 빨간 `!`.
    if (note.step == DeleteNote.Step.Failed) {
        Row(
            modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(Paper.white)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(20.dp).clip(CircleShape).background(Paper.error), contentAlignment = Alignment.Center) {
                Text("!", color = Paper.white, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Text(note.text, color = Paper.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
        }
        return
    }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.shadow(8.dp, RoundedCornerShape(999.dp)).clip(RoundedCornerShape(999.dp)).background(Paper.ink)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (note.step == DeleteNote.Step.Running) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(14.dp), color = Paper.accent, strokeWidth = 2.dp, trackColor = GraphColors.label.copy(alpha = 0.15f),
                )
            } else {
                Text("✓", color = Paper.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Text(note.text, color = Paper.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun ViewButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    on: Boolean,
    onClick: () -> Unit,
    /** 전체 지도에서는 아래 점을 두지 않음(2026-11-18). */
    showDot: Boolean = true,
) {
    // 2026-11-15: 배경 없는 아이콘(누르는 영역은 원 전체). 켜지면 하늘색(+ 아래 점, showDot일 때).
    // 2026-11-17: 길 찾기 버튼과 같은 크기(36dp, 기호는 보이는 크기를 맞춘 GraphIcons.toolSize).
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) Paper.accent else GraphColors.label.copy(alpha = 0.8f), modifier = Modifier.size(GraphIcons.toolSize(icon).dp))
        if (on && showDot) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(4.dp).clip(CircleShape).background(Paper.accent))
    }
}

@Composable
internal fun Hud(text: String, modifier: Modifier) {
    Text(
        text,
        color = GraphColors.muted,
        fontSize = 11.5.sp,
        modifier = modifier.padding(12.dp).navigationBarsPadding().clip(RoundedCornerShape(999.dp)).background(GraphColors.canvas.copy(alpha = 0.8f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * 바로 뜨는 알림 묶음(2026-11-17, 기록에 남지 않음). 성공: 먹색 pill에 ✓와 글(3초 뒤 사라짐).
 * 실패: 흰 카드에 빨간 느낌표와 글, 오른쪽 `다시 시도`. 카드를 누르면 닫힌다(× 없음).
 */
@Composable
internal fun NoticeStack(notices: List<ServerTasks.Notice>, onClose: (Long) -> Unit, modifier: Modifier = Modifier, saving: Boolean = false) {
    Column(modifier.statusBarsPadding().padding(top = 56.dp, start = 16.dp, end = 16.dp).widthIn(max = 480.dp).zIndex(20f), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // 저장 중(12-08): 완료 알림과 같은 먹색 알약에 글자와 흐르는 가는 막대. 끝나면 사라지고 `저장 완료!`.
        androidx.compose.animation.AnimatedVisibility(
            visible = saving,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(120)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
        ) {
            Column(
                Modifier.shadow(8.dp, RoundedCornerShape(999.dp)).clip(RoundedCornerShape(999.dp)).background(Paper.ink)
                    .padding(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 8.dp)
                    .semantics { contentDescription = "저장하는 중이에요" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("저장하는 중이에요", color = Paper.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier.width(120.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = Paper.accent,
                    trackColor = Paper.white.copy(alpha = 0.18f),
                )
            }
        }
        notices.forEach { n ->
            androidx.compose.runtime.key(n.id) {
                if (n.ok) {
                    Row(
                        Modifier.shadow(8.dp, RoundedCornerShape(999.dp)).clip(RoundedCornerShape(999.dp)).background(Paper.ink)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .semantics { contentDescription = n.text },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("✓", color = Paper.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(n.text, color = Paper.white, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    // × 없음(2026-11-17): `다시 시도`를 누르거나, 카드를 누르면 닫힌다.
                    Row(
                        Modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(Paper.white)
                            .clickable { onClose(n.id) }
                            .semantics { contentDescription = n.text + ", 누르면 닫기" }
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(20.dp).clip(CircleShape).background(Paper.error), contentAlignment = Alignment.Center) {
                            Text("!", color = Paper.white, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(n.text, color = Paper.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        // 다시 시도(2026-11-17): 같은 내용으로 다시 보낸다. 누르면 이 알림은 닫힌다.
                        n.retry?.let { again ->
                            Text(
                                "다시 시도",
                                color = Paper.accentInk,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(999.dp)).background(Paper.accent)
                                    .clickable { onClose(n.id); again() }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
