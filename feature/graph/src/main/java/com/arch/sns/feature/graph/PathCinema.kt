package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.CinemaHearts
import com.arch.sns.core.domain.graph.RecordCinema
import com.arch.sns.core.ui.RemoteImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

private val RecRed = Color(0xFFE53935)
private val HeartOn = Color(0xFFE5383B)
private val HeartOff = Color.White.copy(alpha = 0.85f)
private const val AutoMs = 3_500L

/**
 * 시네마(2026-11-23): 캠코더 감성 전체 화면. 사진 테이프, 오른쪽 아래 빨간 일시(● REC는 2026-11-24에 뺌).
 * 탭=일시정지/재개, 좌우 스와이프=이전·다음, 뒤로=닫기.
 * 공유 멤버 하트(2026-11-24): 사진당 인당 한 번. 왼쪽 아래 하트·수, 왼쪽 위 멤버 초대.
 * 진짜 전체 화면(2026-11-24): 따로 뜨는 창에서 상태바·하단 내비게이션 숨김.
 */
@Composable
internal fun PathCinema(
    frames: List<RecordCinema.Frame>,
    onClose: () -> Unit,
    hearts: Map<String, CinemaHearts.Stat> = emptyMap(),
    canHeart: Boolean = false,
    onToggleHeart: (String) -> Unit = {},
    canInvite: Boolean = false,
    onInvite: () -> Unit = {},
    /** 끝 화면 랭킹의 `@분류`(기록 id → 분류). */
    keywordOf: (String) -> String = { "" },
) {
    if (frames.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    /** 마지막 사진 다음(2026-11-24): 반복하지 않고 하트 랭킹. */
    var ended by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }
    val frame = frames[index.coerceIn(0, frames.lastIndex)]
    val heart = hearts[frame.photo]

    // 반복 재생 안 함(2026-11-24): 마지막 사진 다음은 끝 화면.
    LaunchedEffect(index, paused, frames.size, ended) {
        if (paused || ended) return@LaunchedEffect
        delay(AutoMs)
        if (index >= frames.lastIndex) ended = true else index += 1
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.DisposableEffect(Unit) {
            val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            if (window != null) {
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                    systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                }
            }
            onDispose { }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .semantics { contentDescription = "시네마" }
                .pointerInput(frames.size, index) {
                    var acc = 0f
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                acc < -80f -> if (index >= frames.lastIndex) ended = true else index += 1
                                acc > 80f -> index = (index - 1).coerceAtLeast(0)
                            }
                            acc = 0f
                        },
                        onDragCancel = { acc = 0f },
                        onHorizontalDrag = { _, dx -> acc += dx },
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { paused = !paused },
        ) {
            RemoteImage(
                path = frame.photo,
                contentDescription = frame.title,
                contentScale = ContentScale.Fit,
                // 사진은 아래 바 위까지만(2026-11-24): 하단 바 자리를 비워 둔다.
                modifier = Modifier.fillMaxSize().padding(bottom = CinemaBarH),
            )
            // 초대는 하단 바 `공유하기`로 옮김(2026-11-24).
            // 몇 번째는 하단 바 오른쪽으로 옮김(2026-11-24).
            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = CinemaBarH + 18.dp),
                horizontalAlignment = Alignment.End,
            ) {
                // `● REC`와 빨간 `일시정지`는 뺌(2026-11-24). 빨간 일시만 남김.
                Text(
                    RecordCinema.stamp(frame.at, zone),
                    color = RecRed,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }
            // 하트(2026-11-24 다시): 개수·쌓인 ♥ 대신, 사진이 나올 때 쌓인 만큼(8개까지) 하트가 버튼에서
            // 위로 통통 쏘아 올라갔다 떨어지며 사라진다. 멤버가 눌러 하트를 주면 하나 더 쏜다. 버튼은 ♡/♥ 하나.
            val count = heart?.count ?: 0
            val on = heart?.likedByMe == true
            var burstId by remember { mutableIntStateOf(0) }
            var burstN by remember { mutableIntStateOf(0) }
            LaunchedEffect(frame.photo) {
                delay(350)
                burstN = count.coerceAtMost(8)
                if (burstN > 0) burstId++
            }
            // 하단 바(2026-11-24): 사진 아래 따로 둔 띠(72dp). 왼쪽 하트(공유 시네마만, 아이콘), 오른쪽 공유하기와 몇 번째.
            // 바를 눌러도 일시정지되지 않는다. 하트는 바에서 사진 위로 통통 솟는다.
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(CinemaBarH)
                    .background(Color(0xFF0E0E10))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 하트(2026-11-24 다시): 공유 시네마(멤버)에서만. 아이콘만(♡ ↔ 빨간 ♥), 둥근 44dp.
                if (canHeart) {
                    Box {
                        HeartBurst(burstId, burstN, Modifier.align(Alignment.Center))
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (on) HeartOn.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (!on) { burstN = 1; burstId++ }
                                    onToggleHeart(frame.photo)
                                }
                                .semantics { contentDescription = if (on) "하트 취소, 하트 $count" else "하트 주기, 하트 $count" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (on) "♥" else "♡", color = if (on) HeartOn else HeartOff, fontSize = 22.sp)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                // 공유하기(2026-11-24): 이 시네마의 기록 모음을 함께 보기·하트 주기로 초대(공유 시트). 소유자(또는 아직 공유 전)만.
                if (canInvite) {
                    Row(
                        Modifier.height(40.dp).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.10f))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onInvite)
                            .padding(start = 12.dp, end = 14.dp)
                            .semantics { contentDescription = "시네마 공유하기" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(GraphIcons.People, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("공유하기", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    if (paused) "일시정지  ${index + 1} / ${frames.size}" else "${index + 1} / ${frames.size}",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 11.5.sp, fontFamily = FontFamily.Monospace,
                )
            }
            // 일시정지 상단 바(2026-11-24): 멈추면 위에서 내려온다. 왼쪽 나가기, 가운데 지금 사진 타이틀, 오른쪽 재생.
            androidx.compose.animation.AnimatedVisibility(
                visible = paused && !ended,
                enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220)) { -it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(180)) { -it } + androidx.compose.animation.fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.0f))))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClose).semantics { contentDescription = "시네마 나가기" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(GraphIcons.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)) }
                    Text(
                        frame.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable { paused = false }
                            .semantics { contentDescription = "다시 재생" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(GraphIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                }
            }
            if (ended) {
                CinemaEnd(
                    ranking = CinemaHearts.ranking(frames, hearts),
                    keywordOf = keywordOf,
                    onReplay = { index = 0; paused = false; ended = false },
                    onClose = onClose,
                )
            }
        }
    }
}

