package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.ShopIndex
import com.arch.sns.core.domain.graph.ShopSlot
import com.arch.sns.core.domain.graph.ShopTokenKind
import com.arch.sns.core.domain.graph.SkinHomeView
import com.arch.sns.core.domain.graph.UiSkin
import com.arch.sns.core.domain.graph.UiSkinId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 스킨·상점·심사 동작. [GraphViewModel]이 상태·repo를 넘긴다. */
internal class GraphShopSession(
    private val repo: GraphRepository,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<GraphUiState>,
    private val path: GraphPathSession,
    private val showToast: (String) -> Unit,
) {
    /** 스킨 고르기(2026-11-23). 계정에 저장. 다이어리면 기본 보기(지금은 달력)로 맞출 수 있음. */
    fun setUiSkin(id: UiSkinId, openHome: Boolean = true) {
        val next = UiSkin.of(id)
        state.update { it.copy(uiSkin = next) }
        scope.launch { runCatching { repo.saveUiSkin(id) } }
        if (openHome) {
            val mode = when (next.homeView) {
                SkinHomeView.Orbit -> PathMode.Orbit
                SkinHomeView.Timeline -> PathMode.Timeline
                SkinHomeView.Calendar,
                SkinHomeView.Weekly,
                -> PathMode.Calendar
            }
            path.setView(mode)
        }
    }

    fun openShop(on: Boolean = true) = state.update { it.copy(shopOpen = on) }

    fun openShopReview(on: Boolean = true) = state.update { it.copy(shopReviewOpen = on) }

    fun claimItem(id: String) {
        scope.launch {
            runCatching { repo.claimShopItem(id) }
            state.update { s ->
                val index = ShopIndex.merge(s.shopListings)
                val next = s.uiShop.withClaim(id, index) ?: return@update s
                s.copy(uiShop = next)
            }
        }
    }

    fun applySlot(id: String) {
        val index = ShopIndex.merge(state.value.shopListings)
        val item = index.byId(id) ?: return
        if (item.slot == ShopSlot.Skin) {
            // 스킨은 보유 + ui.skin.
            claimItem(id)
            setUiSkin(UiSkinId.fromWire(id))
            return
        }
        scope.launch {
            runCatching { repo.applyShopSlot(id) }
            state.update { s ->
                val idx = ShopIndex.merge(s.shopListings)
                val next = s.uiShop.withApply(id, idx) ?: return@update s
                s.copy(uiShop = next)
            }
        }
    }

    fun submitToken(
        kind: ShopTokenKind,
        title: String,
        localPreview: String,
        priceWon: Int,
        attestOk: Boolean,
    ) {
        scope.launch {
            val previewPath = runCatching { repo.uploadShopPreview(localPreview) }.getOrNull()
            if (previewPath.isNullOrBlank()) {
                showToast("이미지를 올리지 못했어요")
                return@launch
            }
            val r = repo.submitShopToken(kind, title, previewPath, priceWon, attestOk)
            r.onSuccess { showToast("신청했어요. 승인 후 샵에 올라가요") }
                .onFailure { e ->
                    showToast(
                        when (e.message) {
                            "attest_required" -> "저작권 확인에 체크해 주세요"
                            "title_bad" -> "제목을 20자 이내로 적어 주세요"
                            "preview_missing" -> "이미지를 골라 주세요"
                            else -> "신청하지 못했어요"
                        },
                    )
                }
        }
    }

    fun reportListing(listingId: String, reason: String = "copyright") {
        scope.launch {
            val r = repo.reportShopListing(listingId, reason, null)
            r.onSuccess { showToast("신고했어요") }
                .onFailure { showToast("신고하지 못했어요") }
        }
    }

    fun reviewSubmission(id: String, approve: Boolean, rejectReason: String? = null) {
        scope.launch {
            val r = repo.reviewShopSubmission(id, approve, rejectReason)
            r.onSuccess { showToast(if (approve) "승인했어요" else "거절했어요") }
                .onFailure { showToast("검토하지 못했어요") }
        }
    }
}
