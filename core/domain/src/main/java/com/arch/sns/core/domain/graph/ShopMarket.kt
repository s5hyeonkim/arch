package com.arch.sns.core.domain.graph

/**
 * 토큰 크리에이터 마켓(2026-11-23). 도장·스티커만. 운영자 승인 후 샵 노출.
 * 저작권: 자가 확인·신고. 자동 판별 없음.
 */

enum class ShopTokenKind(val wire: String, val slot: ShopSlot) {
    Stamp("stamp", ShopSlot.Stamp),
    Sticker("sticker", ShopSlot.Sticker);

    companion object {
        fun fromWire(raw: String?): ShopTokenKind? = when (raw?.trim()?.lowercase()) {
            "stamp" -> Stamp
            "sticker" -> Sticker
            else -> null
        }
    }
}

enum class ShopSubmissionStatus(val wire: String) {
    Pending("pending"),
    Approved("approved"),
    Rejected("rejected"),
    Removed("removed");

    companion object {
        fun fromWire(raw: String?): ShopSubmissionStatus =
            entries.firstOrNull { it.wire == raw?.trim()?.lowercase() } ?: Pending
    }
}

data class ShopSubmission(
    val id: String,
    val uid: String,
    val kind: ShopTokenKind,
    val title: String,
    val previewPath: String,
    val priceWon: Int,
    val attestOk: Boolean,
    val status: ShopSubmissionStatus,
    val rejectReason: String? = null,
    val reviewerId: String? = null,
    val createdAt: Long = 0L,
) {
    companion object {
        const val TITLE_MAX = 20

        fun validate(
            title: String,
            kind: ShopTokenKind?,
            previewPath: String,
            priceWon: Int,
            attestOk: Boolean,
        ): String? {
            if (!attestOk) return "attest_required"
            if (kind == null) return "kind_bad"
            val t = title.trim()
            if (t.isEmpty() || t.length > TITLE_MAX) return "title_bad"
            if (previewPath.isBlank()) return "preview_missing"
            if (priceWon < 0) return "price_bad"
            return null
        }
    }
}

data class ShopListing(
    val id: String,
    val itemId: String,
    val slot: ShopSlot,
    val skinScope: String,
    val title: String,
    val priceWon: Int,
    val previewPath: String,
    val creatorUid: String,
    val approvedAt: Long = 0L,
) {
    fun toItem(): ShopItem = ShopItem(
        id = itemId,
        kind = ShopKind.TokenPack,
        title = title,
        priceWon = priceWon,
        skinScope = skinScope,
        slot = slot,
        previewPath = previewPath,
        creatorUid = creatorUid,
        listingId = id,
    )

    companion object {
        fun fromSubmission(sub: ShopSubmission, listingId: String, publicPath: String, at: Long): ShopListing {
            val itemId = "ugc-${sub.id}"
            return ShopListing(
                id = listingId,
                itemId = itemId,
                slot = sub.kind.slot,
                skinScope = "diary",
                title = sub.title.trim().take(ShopSubmission.TITLE_MAX),
                priceWon = sub.priceWon.coerceAtLeast(0),
                previewPath = publicPath,
                creatorUid = sub.uid,
                approvedAt = at,
            )
        }
    }
}

/** 번들 + 원격 리스팅을 한 목록으로. */
data class ShopIndex(
    val items: List<ShopItem>,
) {
    private val map = items.associateBy { it.id }

    fun byId(id: String): ShopItem? = map[id]

    fun fonts(): List<ShopItem> = items.filter { it.kind == ShopKind.Font }

    fun skins(): List<ShopItem> = items.filter { it.kind == ShopKind.Skin }

    fun tokensFor(skinWire: String?): List<ShopItem> {
        val scope = skinWire?.trim()?.lowercase().orEmpty()
        return items.filter { it.kind == ShopKind.TokenPack && (it.skinScope == null || it.skinScope == scope) }
    }

    companion object {
        val Bundle = ShopIndex(ShopCatalog.items)

        fun merge(remote: List<ShopListing>): ShopIndex {
            val bundled = ShopCatalog.items
            val ids = bundled.map { it.id }.toSet()
            val extra = remote.map { it.toItem() }.filter { it.id !in ids }
            return ShopIndex(bundled + extra)
        }
    }
}
