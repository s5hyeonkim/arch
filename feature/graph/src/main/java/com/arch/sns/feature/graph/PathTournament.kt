package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.launch
import androidx.compose.ui.zIndex
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.arch.sns.core.domain.graph.RecordTournament
import com.arch.sns.core.domain.graph.RecordTournament.Board
import com.arch.sns.core.ui.RemoteImage


// 게임 색(12-08 다시): 우주·밤하늘 느낌 없이 보통 앱처럼. 바탕은 앱 종이 색(라이트·다크 따라감),
// 위 카드 빨강·아래 카드 파랑, 고른 것·몇 강·우승은 호박색.
private val SideRed = Color(0xFFF2545B)
private val SideBlue = Color(0xFF3B82F6)
private val Gold = Color(0xFFF5A524)
/** 아래(파랑) 카드를 골랐을 때 테두리(12-08): 호박색은 파랑 위에서 약해 밝은 청록. */
private val Cyan = Color(0xFF22D3EE)
private val GoldInk = Color(0xFF3A2600)
private val GameBg get() = com.arch.sns.core.designsystem.ArchPaper.bg
private val GameInk get() = com.arch.sns.core.designsystem.ArchPaper.ink
private val GameSub get() = com.arch.sns.core.designsystem.ArchPaper.sub
private val GameCard get() = com.arch.sns.core.designsystem.ArchPaper.white
private val GameLine get() = com.arch.sns.core.designsystem.ArchPaper.line
private val GameChip get() = com.arch.sns.core.designsystem.ArchPaper.chip

/**
 * 토너먼트 전체 화면(2026-12-04). 처음에 전체나 분류를 고르고, 카드 둘 중 누른 쪽이 다음 강으로 올라간다.
 * [cards]는 지금 길의 잎. 고른 쪽에서 16·32·64·128 중 고른 수만큼 뽑고, 다시 하면 그 대진을 처음부터.
 */
@Composable
internal fun PathTournament(
    cards: List<RecordTournament.Card>,
    onClose: () -> Unit,
    onFew: () -> Unit,
) {
    // 고를 게 하나뿐이고 강 선택도 하나뿐이면(예: 전체만 16~31개) 고르는 화면 없이 바로 시작(12-08).
    // 강이 여러 개면(예: 32개 이상 → 32강·16강) 고르는 화면에서 고른다(12-10).
    val playable = remember(cards) { RecordTournament.choices(cards).filter { RecordTournament.bracketSizes(it.count).isNotEmpty() } }
    val onlySizes = remember(playable) { playable.singleOrNull()?.let { RecordTournament.bracketSizes(it.count) }.orEmpty() }
    var drawn by remember(cards) {
        mutableStateOf(
            if (playable.size == 1 && onlySizes.size == 1) RecordTournament.drawCards(cards, onlySizes.first()) else null,
        )
    }
    val bracket = drawn
    GameScreen(onClose) {
        if (bracket == null) {
            Gate(cards, onClose, onFew) { drawn = it }
        } else {
            Bracket(bracket, onClose)
        }
    }
}

