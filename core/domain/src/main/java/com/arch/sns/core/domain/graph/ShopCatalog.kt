package com.arch.sns.core.domain.graph

/**
 * 꾸미기 샵(2026-11-23). 스킨·글꼴·스킨별 토큰 팩.
 * - 무료: [claim] → 보유 후 [apply] 가능
 * - 유료: 가격만(결제 나중). 미보유면 적용 거부
 */

enum class ShopKind { Skin, Font, TokenPack }

/** 적용 자리. 스킨은 [Skin], 글꼴·토큰은 슬롯. */
enum class ShopSlot {
    Skin,
    HandFont,
    TitleFont,
    Stamp,
    Sticker,
}

data class ShopItem(
    val id: String,
    val kind: ShopKind,
    val title: String,
    /** 0이면 무료. 유료는 원 단위 표시만(결제 나중). */
    val priceWon: Int,
    /** 토큰 팩이 묶인 스킨 wire. 글꼴·스킨은 null. */
    val skinScope: String?,
    val slot: ShopSlot,
    /** UGC 미리보기 Storage 경로(번들은 null). */
    val previewPath: String? = null,
    val creatorUid: String? = null,
    val listingId: String? = null,
) {
    val free: Boolean get() = priceWon <= 0
}

/** 보유 + 지금 끼운 슬롯. */
data class UiShop(
    val owned: Set<String> = ShopCatalog.alwaysOwned,
    val handFontId: String = ShopCatalog.DEFAULT_HAND_FONT,
    val titleFontId: String = ShopCatalog.DEFAULT_TITLE_FONT,
    val stampPackId: String = ShopCatalog.DEFAULT_STAMP,
    val stickerPackId: String = ShopCatalog.DEFAULT_STICKER,
) {
    fun owns(id: String): Boolean = id in owned || id in ShopCatalog.alwaysOwned

    fun withClaim(id: String, index: ShopIndex = ShopIndex.Bundle): UiShop? {
        val item = index.byId(id) ?: return null
        if (!item.free && !owns(id)) return null
        return copy(owned = owned + id + ShopCatalog.alwaysOwned)
    }

    fun withApply(id: String, index: ShopIndex = ShopIndex.Bundle): UiShop? {
        val item = index.byId(id) ?: return null
        if (!owns(id) && !item.free) return null
        val next = if (owns(id)) this else withClaim(id, index) ?: return null
        return when (item.slot) {
            ShopSlot.Skin -> next // 스킨은 ui.skin 문서. 보유만.
            ShopSlot.HandFont -> next.copy(handFontId = id)
            ShopSlot.TitleFont -> next.copy(titleFontId = id)
            ShopSlot.Stamp -> next.copy(stampPackId = id)
            ShopSlot.Sticker -> next.copy(stickerPackId = id)
        }
    }

    fun wire(): Map<String, Any?> = mapOf(
        "owned" to owned.sorted(),
        "handFont" to handFontId,
        "titleFont" to titleFontId,
        "stampPack" to stampPackId,
        "stickerPack" to stickerPackId,
    )

    companion object {
        val Default = UiShop()

        fun fromWire(
            ownedRaw: List<*>?,
            hand: String?,
            title: String?,
            stamp: String?,
            sticker: String?,
            index: ShopIndex = ShopIndex.Bundle,
        ): UiShop {
            val owned = ownedRaw.orEmpty().mapNotNull { it as? String }.toSet() + ShopCatalog.alwaysOwned
            fun pick(raw: String?, fallback: String, slot: ShopSlot): String {
                val id = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return fallback
                val item = index.byId(id) ?: return fallback
                if (item.slot != slot) return fallback
                if (id !in owned && !item.free) return fallback
                return id
            }
            return UiShop(
                owned = owned,
                handFontId = pick(hand, ShopCatalog.DEFAULT_HAND_FONT, ShopSlot.HandFont),
                titleFontId = pick(title, ShopCatalog.DEFAULT_TITLE_FONT, ShopSlot.TitleFont),
                stampPackId = pick(stamp, ShopCatalog.DEFAULT_STAMP, ShopSlot.Stamp),
                stickerPackId = pick(sticker, ShopCatalog.DEFAULT_STICKER, ShopSlot.Sticker),
            )
        }
    }
}

object ShopCatalog {
    const val DEFAULT_HAND_FONT = "noto-sans"
    const val DEFAULT_TITLE_FONT = "noto-serif"
    const val DEFAULT_STAMP = "diary-stamp-basic"
    const val DEFAULT_STICKER = "diary-sticker-basic"

    val items: List<ShopItem> = listOf(
        ShopItem("default", ShopKind.Skin, "기본", 0, null, ShopSlot.Skin),
        ShopItem("diary", ShopKind.Skin, "다이어리", 0, null, ShopSlot.Skin),
        ShopItem(DEFAULT_TITLE_FONT, ShopKind.Font, "Noto Serif", 0, null, ShopSlot.TitleFont),
        ShopItem(DEFAULT_HAND_FONT, ShopKind.Font, "Noto Sans", 0, null, ShopSlot.HandFont),
        ShopItem("gaegu", ShopKind.Font, "Gaegu", 0, null, ShopSlot.HandFont),
        ShopItem("gowun-batang", ShopKind.Font, "Gowun Batang", 0, null, ShopSlot.TitleFont),
        // 유료 예시(결제 나중, 2026-11-23).
        ShopItem("premium-hand", ShopKind.Font, "손글씨 프리미엄", 3900, null, ShopSlot.HandFont),
        ShopItem(DEFAULT_STAMP, ShopKind.TokenPack, "기본 도장", 0, "diary", ShopSlot.Stamp),
        ShopItem(DEFAULT_STICKER, ShopKind.TokenPack, "기본 스티커", 0, "diary", ShopSlot.Sticker),
        ShopItem("diary-stamp-seal", ShopKind.TokenPack, "인장 도장", 2900, "diary", ShopSlot.Stamp),
        ShopItem("diary-sticker-washi", ShopKind.TokenPack, "와시 스티커", 2900, "diary", ShopSlot.Sticker),
    )

    val alwaysOwned: Set<String> = setOf(
        "default", "diary", DEFAULT_HAND_FONT, DEFAULT_TITLE_FONT, DEFAULT_STAMP, DEFAULT_STICKER,
    )

    private val byIdMap = items.associateBy { it.id }

    fun byId(id: String): ShopItem? = byIdMap[id]

    fun fonts(): List<ShopItem> = items.filter { it.kind == ShopKind.Font }

    fun skins(): List<ShopItem> = items.filter { it.kind == ShopKind.Skin }

    /** 꾸미기 탭: 지금 스킨 wire에 묶인 토큰(+ 스코프 없는 것). */
    fun tokensFor(skinWire: String?): List<ShopItem> {
        val scope = skinWire?.trim()?.lowercase().orEmpty()
        return items.filter { it.kind == ShopKind.TokenPack && (it.skinScope == null || it.skinScope == scope) }
    }
}
