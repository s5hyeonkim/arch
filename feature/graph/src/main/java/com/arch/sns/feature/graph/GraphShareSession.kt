package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.GraphWriteResult
import com.arch.sns.core.domain.graph.ShareRules
import com.arch.sns.core.domain.graph.message
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 공유 묶음 동작. [GraphViewModel]이 상태·repo를 넘긴다. */
internal class GraphShareSession(
    private val repo: GraphRepository,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<GraphUiState>,
) {
    fun openShare(rootId: String) = state.update { it.copy(shareSheet = rootId, inviteNote = null) }
    fun closeShare() = state.update { it.copy(shareSheet = null, inviteNote = null) }
    fun clearInviteNote() = state.update { if (it.inviteNote == null) it else it.copy(inviteNote = null) }

    private fun shareCall(function: String, payload: Map<String, Any?>, done: String, after: (GraphUiState) -> GraphUiState = { it }) {
        if (state.value.shareBusy) return
        state.update { it.copy(shareBusy = true) }
        scope.launch {
            when (val r = repo.share(function, payload)) {
                is GraphWriteResult.Ok -> state.update { after(it.copy(shareBusy = false, toast = done)) }
                is GraphWriteResult.Err -> state.update { it.copy(shareBusy = false, alert = r.message()) }
            }
        }
    }

    fun invite(rootId: String, handle: String, role: String, onSent: () -> Unit = {}) {
        val h = ShareRules.handle(handle)
        if (h.isEmpty() || state.value.shareBusy) return
        state.update { it.copy(shareBusy = true, inviteNote = null) }
        scope.launch {
            when (val r = repo.share("inviteToShare", mapOf("rootId" to rootId, "handle" to h, "role" to role))) {
                is GraphWriteResult.Ok -> {
                    state.update { it.copy(shareBusy = false, inviteNote = InviteNote(true, h)) }
                    onSent()
                }
                is GraphWriteResult.Err -> state.update { it.copy(shareBusy = false, inviteNote = InviteNote(false, r.message())) }
            }
        }
    }

    fun respondInvite(rootId: String, accept: Boolean) =
        shareCall("respondShare", mapOf("rootId" to rootId, "accept" to accept), if (accept) "함께 기록해요" else "초대를 거절했어요")

    fun cancelInvite(rootId: String, uid: String) =
        shareCall("cancelShareInvite", mapOf("rootId" to rootId, "uid" to uid), "초대를 취소했어요")

    fun setShareRole(rootId: String, uid: String, role: String) =
        shareCall("setShareRole", mapOf("rootId" to rootId, "uid" to uid, "role" to role), "역할을 바꿨어요")

    fun removeMember(rootId: String, uid: String) =
        shareCall("removeShareMember", mapOf("rootId" to rootId, "uid" to uid), "내보냈어요")

    fun leaveShare(rootId: String) = shareCall("leaveShare", mapOf("rootId" to rootId), "기록 모음에서 나왔어요") {
        it.copy(shareSheet = null, tab = if (it.tab == rootId) null else it.tab, tabLayout = if (it.tab == rootId) null else it.tabLayout)
    }

    fun endShare(rootId: String) = shareCall("endShare", mapOf("rootId" to rootId), "공유를 끝냈어요") { it.copy(shareSheet = null) }
}
