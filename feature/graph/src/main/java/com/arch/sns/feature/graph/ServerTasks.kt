package com.arch.sns.feature.graph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
    NoticeStack(list, ServerTasks::close, modifier)
}
