package com.arch.sns.core.data

import com.arch.sns.core.domain.composer.PublishField
import com.arch.sns.core.model.Visibility
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

sealed interface BlockOpsResult {
    data class Ok(val foreignLinkCount: Int = 0, val version: Int? = null) : BlockOpsResult
    data class Err(val code: String, val message: String) : BlockOpsResult
}

interface BlockOps {
    suspend fun republish(blockId: String, title: String, fields: List<PublishField> = emptyList()): BlockOpsResult
    suspend fun setVisibility(blockId: String, visibility: Visibility, preview: Boolean = false): BlockOpsResult
    suspend fun delete(blockId: String, preview: Boolean = false): BlockOpsResult
}

/** 인메모리·시드 블록용 오버레이. */
object LocalBlockOverrides {
    private val titles = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val visibility = java.util.concurrent.ConcurrentHashMap<String, Visibility>()
    private val fields = java.util.concurrent.ConcurrentHashMap<String, List<PublishField>>()
    private val deleted = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun titleOf(id: String, fallback: String): String = titles[id] ?: fallback

    fun visibilityOf(id: String, fallback: Visibility): Visibility = visibility[id] ?: fallback

    fun fieldsOf(id: String): List<PublishField>? = fields[id]

    fun isDeleted(id: String): Boolean = id in deleted

    fun putTitle(id: String, title: String) {
        titles[id] = title
    }

    fun putVisibility(id: String, value: Visibility) {
        visibility[id] = value
    }

    fun putFields(id: String, value: List<PublishField>) {
        fields[id] = value
    }

    fun markDeleted(id: String) {
        deleted += id
        titles.remove(id)
        visibility.remove(id)
        fields.remove(id)
    }

    fun clearForTests() {
        titles.clear()
        visibility.clear()
        fields.clear()
        deleted.clear()
    }
}

class LocalBlockOps(
    private val store: SocialStore,
) : BlockOps {
    override suspend fun republish(
        blockId: String,
        title: String,
        fields: List<PublishField>,
    ): BlockOpsResult {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return BlockOpsResult.Err("invalid_block", "title required")
        if (!owns(blockId)) return BlockOpsResult.Err("not_owner", "not owner")
        LocalBlockOverrides.putTitle(blockId, trimmed)
        if (fields.isNotEmpty()) LocalBlockOverrides.putFields(blockId, fields)
        val filled = fields.map { it.toFilledField() }
        store.update { snap ->
            val indexed = snap.ensureBlockIndex()
            val current = indexed.blocks[blockId]
            val updated = current?.copy(
                title = trimmed,
                fields = if (filled.isNotEmpty()) filled else current.fields,
            )
            indexed.copy(
                posts = indexed.posts.map { post ->
                    post.copy(
                        blocks = post.blocks.map { block ->
                            if (block.id != blockId) block
                            else block.copy(
                                title = trimmed,
                                fields = if (filled.isNotEmpty()) filled else block.fields,
                            )
                        },
                    )
                },
                blocks = if (updated != null) indexed.blocks + (blockId to updated) else indexed.blocks,
            )
        }
        return BlockOpsResult.Ok(version = 1)
    }

    override suspend fun setVisibility(
        blockId: String,
        visibility: Visibility,
        preview: Boolean,
    ): BlockOpsResult {
        if (!owns(blockId)) return BlockOpsResult.Err("not_owner", "not owner")
        val foreign = foreignCount(blockId)
        if (preview) return BlockOpsResult.Ok(foreignLinkCount = foreign)
        LocalBlockOverrides.putVisibility(blockId, visibility)
        store.update { snap ->
            val indexed = snap.ensureBlockIndex()
            indexed.copy(
                posts = indexed.posts.map { post ->
                    post.copy(
                        blocks = post.blocks.map { block ->
                            if (block.id == blockId) block.copy(visibility = visibility) else block
                        },
                    )
                },
                blocks = indexed.blocks.mapValues { (id, block) ->
                    if (id == blockId) block.copy(visibility = visibility) else block
                },
            )
        }
        return BlockOpsResult.Ok(foreignLinkCount = foreign)
    }

    override suspend fun delete(blockId: String, preview: Boolean): BlockOpsResult {
        if (!owns(blockId)) return BlockOpsResult.Err("not_owner", "not owner")
        val foreign = foreignCount(blockId)
        if (preview) return BlockOpsResult.Ok(foreignLinkCount = foreign)
        LocalBlockOverrides.markDeleted(blockId)
        store.update { snap ->
            snap.copy(
                posts = snap.posts.map { post ->
                    post.copy(
                        blocks = post.blocks.filterNot { it.id == blockId },
                        frames = post.frames.filterNot { it.blockId == blockId },
                    )
                },
            ).removeBlockIds(setOf(blockId))
        }
        return BlockOpsResult.Ok(foreignLinkCount = foreign)
    }

    private fun owns(blockId: String): Boolean {
        if (LocalBlockOverrides.isDeleted(blockId)) return false
        val me = store.currentUserId
        val snap = store.current().ensureBlockIndex()
        val owned = snap.blockOrNull(blockId)?.let { it.ownerId == me || snap.ownerOf(blockId) == me } == true
        if (owned) return true
        return com.arch.sns.core.domain.composer.FakeComposerData.myBlocks.any { it.id.value == blockId }
    }

    private fun foreignCount(blockId: String): Int {
        val me = store.currentUserId
        return store.current().posts.count { post ->
            post.authorId != me && post.blocks.any { it.id == blockId }
        }
    }
}

