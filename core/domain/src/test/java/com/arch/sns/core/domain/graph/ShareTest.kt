package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTest {
    private val share = ShareInfo("r", "own", "여름휴가", mapOf("own" to "owner", "ed" to "editor", "vw" to "viewer"), mapOf("new" to "viewer"))
    private val shares = mapOf("r" to share)

    @Test
    fun rolesFollowTheServer() {
        assertEquals("owner", share.roleOf("own"))
        assertEquals("editor", share.roleOf("ed"))
        assertEquals("viewer", share.roleOf("vw"))
        assertEquals(null, share.roleOf("new"))
        assertEquals(null, share.copy(ended = true).roleOf("ed"))
        assertEquals("owner", share.copy(ended = true).roleOf("own"))
        assertTrue(share.canAdd("ed")); assertFalse(share.canAdd("vw"))
    }

    @Test
    fun editRules() {
        val mineAsEditor = GraphBlock("a", "식사", "도시락", ownerId = "ed", shareId = "r", mine = true)
        val othersBlock = GraphBlock("b", "식사", "국밥", ownerId = "own", shareId = "r", mine = false)
        // 편집은 묶음 안 모두 고침(2026-11-23).
        assertTrue(ShareRules.canEdit(mineAsEditor, "ed", shares))
        assertTrue(ShareRules.canEdit(othersBlock, "ed", shares))
        assertTrue(ShareRules.canEdit(mineAsEditor, "own", shares))
        assertFalse(ShareRules.canEdit(GraphBlock("c", "식사", "x", ownerId = "vw", shareId = "r"), "vw", shares))
        // 하위 더하기: 편집은 남의 기록 아래에도, 보기는 못 함
        assertTrue(ShareRules.canAddUnder(othersBlock, "ed", shares))
        assertFalse(ShareRules.canAddUnder(othersBlock, "vw", shares))
        // 공유가 아니면 내 기록만
        assertTrue(ShareRules.canEdit(GraphBlock("d", "k", "t"), "me", shares))
        assertFalse(ShareRules.canEdit(GraphBlock("e", "k", "t", mine = false), "me", shares))
    }

    @Test
    fun readsSharedFieldsFromWire() {
        val b = GraphWire.block("x", mapOf("keyword" to "식사", "title" to "국밥", "ownerId" to "own", "shareId" to "r"), 0, 0, mine = false)
        assertEquals("own", b.ownerId)
        assertEquals("r", b.shareId)
        assertEquals(null, GraphWire.block("y", mapOf("shareId" to ""), 0, 0).shareId)
        assertEquals("abc", ShareRules.handle(" @ABC "))
    }
}
