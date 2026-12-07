package com.arch.sns.feature.graph

import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.CinemaHearts
import com.arch.sns.core.domain.graph.RecordCinema
import com.arch.sns.core.ui.RemoteImage
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

private val RecRed = Color(0xFFE53935)
private val HeartOn = Color(0xFFE5383B)
private val HeartOff = Color.White.copy(alpha = 0.85f)
/** 자막·타이틀 크림색(2026-12-01). */
private val Cream = Color(0xFFF4E9C8)
/** 위 검은 띠(시네마스코프)와 아래 자막 칸 높이. 사진은 그 사이. */
private val LetterTop = 64.dp
private val CaptionH = 150.dp

/** 미리 받아 둘 사진 수(2026-12-04). */

private enum class CinemaPhase { Play, Credits, Map, Ranking, End }

/**
 * 시네마 B 영화 자막(2026-12-01, 명세 graph-screen.md `시네마`).
 * 오프닝 → 사진(날이 바뀌면 장 카드) → 엔딩 크레딧 → 장소 순번 지도 → 하트 랭킹(공유 멤버).
 * 재생 중에는 사진·자막만. 탭 = 멈춤/재생(가운데 기호가 잠깐), 멈추면 위 진행 막대(사진마다 한 칸)와 위·아래 줄.
 * 좌우로 밀면 다음·이전. 진짜 전체 화면(상태바·내비게이션 숨김).
 */
