package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.RecordTournament
import com.arch.sns.core.domain.graph.RecordTournament.Board
import com.arch.sns.core.ui.RemoteImage

private val Cream = Color(0xFFF4E9C8)
private val CardInk = Color(0xFF1B1C1A)

/**
 * 토너먼트 전체 화면(2026-12-04). 처음에 전체나 분류를 고르고, 카드 둘 중 누른 쪽이 다음 강으로 올라간다.
 * [cards]는 지금 길의 잎. 고른 쪽에서 16·32·64·128장을 뽑고, 다시 하면 그 대진을 처음부터.
 */
@Composable
internal fun PathTournament(
    cards: List<RecordTournament.Card>,
    onClose: () -> Unit,
    onFew: () -> Unit,
) {
    var drawn by remember(cards) { mutableStateOf<List<RecordTournament.Card>?>(null) }
    val bracket = drawn
    BlackScreen(onClose) {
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
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CloseButton(onClose)
            Text("토너먼트", color = Cream, fontFamily = SerifFamily, fontSize = 22.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Box(Modifier.size(44.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RecordTournament.choices(cards).forEach { choice ->
                val label = choice.keyword?.let { "@$it" } ?: "전체"
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable {
                        val pool = choice.keyword?.let { key -> cards.filter { it.keyword == key } } ?: cards
                        val next = RecordTournament.drawCards(pool)
                        if (next == null) onFew() else onDraw(next)
                    }.padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, color = Cream, fontFamily = SerifFamily, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${choice.count}", color = Cream.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun Bracket(cards: List<RecordTournament.Card>, onClose: () -> Unit) {
    var board by remember(cards) { mutableStateOf<Board>(RecordTournament.start(cards)) }
    when (val now = board) {
        is Board.Over -> Champion(now.champion, onReplay = { board = RecordTournament.start(cards) }, onClose = onClose)
        is Board.Live -> Match(now.round, onClose) { board = RecordTournament.pick(board, it) }
    }
}

@Composable
private fun Match(round: RecordTournament.Round, onClose: () -> Unit, onPick: (RecordTournament.Card) -> Unit) {
    val match = round.match
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CloseButton(onClose)
            Text(round.name, color = Cream, fontFamily = SerifFamily, fontSize = 22.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("${round.index + 1} / ${round.matches.size}", color = Cream.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TournamentCard(match.left, Modifier.weight(1f).fillMaxWidth()) { onPick(match.left) }
            TournamentCard(match.right, Modifier.weight(1f).fillMaxWidth()) { onPick(match.right) }
        }
    }
}

@Composable
private fun TournamentCard(card: RecordTournament.Card, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val photo = card.photo
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1A1A1A))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics { contentDescription = card.title },
    ) {
        if (photo != null) {
            RemoteImage(photo, Modifier.fillMaxSize(), contentDescription = null, contentScale = ContentScale.Crop)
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
                Text("@${card.keyword}", color = Cream.copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                card.title, color = Cream, fontFamily = SerifFamily, fontSize = 22.sp,
                textAlign = if (photo != null) TextAlign.Start else TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Champion(card: RecordTournament.Card, onReplay: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("우승", color = Cream.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.padding(top = 16.dp).height(360.dp).widthIn(max = 320.dp).fillMaxWidth()) {
            TournamentCard(card, Modifier.fillMaxSize())
        }
        Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("다시", Color.White, Color.White.copy(alpha = 0.14f), onReplay, pad = 20)
            Pill("닫기", CardInk, Cream, onClose, pad = 28)
        }
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = "토너먼트 나가기" },
        contentAlignment = Alignment.Center,
    ) { Icon(GraphIcons.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun Pill(label: String, ink: Color, fill: Color, onClick: () -> Unit, pad: Int) {
    Text(
        label, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(fill).clickable(onClick = onClick).padding(horizontal = pad.dp, vertical = 12.dp),
    )
}

/** 검정 전체 화면. 상태 바는 가장자리를 밀면 잠깐 보인다. */
@Composable
private fun BlackScreen(onDismiss: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        val view = LocalView.current
        DisposableEffect(Unit) {
            val window = (view.parent as? DialogWindowProvider)?.window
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
        Box(Modifier.fillMaxSize().background(Color.Black).semantics { contentDescription = "토너먼트" }, content = content)
    }
}
