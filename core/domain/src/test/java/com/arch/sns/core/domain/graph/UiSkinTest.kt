package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Test

class UiSkinTest {
    @Test
    fun fromWireAndHomeView() {
        assertEquals(UiSkinId.Default, UiSkinId.fromWire(null))
        assertEquals(UiSkinId.Diary, UiSkinId.fromWire("diary"))
        assertEquals(SkinHomeView.Orbit, UiSkin.of(UiSkinId.Default).homeView)
        assertEquals(SkinHomeView.Calendar, UiSkin.of(UiSkinId.Diary).homeView)
        assertEquals("diary", UiSkin.fromWire("DIARY").id.wire)
    }
}
