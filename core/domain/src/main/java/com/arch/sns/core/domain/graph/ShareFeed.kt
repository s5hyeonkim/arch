package com.arch.sns.core.domain.graph

/**
 * 피드의 공유 묶음 기록 카드(명세 "공유 묶음 · 피드", 2026-11-14). 멤버가 쓴 새 기록이 다른 멤버의 피드에 뜬다.
 * 한 사람이 같은 묶음에 [GAP] 안에 이어서 쓴 기록은 한 장으로 모은다(CSV 가져오기 포함).
 */
data class ShareFeedCard(
    val rootId: String,
    val shareName: String,
    val uid: String,
    /** 모은 기록(최근 것 먼저). */
    val blockIds: List<String>,
    val titles: List<String>,
    /** 가장 최근 기록 시각. */
    val at: Long,
) {
    val count: Int get() = blockIds.size
    val latestId: String get() = blockIds.first()
}

object ShareFeed {
    const val GAP = 60 * 60 * 1000L
    const val DAYS = 14
    const val MAX = 20

    /**
     * [blocks]는 공유 묶음에 든 기록(남의 것). 끝난 공유·내 기록·14일 지난 기록은 뺀다. 최근 카드 먼저, [MAX]장까지.
     * [muted]는 피드에 띄우지 않기로 한 묶음.
     */
    fun cards(shares: List<ShareInfo>, blocks: List<GraphBlock>, me: String, now: Long, muted: Set<String> = emptySet()): List<ShareFeedCard> {
        val byId = shares.filter { !it.ended && it.rootId !in muted }.associateBy { it.rootId }
        val since = now - DAYS * 86_400_000L
        val out = mutableListOf<ShareFeedCard>()
        blocks.asSequence()
            .filter { b -> b.ownerId.isNotEmpty() && b.ownerId != me && b.createdAt >= since && b.shareId != null && b.shareId in byId }
            .groupBy { it.shareId!! to it.ownerId }
            .forEach { (key, list) ->
                val share = byId.getValue(key.first)
                var run = mutableListOf<GraphBlock>()
                for (b in list.sortedBy { it.createdAt }) {
                    if (run.isNotEmpty() && b.createdAt - run.last().createdAt > GAP) {
                        out += card(share, key.second, run); run = mutableListOf()
                    }
                    run += b
                }
                if (run.isNotEmpty()) out += card(share, key.second, run)
            }
        return out.sortedByDescending { it.at }.take(MAX)
    }

    private fun card(share: ShareInfo, uid: String, run: List<GraphBlock>): ShareFeedCard {
        val recent = run.sortedByDescending { it.createdAt }
        return ShareFeedCard(share.rootId, share.name, uid, recent.map { it.id }, recent.map { it.title }, recent.first().createdAt)
    }

    /** 카드 머리 글: `@아이디님이 기록했어요` / `@아이디님이 3개 기록했어요`. */
    fun headline(card: ShareFeedCard, handle: String?): String {
        val who = handle?.let { "@$it" } ?: "멤버"
        return if (card.count == 1) "${who}님이 기록했어요" else "${who}님이 ${card.count}개 기록했어요"
    }

    /** 카드 본문: 타이틀 세 개까지와 "외 N개". */
    fun summary(card: ShareFeedCard): String {
        val shown = card.titles.distinct().take(3)
        val rest = card.count - card.titles.take(card.count).let { t -> t.count { it in shown } }
        return shown.joinToString(" · ") + if (rest > 0) " 외 ${rest}개" else ""
    }
}
