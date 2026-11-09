package com.arch.sns.core.data

import com.arch.sns.core.domain.composer.PublishFrame
import com.arch.sns.core.domain.composer.PublishRequest
import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.Visibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PublishWireTest {
    @Test
    fun wireMatchesApiFramesAndBlocks() {
        val wire = PublishRequest(
            requestId = "ignored",
            postId = PostId("Xk2pQ9abcdefghijKLMN"),
            title = "제목",
            body = "본문",
            visibility = Visibility.Public,
            frames = listOf(
                PublishFrame.Photo("users/u/posts/Xk2pQ9abcdefghijKLMN/0.jpg"),
                PublishFrame.NewBlock(
                    localId = "local",
                    blockId = BlockId("Bn81aZabcdefghijKLMN"),
                    keyword = "시음",
                    title = "글렌그란트",
                    fields = emptyList(),
                ),
                PublishFrame.Link(BlockId("Hq3mW0abcdefghijKLMN")),
            ),
        ).toWire()

        assertFalse(wire.containsKey("requestId"))
        assertFalse(wire.containsKey("templateAdditions"))
        assertEquals("Xk2pQ9abcdefghijKLMN", wire["postId"])
        assertEquals(
            listOf(
                mapOf("photo" to "users/u/posts/Xk2pQ9abcdefghijKLMN/0.jpg"),
                mapOf("block" to "Bn81aZabcdefghijKLMN"),
                mapOf("block" to "Hq3mW0abcdefghijKLMN"),
            ),
            wire["frames"],
        )
        val blocks = wire["blocks"] as List<*>
        val block = blocks.single() as Map<*, *>
        assertEquals("Bn81aZabcdefghijKLMN", block["id"])
        assertEquals("시음", block["keyword"])
        assertFalse(block.containsKey("kind"))
    }
}
