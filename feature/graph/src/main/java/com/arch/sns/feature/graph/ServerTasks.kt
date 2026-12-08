package com.arch.sns.feature.graph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arch.sns.core.domain.graph.GraphBlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 서버에 보내는 일(2026-11-17): 화면은 기다리지 않고 다음으로 넘어가고, 결과는 바로 뜨는 알림으로.
 * 화면(뷰모델)이 닫혀도 끝까지 보내도록 앱이 살아 있는 동안의 범위에서 돈다.
 * [optimistic]은 서버에 닿기 전에 연결 화면에 먼저 보일 새 기록. 연결 화면이 서버에서 같은 기록을 받으면 뺀다.
 * 알림은 앱 맨 위([ServerNoticeHost])에 떠서 어느 화면에서나 보인다.
 */
object ServerTasks {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 바로 뜨는 알림(기록에 남지 않음). [ok]면 3초 뒤 사라지고, 실패는 ×를 눌러야 사라진다. [retry]가 있으면 `다시 시도`. */
    class Notice(val id: Long, val text: String, val ok: Boolean, val retry: (() -> Unit)? = null)

    private var seq = 0L
    private val _notices = MutableStateFlow<List<Notice>>(emptyList())
    val notices: StateFlow<List<Notice>> = _notices.asStateFlow()
    private val _optimistic = MutableStateFlow<Map<String, GraphBlock>>(emptyMap())
    internal val optimistic: StateFlow<Map<String, GraphBlock>> = _optimistic.asStateFlow()

    internal fun run(block: suspend CoroutineScope.() -> Unit) {
        scope.launch(block = block)
    }

    internal fun success(text: String) {
        val n = Notice(++seq, text, ok = true)
        _notices.update { it + n }
        scope.launch { delay(3000); close(n.id) }
    }

    internal fun failure(text: String, retry: (() -> Unit)? = null) {
        _notices.update { it + Notice(++seq, text, ok = false, retry = retry) }
    }

    fun close(id: Long) = _notices.update { list -> list.filterNot { it.id == id } }

    /** 저장 중인 기록 id(12-08). 상세가 이 동안 진행 막대로 가린다([SavingOverlay]). */
    // 같은 기록을 겹쳐 저장해도 마지막 것이 끝날 때 풀리게 개수로 센다.
    private val _saving = MutableStateFlow<Map<String, Int>>(emptyMap())
    val saving: StateFlow<Map<String, Int>> = _saving.asStateFlow()
    internal fun beginSave(id: String) = _saving.update { it + (id to (it[id] ?: 0) + 1) }
    internal fun endSave(id: String) = _saving.update { m -> val n = (m[id] ?: 0) - 1; if (n <= 0) m - id else m + (id to n) }

    /** 상세가 열려 가림막으로 보여 주는 기록 id(12-08). 이 기록만 저장 중이면 위쪽 알약은 숨겨 두 번 뜨지 않게. */
    private val _covered = MutableStateFlow<Set<String>>(emptySet())
    val covered: StateFlow<Set<String>> = _covered.asStateFlow()
    internal fun cover(id: String) = _covered.update { it + id }
    internal fun uncover(id: String) = _covered.update { it - id }

    internal fun show(b: GraphBlock) = _optimistic.update { it + (b.id to b) }

    internal fun drop(ids: Collection<String>) {
        if (ids.isEmpty()) return
        _optimistic.update { it - ids.toSet() }
    }
}

/** 앱 맨 위에 두는 알림 자리(2026-11-17). 어느 화면에서나 위쪽 가운데. */
@Composable
fun ServerNoticeHost(modifier: Modifier = Modifier) {
    val list by ServerTasks.notices.collectAsStateWithLifecycle()
    val saving by ServerTasks.saving.collectAsStateWithLifecycle()
    val covered by ServerTasks.covered.collectAsStateWithLifecycle()
    // 열린 상세가 이미 가림막으로 보여 주는 기록은 빼고, 남은 저장이 있을 때만 위쪽 알약.
    NoticeStack(list, ServerTasks::close, modifier, saving = saving.keys.any { it !in covered })
}

/**
 * 저장 중 가림막(12-08): [ServerTasks.saving]에 [id]가 있으면 상세 위를 반투명 종이로 덮고
 * 가운데 `저장하는 중이에요`와 흐르는 진행 막대. 그동안 누르기·밀기를 막는다. 끝나면 살짝 사라짐.
 */
@Composable
internal fun SavingOverlay(id: String) {
    val saving by ServerTasks.saving.collectAsStateWithLifecycle()
    androidx.compose.runtime.DisposableEffect(id) {
        ServerTasks.cover(id)
        onDispose { ServerTasks.uncover(id) }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = id in saving.keys,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(120)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
    ) {
        val paper = com.arch.sns.core.designsystem.ArchPaper
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize()
                .background(paper.bg.copy(alpha = 0.72f))
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
                .semantics { contentDescription = "저장하는 중이에요" },
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.layout.Column(
                Modifier.width(220.dp).shadow(6.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))
                    .background(paper.white).padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.material3.Text("저장하는 중이에요", color = paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = com.arch.sns.core.designsystem.ArchColors.accentInk,
                    trackColor = paper.ink.copy(alpha = 0.10f),
                )
            }
        }
    }
}