@Composable
internal fun PathCinema(
    graph: com.arch.sns.core.domain.graph.ConnectionGraph,
    frames: List<RecordCinema.Frame>,
    title: String,
    onClose: () -> Unit,
    hearts: Map<String, CinemaHearts.Stat> = emptyMap(),
    canHeart: Boolean = false,
    onToggleHeart: (String) -> Unit = {},
    canInvite: Boolean = false,
    onInvite: () -> Unit = {},
    /** 끝 화면 랭킹의 `@분류`(기록 id → 분류). */
    keywordOf: (String) -> String = { "" },
    /** 크레딧의 기록한 사람 이름(uid → 이름). */
    writerName: (String) -> String = { it },
    /** 멈춤 위 `기록 보기`: 그 기록 상세(기록 id, 지금 장면). 상세를 닫으면 그 장면에서 다시 연다. */
    onOpenRecord: (String, Int) -> Unit = { _, _ -> },
    /** 이 장면에서 멈춘 채 시작(상세에서 돌아올 때). 0이면 오프닝부터 재생. */
    startScene: Int = 0,
) {
    if (frames.isEmpty()) return
    val zone = remember { ZoneId.systemDefault() }
    val scenes = remember(frames, title) { RecordCinema.scenes(graph, frames, title, zone) }
    val credits = remember(frames) { RecordCinema.credits(graph, frames) }
    val durations = remember(scenes) { scenes.map { RecordCinema.durationMs(it, frames) } }
    val total = remember(durations) { durations.sum() }
    var sceneIdx by remember { mutableIntStateOf(startScene.coerceIn(0, (scenes.size - 1).coerceAtLeast(0))) }
    var paused by remember { mutableStateOf(startScene > 0) }
    var phase by remember { mutableStateOf(CinemaPhase.Play) }
    /** 가운데 기호(멈춤 true, 재생 false)를 잠깐. 처음 열 때는 없음(오프닝을 가리지 않게, 2026-12-01). */
    var flashPause by remember { mutableStateOf(false) }
    var flashId by remember { mutableIntStateOf(0) }
    var flashOn by remember { mutableStateOf(false) }
    LaunchedEffect(flashId) { if (flashId == 0) return@LaunchedEffect; flashOn = true; delay(800); flashOn = false }
    val scene = scenes[sceneIdx.coerceIn(0, scenes.lastIndex)]
    val progress = remember(sceneIdx) { androidx.compose.animation.core.Animatable(0f) }
    fun next() {
        if (sceneIdx >= scenes.lastIndex) phase = CinemaPhase.Credits else sceneIdx += 1
    }
    /** 이전 사진으로. 첫 사진에서는 그대로(오프닝·장 카드로 돌아가지 않음, 2026-12-01). */
    fun prev() {
        var i = sceneIdx - 1
        while (i >= 0 && scenes[i] !is RecordCinema.Scene.Photo) i--
        if (i >= 0) sceneIdx = i
    }
    // 준비(12-07): 사진을 **모두** 받을 때까지 "영상을 준비 중이에요"와 진행 막대. 시간 제한 없음
    // (끊으면 받던 사진이 빠졌다). 못 받은 사진(없는 파일)도 한 장으로 센다. 받는 건 4장씩 동시에.
    val context = androidx.compose.ui.platform.LocalContext.current
    var ready by remember { mutableStateOf(startScene > 0) }
    val first = remember(frames) { frames.map { it.photo }.distinct() }
    var loaded by remember(frames) { mutableIntStateOf(0) }
    LaunchedEffect(frames) {
        if (ready) return@LaunchedEffect
        val gate = kotlinx.coroutines.sync.Semaphore(4)
        kotlinx.coroutines.coroutineScope {
            first.map { p -> async { gate.acquire(); try { com.arch.sns.core.ui.prefetchRemoteImage(context, p) } finally { gate.release() }; loaded++ } }.forEach { it.await() }
        }
        // 막대가 끝까지 차는 걸 보여 준 뒤 시작(12-07).
        delay(650)
        ready = true
    }
    LaunchedEffect(sceneIdx, paused, phase, ready) {
        if (paused || phase != CinemaPhase.Play) return@LaunchedEffect
        if (!ready && scenes[sceneIdx] is RecordCinema.Scene.Opening) return@LaunchedEffect
        val dur = durations[sceneIdx]
        val left = ((1f - progress.value) * dur).toInt().coerceAtLeast(1)
        progress.animateTo(1f, androidx.compose.animation.core.tween(left, easing = androidx.compose.animation.core.LinearEasing))
        next()
    }
    val photoIdx = (scene as? RecordCinema.Scene.Photo)?.index
        ?: scenes.drop(sceneIdx).filterIsInstance<RecordCinema.Scene.Photo>().firstOrNull()?.index ?: frames.lastIndex
    val frame = frames[photoIdx.coerceIn(0, frames.lastIndex)]
    val heart = hearts[frame.photo]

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
                .pointerInput(scenes.size, sceneIdx, phase, ready) {
                    // 준비 중에는 넘기기·멈춤 없음(12-07): 눌러 둔 멈춤이 시작을 막았다.
                    if (phase != CinemaPhase.Play || !ready) return@pointerInput
                    var acc = 0f
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                acc < -80f -> next()
                                acc > 80f -> prev()
                            }
                            acc = 0f
                        },
                        onDragCancel = { acc = 0f },
                        onHorizontalDrag = { _, dx -> acc += dx },
                    )
                }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (phase == CinemaPhase.Play && ready) { paused = !paused; flashPause = paused; flashId++ }
                },
        ) {
            when {
                !ready -> PreparingCard(loaded, first.size)
                scene is RecordCinema.Scene.Opening -> OpeningCard(scene)
                scene is RecordCinema.Scene.Chapter -> ChapterCard(scene)
                scene is RecordCinema.Scene.Photo -> PhotoScene(frame, zone)
            }
            // 하트 쏘기(공유 멤버): 버튼이 숨어 있어도 왼쪽 아래에서 솟는다.
            val count = heart?.count ?: 0
            val on = heart?.likedByMe == true
            var burstId by remember { mutableIntStateOf(0) }
            var burstN by remember { mutableIntStateOf(0) }
            LaunchedEffect(frame.photo, scene is RecordCinema.Scene.Photo) {
                if (scene !is RecordCinema.Scene.Photo) return@LaunchedEffect
                delay(350)
                burstN = count.coerceAtMost(8)
                if (burstN > 0) burstId++
            }
            if (canHeart) HeartBurst(burstId, burstN, Modifier.align(Alignment.BottomStart).padding(start = 38.dp, bottom = 30.dp))
            // 가운데 멈춤·재생 기호(잠깐 떴다 사라짐).
            androidx.compose.animation.AnimatedVisibility(
                visible = flashOn && phase == CinemaPhase.Play,
                enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(120)) + androidx.compose.animation.scaleIn(initialScale = 0.8f),
                exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(300)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (flashPause) GraphIcons.Pause else GraphIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp)) }
            }
            // 멈춤 위: 진행 막대(사진마다 한 칸) + 나가기 · 타이틀 · 기록 보기.
            androidx.compose.animation.AnimatedVisibility(
                visible = paused && phase == CinemaPhase.Play,
                enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220)) { -it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(180)) { -it } + androidx.compose.animation.fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.0f))))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 22.dp),
                ) {
                    SegmentBars(frames.size, photoIdx, if (scene is RecordCinema.Scene.Photo) progress.value else 0f)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                        Text(
                            "기록 보기", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.16f))
                                .clickable { onOpenRecord(frame.blockId, sceneIdx) }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                                .semantics { contentDescription = "${frame.title} 기록 보기" },
                        )
                    }
                }
            }
            // 멈춤 아래: 하트·공유 기호(왼쪽), 시간(맨 오른쪽).
            androidx.compose.animation.AnimatedVisibility(
                visible = paused && phase == CinemaPhase.Play,
                enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220)) { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(180)) { it } + androidx.compose.animation.fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.0f), Color.Black.copy(alpha = 0.85f))))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canHeart) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .background(if (on) HeartOn.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
                                .clickable {
                                    if (!on) { burstN = 1; burstId++ }
                                    onToggleHeart(frame.photo)
                                }
                                .semantics { contentDescription = if (on) "하트 취소, 하트 $count" else "하트 주기, 하트 $count" },
                            contentAlignment = Alignment.Center,
                        ) { Text(if (on) "♥" else "♡", color = if (on) HeartOn else HeartOff, fontSize = 22.sp) }
                        Spacer(Modifier.width(8.dp))
                    }
                    if (canInvite) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable(onClick = onInvite)
                                .semantics { contentDescription = "시네마 공유하기" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(GraphIcons.ShareOut, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp)) }
                    }
                    Spacer(Modifier.weight(1f))
                    val elapsed = durations.take(sceneIdx).sum() + (progress.value * durations[sceneIdx]).toLong()
                    Text(
                        "${RecordCinema.clock(elapsed)} / ${RecordCinema.clock(total)}",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                    )
                }
            }
            val replay: () -> Unit = { sceneIdx = 0; paused = false; phase = CinemaPhase.Play }
            when (phase) {
                CinemaPhase.Play -> Unit
                CinemaPhase.Credits -> CinemaCredits(credits, writerName) {
                    phase = when {
                        credits.pins.isNotEmpty() -> CinemaPhase.Map
                        canHeart -> CinemaPhase.Ranking
                        else -> CinemaPhase.End
                    }
                }
                CinemaPhase.Map, CinemaPhase.End -> CinemaMapEnd(
                    title, credits.pins, onReplay = replay, onClose = onClose,
                    // 공유 멤버는 [하트 랭킹 ›]으로 넘어간다(저절로 넘기지 않음, 2026-12-01).
                    onRanking = if (canHeart) ({ phase = CinemaPhase.Ranking }) else null,
                )
                CinemaPhase.Ranking -> CinemaEnd(
                    ranking = CinemaHearts.ranking(frames, hearts),
                    keywordOf = keywordOf,
                    onReplay = replay,
                    onClose = onClose,
                )
            }
        }
    }
}