/**
 * 하트 쏘기(2026-11-24): [id]가 바뀔 때마다 [n]개를 120ms 간격으로 쏜다. 하나마다 1.1초:
 * 작게 튀어나와(통) 위로 솟았다가(포물선, 90~150dp) 떨어지며 흐려진다. 옆으로 조금씩 흩어진다.
 */
@Composable
private fun HeartBurst(id: Int, n: Int, modifier: Modifier = Modifier) {
    if (id == 0 || n <= 0) return
    val anims = remember(id) { List(n) { androidx.compose.animation.core.Animatable(0f) } }
    LaunchedEffect(id) {
        kotlinx.coroutines.coroutineScope {
            anims.forEachIndexed { i, a ->
                launch {
                    delay(i * 120L)
                    a.animateTo(1f, androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.LinearEasing))
                }
            }
        }
    }
    Box(modifier) {
        anims.forEachIndexed { i, a ->
            val t = a.value
            if (t <= 0f || t >= 1f) return@forEachIndexed
            val seed = (id * 31 + i * 17) % 7
            val height = 90f + seed * 10f
            val drift = (seed - 3) * 7f
            Text(
                "♥", color = HeartOn, fontSize = 18.sp,
                modifier = Modifier.graphicsLayer {
                    // 위로 솟았다 떨어지기: 4t(1−t) 포물선. 처음 15%는 0.5→1.15→1로 튀어나오기.
                    translationY = -(4f * t * (1f - t)) * height * density
                    translationX = drift * t * density
                    val pop = when {
                        t < 0.08f -> 0.5f + (t / 0.08f) * 0.65f
                        t < 0.15f -> 1.15f - ((t - 0.08f) / 0.07f) * 0.15f
                        else -> 1f
                    }
                    scaleX = pop; scaleY = pop
                    alpha = if (t > 0.65f) ((1f - t) / 0.35f).coerceIn(0f, 1f) else 1f
                },
            )
        }
    }
}

/**
 * 시네마 끝 화면(2026-11-24): 검은 바탕 가운데 `하트 랭킹`, 기록마다 하트 합 많은 5개.
 * 줄: 순위(1·2·3은 메달 색), 분류 색 `@분류` 알약, 타이틀, 오른쪽 빨간 ♥와 수. 아래 [다시 보기]·[닫기].
 * 하트가 하나도 없으면 `아직 하트가 없어요`.
 */
@Composable
private fun CinemaEnd(
    ranking: List<CinemaHearts.Rank>,
    keywordOf: (String) -> String,
    onReplay: () -> Unit,
    onClose: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 28.dp).widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("● END", color = RecRed, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(10.dp))
            Text("하트 랭킹", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = com.arch.sns.core.designsystem.SerifFamily)
            Spacer(Modifier.height(20.dp))
            if (ranking.isEmpty()) {
                Text("아직 하트가 없어요", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
            }
            ranking.forEachIndexed { i, r ->
                val kw = keywordOf(r.blockId)
                val kc = GraphColors.keyword(kw)
                val medal = when (i) {
                    0 -> com.arch.sns.core.designsystem.ArchColors.medalGold
                    1 -> com.arch.sns.core.designsystem.ArchColors.medalSilver
                    2 -> com.arch.sns.core.designsystem.ArchColors.medalBronze
                    else -> Color.White.copy(alpha = 0.5f)
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        .semantics { contentDescription = "${i + 1}위 @$kw ${r.title}, 하트 ${r.hearts}" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${i + 1}", color = medal, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.width(28.dp))
                    if (kw.isNotBlank()) {
                        Text(
                            "@$kw", color = com.arch.sns.core.designsystem.ArchPaper.onKeyword, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(kc).padding(horizontal = 7.dp, vertical = 1.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        r.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Text("♥ ${r.hearts}", color = HeartOn, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "다시 보기", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onReplay)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                )
                Text(
                    "닫기", color = com.arch.sns.core.designsystem.ArchColors.accentInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(com.arch.sns.core.designsystem.ArchColors.accent).clickable(onClick = onClose)
                        .padding(horizontal = 28.dp, vertical = 12.dp),
                )
            }
        }
    }
}

/** 시네마 하단 바 높이(2026-11-24). 사진은 이 위까지. */
private val CinemaBarH = 72.dp