@Composable
private fun Gate(
    cards: List<RecordTournament.Card>,
    onClose: () -> Unit,
    onFew: () -> Unit,
    onDraw: (List<RecordTournament.Card>) -> Unit,
) {
    Column(Modifier.fillMaxSize().dialogBars().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CloseButton(onClose)
            Text("밸런스 게임", color = GameInk, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Box(Modifier.size(44.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RecordTournament.choices(cards).forEach { choice ->
                val label = choice.keyword?.let { "@$it" } ?: "전체"
                // 고르는 줄(12-08): 옅은 유리 카드와 분류 색 점. 눌러야 하는 줄로 보이게.
                val dot = choice.keyword?.let { GraphColors.keyword(it) } ?: Gold
                // 16개부터. 채울 수 있는 강(16·32·64·128)을 모두 보여 고르게 한다(12-10).
                val sizes = RecordTournament.bracketSizes(choice.count)
                val pool = choice.keyword?.let { key -> cards.filter { it.keyword == key } } ?: cards
                fun startAt(size: Int) {
                    val next = RecordTournament.drawCards(pool, size)
                    if (next == null) onFew() else onDraw(next)
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (sizes.isNotEmpty()) GameCard else GameChip)
                        .border(1.dp, GameLine, RoundedCornerShape(16.dp))
                        .then(
                            if (sizes.size == 1) Modifier.clickable { startAt(sizes.first()) }
                            else Modifier,
                        )
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ink = if (sizes.isNotEmpty()) GameInk else GameSub.copy(alpha = 0.6f)
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (sizes.isNotEmpty()) dot else dot.copy(alpha = 0.35f)))
                    Text(label, color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    Text("${choice.count}개", color = ink.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    if (sizes.isEmpty()) {
                        Text("  16개부터", color = ink, fontSize = 12.sp)
                    } else if (sizes.size == 1) {
                        Text(
                            "${sizes.first()}강", color = GoldInk, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(999.dp)).background(Gold).padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                        Icon(GraphIcons.ChevronRight, contentDescription = null, tint = Gold.copy(alpha = 0.7f), modifier = Modifier.padding(start = 4.dp).size(18.dp))
                    } else {
                        Row(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            sizes.forEach { size ->
                                Text(
                                    "${size}강", color = GoldInk, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Gold)
                                        .clickable { startAt(size) }
                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Bracket(cards: List<RecordTournament.Card>, onClose: () -> Unit) {
    var board by remember(cards) { mutableStateOf<Board>(RecordTournament.start(cards)) }
    // 다음 두 판의 사진을 미리 받아 둔다(12-08): 넘어갈 때 빈 카드·끊김 없이.
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(board) {
        val live = board as? Board.Live ?: return@LaunchedEffect
        val next = live.round.matches.drop(live.round.index).take(3)
        next.flatMap { listOf(it.left.photo, it.right.photo) }.filterNotNull().distinct().forEach { p ->
            launch { com.arch.sns.core.ui.prefetchRemoteImage(context, com.arch.sns.core.ui.thumbOf(p) ?: p) }
        }
    }
    when (val now = board) {
        is Board.Over -> Champion(now.champion, onReplay = { board = RecordTournament.start(cards) }, onClose = onClose)
        is Board.Live -> Match(now.round, onClose) { board = RecordTournament.pick(board, it) }
    }
}

@Composable
private fun Match(round: RecordTournament.Round, onClose: () -> Unit, onPick: (RecordTournament.Card) -> Unit) {
    Column(Modifier.fillMaxSize().dialogBars().padding(horizontal = 16.dp, vertical = 12.dp)) {
        // 제목은 화면 정가운데(12-08). 결승은 판 번호 없음.
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.align(Alignment.CenterStart)) { CloseButton(onClose) }
            // 판 이름 알약(12-08): 호박색 바탕에 진한 글자.
            Text(
                round.name, color = GoldInk, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
                modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(999.dp)).background(Gold).padding(horizontal = 16.dp, vertical = 5.dp),
            )
            if (round.matches.size > 1) {
                Text(
                    "${round.index + 1} / ${round.matches.size}", color = GameSub, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                )
            }
        }
        // 이 강 진행 막대(12-08): 지난 판만큼 호박색으로 찬다.
        if (round.matches.size > 1) {
            val done by animateFloatAsState(round.index.toFloat() / round.matches.size, tween(400), label = "roundBar")
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(GameChip)) {
                Box(Modifier.fillMaxWidth(done).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Gold))
            }
        }
        // 다음 판은 서서히 나타난다(12-08).
        androidx.compose.animation.AnimatedContent(
            targetState = round.name to round.index,
            transitionSpec = {
                // 12-08 다시: 버벅여서 움직임은 빼고 서서히 바뀌기만(크기·위치 그대로).
                androidx.compose.animation.fadeIn(tween(220))
                    .togetherWith(androidx.compose.animation.fadeOut(tween(140)))
                    // 바뀌는 동안 칸 밖을 자르지 않는다(12-08): 커진 카드(1.05배)의 둥근 모서리가 잘려 네모로 보였다.
                    .using(androidx.compose.animation.SizeTransform(clip = false))
            },
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp),
            label = "match",
        ) { (name, index) ->
            val match = round.matches.getOrNull(index) ?: round.match
            Duel(match, key = "$name/$index", onPick = onPick)
        }
    }
}

/**
 * 한 판(12-08 다시): 누르면 짧은 진동, 고른 카드는 스프링으로 커지며 크림 테두리가 켜지고,
 * 가운데 쪽으로 살짝(28dp) 옮겨 가고, 다른 카드는 바깥으로 밀려나며 흐려진다. 1.2초 머문 뒤 다음 판. 머무는 동안 다시 누를 수 없다.
 */
@Composable
private fun Duel(match: RecordTournament.Match, key: String, onPick: (RecordTournament.Card) -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var chosen by remember(key) { mutableStateOf<RecordTournament.Card?>(null) }
    LaunchedEffect(chosen) {
        val c = chosen ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1200)
        onPick(c)
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(match.left to -1f, match.right to 1f).forEach { (card, side) ->
                val sideColor = if (side < 0) SideRed else SideBlue
                val state = when (chosen) { null -> 0; card -> 1; else -> -1 }
                val scale by androidx.compose.animation.core.animateFloatAsState(
                    when (state) { 1 -> 1.05f; -1 -> 0.92f; else -> 1f },
                    // 튕김 없이 한 번에(12-08): 스프링이 출렁여 버벅이는 것처럼 보였다.
                    tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    label = "scale",
                )
                val fade by animateFloatAsState(if (state == -1) 0.12f else 1f, tween(300), label = "fade")
                val push by animateFloatAsState(if (state == -1) 1f else 0f, tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "push")
                // 고른 카드는 가운데 쪽으로 살짝(12-08): 위 카드는 아래로, 아래 카드는 위로.
                val pull by animateFloatAsState(if (state == 1) 1f else 0f, tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "pull")
                val toCenter = with(density) { 28.dp.toPx() }
                // 테두리 빛은 그리기 단계에서만 읽는다(12-08): 화면을 다시 짜지 않아 버벅이지 않게.
                val glow = animateFloatAsState(if (state == 1) 1f else 0f, tween(200), label = "glow")
                val ring = if (side < 0) Gold else Cyan
                val shift = with(density) { 36.dp.toPx() }
                TournamentCard(
                    card,
                    side = sideColor,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                        .zIndex(if (state == 1) 1f else 0f)
                        .graphicsLayer { scaleX = scale; scaleY = scale; alpha = fade; translationY = side * shift * push - side * toCenter * pull }
                        .drawWithContent {
                            drawContent()
                            val g = glow.value
                            if (g > 0.01f) {
                                val w = 3.dp.toPx() * g
                                drawRoundRect(
                                    ring.copy(alpha = g),
                                    topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
                                    size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(20.dp.toPx() - w / 2),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(w),
                                )
                            }
                        },
                ) {
                    if (chosen == null) {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        chosen = card
                    }
                }
            }
        }
        // 두 카드 사이 VS(12-08 게임 색): 빨강→파랑 원, 흰 굵은 기울임. 고르면 사라진다.
        val vs by animateFloatAsState(if (chosen == null) 1f else 0f, tween(180), label = "vs")
        // VS 숨쉬기(12-08): 살짝 기울이고 1.0~1.08배로 천천히.
        val beat by androidx.compose.animation.core.rememberInfiniteTransition(label = "vsBeat").animateFloat(
            1f, 1.08f,
            androidx.compose.animation.core.infiniteRepeatable(tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse),
            label = "beat",
        )
        Box(
            Modifier.align(Alignment.Center).size(62.dp).graphicsLayer { alpha = vs; rotationZ = -8f; val k = (0.6f + 0.4f * vs) * beat; scaleX = k; scaleY = k }
                // 그림자는 뺌(12-08): 숨쉬기로 매 프레임 그림자를 다시 그려 무거웠다.
                .clip(CircleShape).background(Brush.linearGradient(listOf(SideRed, SideBlue)))
                .border(3.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "VS", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, letterSpacing = (-0.5).sp,
            )
        }
    }
}

@Composable
private fun TournamentCard(card: RecordTournament.Card, modifier: Modifier, side: Color = Gold, onClick: (() -> Unit)? = null) {
    val photo = card.photo
    // 카드(12-08 게임 색): 자기 편 색 테두리. 사진이 없으면 편 색 그라데이션 바탕.
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (photo == null) side else Color(0xFF1A1A1A))
            .then(
                // 사진 없는 카드: 편 색을 그대로 채우고 아래로 살짝 진하게.
                // 12-08: 왼쪽 위 빛(밝은 원)과 오른쪽 아래로 진해지는 대각선, 밋밋하지 않게.
                if (photo == null) Modifier
                    .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.22f))))
                    .background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(60f, 60f), radius = 420f))
                else Modifier,
            )
            .border(2.dp, side, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics { contentDescription = card.title },
    ) {
        if (photo != null) {
            RemoteImage(photo, Modifier.fillMaxSize(), contentDescription = null, contentScale = ContentScale.Crop, thumb = true)
            Box(
                Modifier.fillMaxWidth().align(Alignment.BottomCenter).height(140.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)))),
            )
        }
        Column(
            Modifier.align(if (photo != null) Alignment.BottomStart else Alignment.Center).padding(16.dp),
            horizontalAlignment = if (photo != null) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            if (card.keyword.isNotBlank()) {
                Text(
                    card.keyword, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(if (photo == null) Color.Black.copy(alpha = 0.18f) else side).padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Spacer(Modifier.height(6.dp))
            }
            Text(
                card.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
                textAlign = if (photo != null) TextAlign.Start else TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Champion(card: RecordTournament.Card, onReplay: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().dialogBars().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // 우승(12-08 다시): 고를 때와 같은 둥근 카드(모서리 20)와 진한 호박색 테두리. 그림자 칸 없음.
        // 결승에서 고른 카드가 이어지듯 살짝 작게 시작해 커지며 나타난다.
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        val grow by animateFloatAsState(if (shown) 1f else 0.9f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 300f), label = "win")
        val appear by animateFloatAsState(if (shown) 1f else 0f, tween(260), label = "winFade")
        Icon(GraphIcons.Cup, contentDescription = null, tint = Gold, modifier = Modifier.size(44.dp).graphicsLayer { alpha = appear })
        Text("우승", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp, modifier = Modifier.padding(top = 4.dp).graphicsLayer { alpha = appear })
        TournamentCard(
            card,
            modifier = Modifier.padding(top = 16.dp).height(360.dp).widthIn(max = 320.dp).fillMaxWidth()
                .graphicsLayer { scaleX = grow; scaleY = grow; alpha = appear }
                .border(3.dp, Gold, RoundedCornerShape(20.dp)),
            side = Gold,
        )
        Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("다시 하기", GameInk, GameChip, onReplay, pad = 20)
            Pill("닫기", GoldInk, Gold, onClose, pad = 28)
        }
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = "밸런스 게임 나가기" },
        contentAlignment = Alignment.Center,
    ) { Icon(GraphIcons.Close, contentDescription = null, tint = GameInk, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun Pill(label: String, ink: Color, fill: Color, onClick: () -> Unit, pad: Int) {
    Text(
        label, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(fill).clickable(onClick = onClick).padding(horizontal = pad.dp, vertical = 12.dp),
    )
}

/** 전체 화면, 바탕은 앱 종이 색. 시스템 바는 그대로 보인다(바 글자는 라이트·다크에 맞춤). */
@Composable
private fun GameScreen(onDismiss: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    // 창을 열기 전에 앱 화면의 바 여백을 읽어 둔다(12-08, 첫 프레임 출렁임 없음).
    val bars = appBars()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        val view = LocalView.current
        val dark = com.arch.sns.core.designsystem.ArchPaper.dark
        val bgArgb = GameBg.toArgb()
        // 창 설정은 첫 그리기 전에(12-08, SideEffect). 창 열림 애니메이션과 뒤 어둡게 하기를 끈다:
        // 시스템 창의 서서히 나타나기(약 0.2초)와 어두운 막 때문에 눌러도 늦게 반응하는 것처럼 보였다.
        androidx.compose.runtime.SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                window.setWindowAnimations(0)
                window.setDimAmount(0f)
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bgArgb))
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                // 시스템 바는 숨기지 않는다(12-08): 숨기면 열 때·닫을 때 뒤 화면 여백이 두 번 바뀌어 출렁였다.
                // 바 글자는 라이트·다크에 맞춤.
                androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
        ProvideDialogBars(bars) {
            Box(
                // 위는 빨강, 아래는 파랑이 아주 옅게 비치는 바탕(12-08): 맞붙는 느낌.
                Modifier.fillMaxSize().background(GameBg)
                    .background(Brush.verticalGradient(listOf(SideRed.copy(alpha = 0.10f), Color.Transparent, SideBlue.copy(alpha = 0.10f))))
                    .semantics { contentDescription = "밸런스 게임" },
                content = content,
            )
        }
    }
}
