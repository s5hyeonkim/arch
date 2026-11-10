package com.arch.sns.core.data

import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphField
import com.arch.sns.core.domain.graph.GraphLink
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.GraphWriteResult
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

/**
 * 서버 모드: 내 블록 전체를 실시간으로 읽는다(Firestore 오프라인 캐시가 다시 열 때 바뀐 것만 받게 한다).
 * 만들기와 다시 발행은 함수(createBlock, republishBlock)로.
 */
class FirestoreGraphRepository(
    private val db: FirebaseFirestore,
    private val functions: FirebaseFunctions?,
    private val uid: String,
) : GraphRepository {

    override fun observeMine(): Flow<List<GraphBlock>> = callbackFlow {
        val registration = db.collection("blocks")
            .whereEqualTo("ownerId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val blocks = snapshot?.documents.orEmpty().map { doc ->
                    GraphWire.block(
                        id = doc.id,
                        data = doc.data.orEmpty(),
                        createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                        updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
                    )
                }
                trySend(blocks)
            }
        awaitClose { registration.remove() }
    }

    override fun newBlockId(): String = db.collection("blocks").document().id

    override suspend fun create(
        blockId: String,
        keyword: String,
        title: String,
        fields: List<Map<String, Any?>>,
        asRecord: Boolean,
    ): GraphWriteResult = call(
        "createBlock",
        mapOf("blockId" to blockId, "keyword" to keyword, "title" to title, "fields" to fields, "asRecord" to asRecord),
        blockId,
    )

    override suspend fun delete(blockId: String): GraphWriteResult = call("deleteBlock", mapOf("blockId" to blockId), blockId)

    override suspend fun republish(
        blockId: String,
        title: String,
        fields: List<Map<String, Any?>>,
    ): GraphWriteResult = call(
        "republishBlock",
        mapOf("blockId" to blockId, "title" to title, "fields" to fields),
        blockId,
    )

    private suspend fun call(name: String, payload: Map<String, Any?>, blockId: String): GraphWriteResult {
        val fns = functions ?: return GraphWriteResult.Err("functions_missing")
        return try {
            fns.getHttpsCallable(name).call(payload).await()
            GraphWriteResult.Ok(blockId)
        } catch (e: FirebaseFunctionsException) {
            GraphWriteResult.Err(
                reason = e.reason() ?: "block_ops_failed",
                key = e.firstItem("key"),
                problem = e.firstItem("problem"),
            )
        } catch (e: Exception) {
            GraphWriteResult.Err("block_ops_failed")
        }
    }
}

/**
 * 기기 모드(local, 예시 데이터): 내 글의 블록을 그래프 블록으로 보이고, 만든 것과 고친 것은 기기 메모리에 둔다.
 * 상위 칸은 이 모드에서만 메모리에 남는다.
 */
class LocalGraphRepository(
    private val store: SocialStore,
) : GraphRepository {
    private val edits = MutableStateFlow<Map<String, GraphBlock>>(emptyMap())

    override fun observeMine(): Flow<List<GraphBlock>> =
        combine(store.snapshot(), edits) { snap, changed ->
            val me = store.currentUserId
            val fromPosts = snap.posts
                .filter { it.authorId == me }
                .flatMap { it.blocks }
                .distinctBy { it.id }
                .filterNot { LocalBlockOverrides.isDeleted(it.id) }
                .mapIndexed { i, b ->
                    GraphBlock(
                        id = b.id,
                        keyword = b.keyword,
                        title = LocalBlockOverrides.titleOf(b.id, b.title),
                        links = b.fields.mapNotNull { f ->
                            f.blockRef?.let { GraphLink(f.form.key, listOf(it.blockId), f.value) }
                        },
                        fields = b.fields.filter { it.blockRef == null }.map { GraphField(it.form.key, it.value) },
                        updatedAt = i.toLong(),
                        createdAt = i.toLong(),
                    )
                }
            val byId = fromPosts.associateBy { it.id }.toMutableMap()
            byId.putAll(changed)
            byId.values.toList()
        }

    override fun newBlockId(): String = "local-" + UUID.randomUUID().toString().take(12)

    override suspend fun create(
        blockId: String,
        keyword: String,
        title: String,
        fields: List<Map<String, Any?>>,
        asRecord: Boolean,
    ): GraphWriteResult {
        val now = System.currentTimeMillis()
        val no = edits.value.values.count { it.keyword == keyword } + 1
        edits.update {
            it + (blockId to GraphWire.block(blockId, mapOf("keyword" to keyword, "title" to title, "fields" to fields, "archiveNo" to no), now, now))
        }
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun republish(
        blockId: String,
        title: String,
        fields: List<Map<String, Any?>>,
    ): GraphWriteResult {
        val now = System.currentTimeMillis()
        val current = observeCurrent(blockId)
        LocalBlockOverrides.putTitle(blockId, title)
        edits.update {
            it + (
                blockId to GraphWire.block(
                    blockId,
                    mapOf("keyword" to (current?.keyword ?: ""), "title" to title, "fields" to fields, "archiveNo" to current?.archiveNo),
                    current?.createdAt ?: now,
                    now,
                )
                )
        }
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun delete(blockId: String): GraphWriteResult {
        LocalBlockOverrides.markDeleted(blockId)
        edits.update { it - blockId }
        // 남은 블록에서 이 블록을 가리키던 상위·링크를 뗀다(서버 deleteBlock과 같게).
        edits.update { m -> m.mapValues { (_, b) -> if (b.parentId == blockId || b.links.any { blockId in it.targetIds }) b.copy(parentId = b.parentId.takeIf { it != blockId }, links = b.links.map { l -> l.copy(targetIds = l.targetIds - blockId) }) else b } }
        return GraphWriteResult.Ok(blockId)
    }

    private fun observeCurrent(blockId: String): GraphBlock? =
        edits.value[blockId] ?: store.current().posts.flatMap { it.blocks }.firstOrNull { it.id == blockId }?.let {
            GraphBlock(it.id, it.keyword, it.title)
        }
}
