package com.arch.sns.core.data

import com.arch.sns.core.model.Visibility
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalBlockOpsTest {
    @Before
    fun clearOverrides() {
        LocalBlockOverrides.clearForTests()
    }

    @Test
    fun republishUpdatesSeedTitle() = runBlocking {
        val store = InMemorySocialStore()
        val ops = LocalBlockOps(store)
        val lookup = SnapshotBlockLookup(store)
        val id = "blk_mine_1"

        val result = ops.republish(id, "새 타이틀")
        assertTrue(result is BlockOpsResult.Ok)
        assertEquals("새 타이틀", LocalBlockOverrides.titleOf(id, "x"))
        assertEquals("새 타이틀", lookup.getMine(com.arch.sns.core.domain.model.BlockId(id))?.title)
    }

    @Test
    fun getMineReturnsSeedFieldsAndLinkedPosts() = runBlocking {
        val store = InMemorySocialStore()
        val lookup = SnapshotBlockLookup(store)
        val detail = lookup.getMine(com.arch.sns.core.domain.model.BlockId("blk_mine_1"))
        assertEquals("시음", detail?.keyword)
        assertEquals(3, detail?.fields?.size)
        assertEquals(1, lookup.listLinkedPosts(com.arch.sns.core.domain.model.BlockId("blk_mine_1")).size)
    }

    @Test
    fun deleteMarksSeedGone() = runBlocking {
        val store = InMemorySocialStore()
        val ops = LocalBlockOps(store)
        val id = "blk_mine_2"

        val preview = ops.delete(id, preview = true)
        assertTrue(preview is BlockOpsResult.Ok)

        val deleted = ops.delete(id)
        assertTrue(deleted is BlockOpsResult.Ok)
        assertTrue(LocalBlockOverrides.isDeleted(id))
    }

    @Test
    fun setVisibilityPrivate() = runBlocking {
        val store = InMemorySocialStore()
        val ops = LocalBlockOps(store)
        val id = "blk_mine_3"

        val result = ops.setVisibility(id, Visibility.Private)
        assertTrue(result is BlockOpsResult.Ok)
        assertEquals(Visibility.Private, LocalBlockOverrides.visibilityOf(id, Visibility.Public))
    }
}
