package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.CinemaHearts
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.GraphWriteResult
import com.arch.sns.core.domain.graph.RecordCinema
import com.arch.sns.core.domain.graph.message
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

/** 시네마 재생·하트·상세 복귀 동작. [GraphViewModel]이 상태·repo를 넘긴다. */
internal class GraphCinemaSession(
    private val repo: GraphRepository,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<GraphUiState>,
    private val path: GraphPathSession,
    private val openSheet: (String, Boolean) -> Unit,
    private val openShare: (String) -> Unit,
    private val showToast: (String) -> Unit,
) {
    private var heartsJob: Job? = null
    private var returnAt: Int? = null

    fun clearReturn() {
        returnAt = null
    }

    /** 시네마 `기록 보기`(2026-12-01): 시네마를 닫고 그 기록 상세. 상세를 닫으면 [at] 장면에서 멈춘 채 다시 연다. */
    fun openRecord(id: String, at: Int) {
        close()
        returnAt = at
        openSheet(id, true)
    }

    fun open(startAt: Int = 0) {
        state.update { it.copy(cinemaStart = startAt) }
        val s = state.value
        val within = s.pathInstBlock
        val frames = RecordCinema.playlist(s.graph, within)
        if (frames.isEmpty()) {
            showToast("사진이 있는 기록이 없어요")
            return
        }
        path.openCinema()
        startHearts(frames, within)
    }

    fun close() {
        heartsJob?.cancel()
        heartsJob = null
        path.closeCinema()
        state.update { it.copy(cinemaShareRoot = null, cinemaHearts = emptyMap()) }
    }

    /**
     * 시네마 `기록 보기`로 연 상세를 닫으면 보던 장면으로 돌아간다(2026-12-01).
     * 같은 손짓에서 지우기·공유·이동이 이어지면 그쪽이 [returnAt]을 비우므로 한 박자 뒤에 본다.
     */
    fun maybeReturnAfterSheetClose() {
        if (returnAt == null) return
        scope.launch {
            yield()
            val at = returnAt ?: return@launch
            returnAt = null
            if (state.value.sheet == null && state.value.edit == null) open(startAt = at)
        }
    }

    /** 시네마 하트·초대 묶음: 프레임이 같은 shareId면 그 루트, 없으면 가운데 기록의 맨 위(초대 시작용). */
    private fun startHearts(frames: List<RecordCinema.Frame>, within: GraphBlock?) {
        heartsJob?.cancel()
        val s = state.value
        val shared = CinemaHearts.shareRootOf(s.graph, frames)
        val inviteRoot = shared ?: within?.let { b ->
            val head = s.graph.ancestors(b).lastOrNull() ?: b
            head.id.takeIf { head.mine || head.ownerId == s.myUid || head.ownerId.isEmpty() }
        }
        state.update { it.copy(cinemaShareRoot = inviteRoot, cinemaHearts = emptyMap()) }
        if (shared == null) return
        heartsJob = scope.launch {
            repo.observeCinemaHearts(shared).collect { hearts ->
                state.update { it.copy(cinemaHearts = hearts) }
            }
        }
    }

    fun toggleHeart(photo: String) {
        val s = state.value
        val root = CinemaHearts.shareRootOf(
            s.graph,
            RecordCinema.playlist(s.graph, s.pathInstBlock),
        ) ?: run {
            showToast("공유 멤버만 하트를 보낼 수 있어요")
            return
        }
        if (s.shares[root]?.roleOf(s.myUid) == null) {
            showToast("공유 멤버만 하트를 보낼 수 있어요")
            return
        }
        scope.launch {
            when (val r = repo.toggleCinemaHeart(root, photo)) {
                is GraphWriteResult.Err -> showToast(r.message())
                else -> Unit
            }
        }
    }

    /** 시네마에서 멤버 초대(공유 시트). */
    fun inviteShare() {
        val root = state.value.cinemaShareRoot ?: run {
            showToast("초대할 묶음이 없어요")
            return
        }
        // 시네마는 앱 위 따로 뜬 창이라 공유 시트가 그 밑에 가려진다(2026-11-24). 닫고 연다.
        close()
        openShare(root)
    }
}
