package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopCatalogTest {
    @Test fun freeClaimAddsOwned() {
        val s = UiShop.Default.withClaim("gaegu")
        assertNotNull(s)
        assertTrue(s!!.owns("gaegu"))
    }

    @Test fun paidClaimWithoutOwnFails() {
        assertNull(UiShop.Default.withClaim("premium-hand"))
    }

    @Test fun freeApplySetsHandFont() {
        val s = UiShop.Default.withApply("gaegu")
        assertEquals("gaegu", s!!.handFontId)
        assertTrue(s.owns("gaegu"))
    }

    @Test fun paidApplyWithoutOwnFails() {
        assertNull(UiShop.Default.withApply("diary-stamp-seal"))
    }

    @Test fun fromWireDropsUnownedPaid() {
        val s = UiShop.fromWire(
            ownedRaw = emptyList<String>(),
            hand = "premium-hand",
            title = "gowun-batang",
            stamp = "diary-stamp-seal",
            sticker = null,
        )
        assertEquals(ShopCatalog.DEFAULT_HAND_FONT, s.handFontId)
        assertEquals("gowun-batang", s.titleFontId) // free
        assertEquals(ShopCatalog.DEFAULT_STAMP, s.stampPackId)
        assertTrue(s.owns("default"))
    }

    @Test fun tokensFilterBySkin() {
        val diary = ShopCatalog.tokensFor("diary").map { it.id }
        assertTrue(diary.contains("diary-stamp-basic"))
        assertTrue(diary.contains("diary-stamp-seal"))
        assertTrue(ShopCatalog.tokensFor("default").none { it.skinScope == "diary" })
    }
}
