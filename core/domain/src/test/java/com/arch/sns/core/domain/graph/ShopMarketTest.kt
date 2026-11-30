package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopMarketTest {
    @Test fun validateRequiresAttest() {
        assertEquals(
            "attest_required",
            ShopSubmission.validate("도장", ShopTokenKind.Stamp, "shop/u/1.webp", 0, attestOk = false),
        )
        assertNull(ShopSubmission.validate("도장", ShopTokenKind.Stamp, "shop/u/1.webp", 0, attestOk = true))
    }

    @Test fun mergeAddsRemoteTokens() {
        val listing = ShopListing(
            id = "L1",
            itemId = "ugc-s1",
            slot = ShopSlot.Stamp,
            skinScope = "diary",
            title = "내 도장",
            priceWon = 0,
            previewPath = "shop/public/L1.webp",
            creatorUid = "u1",
        )
        val idx = ShopIndex.merge(listOf(listing))
        assertNotNull(idx.byId("ugc-s1"))
        assertTrue(idx.tokensFor("diary").any { it.id == "ugc-s1" })
        assertTrue(idx.tokensFor("default").none { it.id == "ugc-s1" })
    }

    @Test fun claimRemoteFree() {
        val listing = ShopListing(
            id = "L1", itemId = "ugc-s1", slot = ShopSlot.Stamp, skinScope = "diary",
            title = "내 도장", priceWon = 0, previewPath = "p", creatorUid = "u1",
        )
        val idx = ShopIndex.merge(listOf(listing))
        val s = UiShop.Default.withApply("ugc-s1", idx)
        assertEquals("ugc-s1", s!!.stampPackId)
        assertTrue(s.owns("ugc-s1"))
    }

    @Test fun fromSubmissionBuildsListing() {
        val sub = ShopSubmission(
            id = "s1", uid = "u1", kind = ShopTokenKind.Sticker, title = "스티커",
            previewPath = "shop/u1/s1.webp", priceWon = 0, attestOk = true, status = ShopSubmissionStatus.Pending,
        )
        val L = ShopListing.fromSubmission(sub, "L1", "shop/public/L1.jpg", 1L)
        assertEquals(ShopSlot.Sticker, L.slot)
        assertEquals("ugc-s1", L.itemId)
        assertEquals("diary", L.skinScope)
    }
}