/** 준비 화면(12-07): 검은 바탕 가운데 한 줄과 진행 막대(받은 사진 / 받을 사진). */
@Composable
private fun PreparingCard(done: Int, total: Int) {
    val shown by androidx.compose.animation.core.animateFloatAsState(
        if (total == 0) 1f else done.toFloat() / total,
        androidx.compose.animation.core.tween(300),
        label = "prep",
    )
    Column(
        Modifier.fillMaxSize().padding(horizontal = 64.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("영상을 준비 중이에요", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))
        androidx.compose.material3.LinearProgressIndicator(
            progress = { shown },
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = Cream,
            trackColor = Color.White.copy(alpha = 0.15f),
            drawStopIndicator = {},
        )
    }
}

/** 오프닝(2.5초): `ARCH CINEMA`, 명조 크림 타이틀, 기간, 사진·기록 수. */
@Composable
private fun OpeningCard(o: RecordCinema.Scene.Opening) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("ARCH CINEMA", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        Spacer(Modifier.height(14.dp))
        Text(
            o.title, color = Cream, fontSize = 30.sp, lineHeight = 38.sp, fontFamily = com.arch.sns.core.designsystem.SerifFamily,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(periodText(o.from, o.to), color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
        Text("사진 ${o.photos}장  기록 ${o.records}개", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 4.dp))
    }
}

private fun periodText(a: java.time.LocalDate, b: java.time.LocalDate): String = when {
    a == b -> "${a.year}년 ${a.monthValue}월 ${a.dayOfMonth}일"
    a.year == b.year && a.month == b.month -> "${a.year}년 ${a.monthValue}월 ${a.dayOfMonth}일 ~ ${b.dayOfMonth}일"
    a.year == b.year -> "${a.year}년 ${a.monthValue}월 ${a.dayOfMonth}일 ~ ${b.monthValue}월 ${b.dayOfMonth}일"
    else -> "${a.year}년 ${a.monthValue}월 ${a.dayOfMonth}일 ~ ${b.year}년 ${b.monthValue}월 ${b.dayOfMonth}일"
}