class CallableBlockOps(
    private val functions: FirebaseFunctions,
) : BlockOps {
    override suspend fun republish(
        blockId: String,
        title: String,
        fields: List<PublishField>,
    ): BlockOpsResult {
        val payload = buildMap {
            put("blockId", blockId)
            put("title", title)
            if (fields.isNotEmpty()) put("fields", fields.map { it.toWireMap() })
        }
        return call("republishBlock", payload) { map ->
            BlockOpsResult.Ok(version = (map["version"] as? Number)?.toInt())
        }
    }

    override suspend fun setVisibility(
        blockId: String,
        visibility: Visibility,
        preview: Boolean,
    ): BlockOpsResult {
        return call(
            "setBlockVisibility",
            mapOf(
                "blockId" to blockId,
                "visibility" to if (visibility == Visibility.Public) "public" else "private",
                "preview" to preview,
            ),
        ) { map ->
            BlockOpsResult.Ok(foreignLinkCount = (map["foreignLinkCount"] as? Number)?.toInt() ?: 0)
        }
    }

    override suspend fun delete(blockId: String, preview: Boolean): BlockOpsResult {
        return call(
            "deleteBlock",
            mapOf("blockId" to blockId, "preview" to preview),
        ) { map ->
            BlockOpsResult.Ok(foreignLinkCount = (map["foreignLinkCount"] as? Number)?.toInt() ?: 0)
        }
    }

    private suspend fun call(
        name: String,
        payload: Map<String, Any?>,
        ok: (Map<*, *>) -> BlockOpsResult,
    ): BlockOpsResult {
        return try {
            val result = functions.getHttpsCallable(name).call(payload).await()
            val map = result.getData() as? Map<*, *> ?: emptyMap<Any, Any>()
            ok(map)
        } catch (e: FirebaseFunctionsException) {
            BlockOpsResult.Err(mapCode(e), e.message.orEmpty())
        } catch (e: Exception) {
            BlockOpsResult.Err("block_ops_failed", e.message.orEmpty())
        }
    }

    private fun mapCode(e: FirebaseFunctionsException): String = when (e.code) {
        FirebaseFunctionsException.Code.PERMISSION_DENIED -> "not_owner"
        FirebaseFunctionsException.Code.UNAUTHENTICATED -> "unauthenticated"
        FirebaseFunctionsException.Code.NOT_FOUND -> "block_invalid"
        FirebaseFunctionsException.Code.ALREADY_EXISTS -> "name_taken"
        FirebaseFunctionsException.Code.FAILED_PRECONDITION -> "invalid_block"
        else -> "block_ops_failed"
    }
}

class BlockOpsUseCases(
    private val ops: BlockOps,
) {
    suspend fun republish(blockId: String, title: String, fields: List<PublishField> = emptyList()) =
        ops.republish(blockId, title, fields)
    suspend fun setVisibility(blockId: String, visibility: Visibility, preview: Boolean = false) =
        ops.setVisibility(blockId, visibility, preview)
    suspend fun delete(blockId: String, preview: Boolean = false) = ops.delete(blockId, preview)
}