private val WeekKo = listOf("월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일")

/** 장 카드(2초): `DAY 2`(빨강), 명조 `4월 3일 금요일`, `사쿄구에서`. */
@Composable
private fun ChapterCard(c: RecordCinema.Scene.Chapter) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        c.day?.let { Text("DAY $it", color = RecRed, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp) }
        Spacer(Modifier.height(10.dp))
        Text(
            "${c.date.monthValue}월 ${c.date.dayOfMonth}일 ${WeekKo[c.date.dayOfWeek.value - 1]}",
            color = Cream, fontSize = 24.sp, fontFamily = com.arch.sns.core.designsystem.SerifFamily,
        )
        c.area?.let { Text("${it}에서", color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/**
 * 사진 장면(2026-12-01 다시): 위 검은 띠, 사진(Fit, 확대 없이 다음 사진과 0.6초 겹쳐 바뀜),
 * 아래 자막 칸 가운데에 자막(명조 크림 두 줄)과 `타이틀  @분류`, 자막 칸 오른쪽 아래 구석에 빨간 일시(캠코더).
 */
@Composable
private fun PhotoScene(frame: RecordCinema.Frame, zone: ZoneId) {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(LetterTop))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            androidx.compose.animation.Crossfade(targetState = frame.photo, animationSpec = androidx.compose.animation.core.tween(600), label = "cinema") { photo ->
                RemoteImage(
                    path = photo,
                    contentDescription = frame.title,
                    contentScale = ContentScale.Fit,
                    // 바탕 없이(12-04): 받는 동안 흰 바탕 대신 검은 화면.
                    bare = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(CaptionH)) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 28.dp).padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                frame.caption?.let {
                    Text(
                        it, color = Cream, fontSize = 16.sp, lineHeight = 25.sp, fontFamily = com.arch.sns.core.designsystem.SerifFamily,
                        maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    if (frame.keyword.isNotBlank()) "${frame.title}  @${frame.keyword}" else frame.title,
                    color = Color.White.copy(alpha = if (frame.caption == null) 0.85f else 0.55f),
                    fontSize = if (frame.caption == null) 15.sp else 12.sp,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            Text(
                RecordCinema.stamp(frame.at, zone), color = RecRed, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 14.dp),
            )
        }
    }
}

/** 진행 막대(멈췄을 때만): 사진마다 한 칸(60장 넘으면 한 줄). 지난 칸은 흰색, 지금 칸은 [part]만큼. */
@Composable
private fun SegmentBars(n: Int, current: Int, part: Float) {
    val dim = Color.White.copy(alpha = 0.3f)
    if (n > 60) {
        val f = ((current + part) / n).coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(dim)) {
            Box(Modifier.fillMaxWidth(f).height(3.dp).background(Color.White))
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(n) { i ->
            val f = when { i < current -> 1f; i == current -> part.coerceIn(0f, 1f); else -> 0f }
            Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(dim)) {
                Box(Modifier.fillMaxWidth(f).height(3.dp).background(Color.White))
            }
        }
    }
}

/**
 * 엔딩 크레딧(2026-12-04, 영화 크레딧 모양): 아래에서 위로 같은 빠르기로.
 * (12-04 제목·기간 뺌) `기록자`와 이름들 / `기록`은 두 칸(왼쪽 날짜, 오른쪽 타이틀, 가운데 기준선) / `장소` / 끝에 arch 표시와 해.
 * 끊김 줄이기: 화면 새로 그릴 때마다 지난 시간으로 위치를 셈(초당 일정 거리), 위치는 정수 픽셀로. 높이를 잰 뒤에만 시작.
 * 누르면 건너뜀. 다 올라가면 [onDone].
 */
@Composable
private fun CinemaCredits(c: RecordCinema.Credits, writerName: (String) -> String, onDone: () -> Unit) {
    // 12-07: 누르고 있으면 빠르게(5배), 짧게 누르면 넘기기. 움직임은 픽셀 반올림 없이(반올림하면 1·2px씩 번갈아 끊겨 보였다).
    var fast by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val up = withTimeoutOrNull(250) { waitForUpOrCancellation() }
                    if (up != null) { up.consume(); onDone(); return@awaitEachGesture }
                    fast = true
                    waitForUpOrCancellation()
                    fast = false
                    down.consume()
                }
            },
    ) {
        val screen = constraints.maxHeight.toFloat()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val speed = with(density) { 42.dp.toPx() } // 초당
        var contentH by remember { mutableIntStateOf(0) }
        var offset by remember { mutableFloatStateOf(screen) }
        val zone = remember { ZoneId.systemDefault() }
        val started = contentH > 0
        LaunchedEffect(started) {
            if (!started) return@LaunchedEffect
            var last = androidx.compose.runtime.withFrameNanos { it }
            while (offset > -contentH) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                offset -= (now - last) / 1_000_000_000f * speed * (if (fast) 5f else 1f)
                last = now
            }
            onDone()
        }
        val cream = Cream
        val dim = Color.White.copy(alpha = 0.55f)
        val body = Color.White.copy(alpha = 0.9f)
        Column(
            // 화면보다 긴 크레딧도 다 재도록(안 그러면 화면 높이에서 잘림).
            Modifier.fillMaxWidth().wrapContentHeight(align = Alignment.Top, unbounded = true).padding(horizontal = 28.dp)
                .graphicsLayer { translationY = offset }
                .onSizeChanged { if (contentH == 0) contentH = it.height }
                .semantics { contentDescription = "엔딩 크레딧" },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 2026-12-01: `기록자`만(사람 수·기록 수 없이 이름만, 많이 쓴 사람부터).
            CreditLabel("기록자")
            c.writers.forEach { (uid, _) ->
                Text(writerName(uid), color = body, fontSize = 17.sp, fontFamily = com.arch.sns.core.designsystem.SerifFamily, modifier = Modifier.padding(vertical = 5.dp))
            }
            Spacer(Modifier.height(48.dp))
            CreditLabel("기록")
            val rows = c.entries.ifEmpty { c.records.map { 0L to it } }
            rows.forEach { (at, name) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                    Text(
                        if (at > 0) creditDay(at, zone) else "", color = dim, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f).padding(end = 14.dp, top = 2.dp),
                    )
                    Text(name, color = body, fontSize = 15.sp, modifier = Modifier.weight(1f))
                }
            }
            if (c.places.isNotEmpty()) {
                Spacer(Modifier.height(48.dp))
                CreditLabel("장소")
                c.places.forEach {
                    Text(it, color = body, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(vertical = 4.dp))
                }
            }
            Spacer(Modifier.height(72.dp))
            // 끝 표시: arch 워드마크(상단 바와 같은 그림, designsystem 에셋 logo_arch.svg).
            com.arch.sns.core.designsystem.AssetIcon("logo_arch.svg", 47.dp, 22.dp, contentDescription = "arch", tint = cream)
            val year = (if (c.to > 0) java.time.Instant.ofEpochMilli(c.to).atZone(zone).year else java.time.Year.now(zone).value)
            Spacer(Modifier.height(8.dp))
            Text("$year", color = dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        }
    }
}

/** 크레딧 왼쪽 칸 날짜 `11.20`. */
private fun creditDay(at: Long, zone: ZoneId): String {
    val d = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    return "%02d.%02d".format(d.monthValue, d.dayOfMonth)
}

@Composable
private fun CreditLabel(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp, modifier = Modifier.padding(bottom = 12.dp))
}

/** 마지막 장면: 나온 장소들 순번 핀 지도(장소 보기와 같은 지도), 아래 [다시 보기]·[닫기]. */
@Composable
private fun CinemaMapEnd(title: String, pins: List<Pair<Double, Double>>, onReplay: () -> Unit, onClose: () -> Unit, onRanking: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = Cream, fontSize = 22.sp, fontFamily = com.arch.sns.core.designsystem.SerifFamily)
        if (pins.isNotEmpty()) {
            Text("다녀간 곳 ${pins.size}곳", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
            Box(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                AreaMap(pins.mapIndexed { i, p -> (i + 1) to p }, onClick = {}, height = 240.dp)
            }
        }
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "다시 보기", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onReplay)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
            if (onRanking != null) {
                Text(
                    "하트 랭킹 ›", color = Color(0xFF1B1C1A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Cream).clickable(onClick = onRanking)
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                )
            } else {
                Text(
                    "닫기", color = Color(0xFF1B1C1A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Cream).clickable(onClick = onClose)
                        .padding(horizontal = 28.dp, vertical = 12.dp),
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
                    "닫기", color = Color(0xFF1B1C1A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Cream).clickable(onClick = onClose)
                        .padding(horizontal = 28.dp, vertical = 12.dp),
                )
            }
        }
    }
}

