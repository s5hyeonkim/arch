package com.arch.sns.core.data

import com.arch.sns.core.domain.composer.BlockDetail
import com.arch.sns.core.domain.composer.BlockLookup
import com.arch.sns.core.domain.composer.BlockSummary
import com.arch.sns.core.domain.composer.FakeComposerData
import com.arch.sns.core.domain.composer.LinkedPostRef
import com.arch.sns.core.domain.composer.PublishField
import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.Visibility as DomainVisibility
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.Visibility as ModelVisibility
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** 인메모리 스냅샷(+시드)에서 내·남의 블록을 찾는다. */
class SnapshotBlockLookup(
    private val store: SocialStore,
    private val seedMine: List<BlockSummary> = FakeComposerData.myBlocks,
    private val seedPublic: List<BlockSummary> = FakeComposerData.publicBlocks,
    private val seedDetails: Map<String, BlockDetail> = FakeComposerData.myBlockDetails,
    private val seedLinked: Map<String, List<LinkedPostRef>> = FakeComposerData.linkedPosts,
) : BlockLookup {
    override suspend fun findMine(keyword: String, title: String): List<BlockSummary> =
        listMine().filter { match(it, keyword, title) }

    override suspend fun findPublic(keyword: String, title: String): List<BlockSummary> =
        (seedPublic + publicFromStore()).distinctBy { it.id.value }
            .filter { match(it, keyword, title) }

    override suspend fun listMine(): List<BlockSummary> {
        val snap = store.current().ensureBlockIndex()
        val me = store.currentUserId
        val fromStore = snap.allBlocks()
            .filter { it.ownerId == me || (it.ownerId == null && snap.ownerOf(it.id) == me) }
            .map { it.toSummary(mine = true) }
        return (fromStore + seedMine)
            .distinctBy { it.id.value }
            .filterNot { LocalBlockOverrides.isDeleted(it.id.value) }
            .map { block ->
                block.copy(
                    title = LocalBlockOverrides.titleOf(block.id.value, block.title),
                )
            }
    }

    override suspend fun getForCopy(blockId: BlockId): BlockDetail? {
        if (LocalBlockOverrides.isDeleted(blockId.value)) return null
        val snapshot = store.current().ensureBlockIndex()
        val block = snapshot.blockOrNull(blockId.value) ?: return seedDetails[blockId.value]
        val owner = block.ownerId ?: snapshot.ownerOf(blockId.value)
        return block.toDetail()
            .copy(ownerId = owner, ownerHandle = owner?.let { snapshot.users[it]?.handle })
    }

    override suspend fun findPostWithBlock(blockId: BlockId): String? =
        store.current().posts
            .filter { post ->
                post.visibility == ModelVisibility.Public &&
                    (post.frames.any { it.blockId == blockId.value } || post.blocks.any { it.id == blockId.value })
            }
            .maxByOrNull { it.createdAt }
            ?.id

    override suspend fun getMine(blockId: BlockId): BlockDetail? {
        if (LocalBlockOverrides.isDeleted(blockId.value)) return null
        val snap = store.current().ensureBlockIndex()
        val me = store.currentUserId
        val fromStore = snap.blockOrNull(blockId.value)
            ?.takeIf { it.ownerId == me || (it.ownerId == null && snap.ownerOf(it.id) == me) }
        val base = fromStore?.toDetail()
            ?: seedDetails[blockId.value]
            ?: return null
        val fields = LocalBlockOverrides.fieldsOf(blockId.value) ?: base.fields
        val modelVis = when (base.visibility) {
            DomainVisibility.Public -> ModelVisibility.Public
            DomainVisibility.Private -> ModelVisibility.Private
        }
        val nextVis = LocalBlockOverrides.visibilityOf(blockId.value, modelVis)
        return base.copy(
            title = LocalBlockOverrides.titleOf(blockId.value, base.title),
            visibility = when (nextVis) {
                ModelVisibility.Public -> DomainVisibility.Public
                ModelVisibility.Private -> DomainVisibility.Private
            },
            fields = fields,
        )
    }

    override suspend fun listLinkedPosts(blockId: BlockId): List<LinkedPostRef> {
        val me = store.currentUserId
        val fromStore = store.current().posts
            .filter { post -> post.blocks.any { it.id == blockId.value } || post.frames.any { it.blockId == blockId.value } }
            .map { post ->
                LinkedPostRef(
                    postId = PostId(post.id),
                    title = post.title.ifBlank { post.body.take(40) },
                    authorId = post.authorId,
                    mine = post.authorId == me,
                )
            }
        if (fromStore.isNotEmpty()) return fromStore
        return seedLinked[blockId.value].orEmpty()
    }

    private fun publicFromStore(): List<BlockSummary> {
        val me = store.currentUserId
        val snap = store.current().ensureBlockIndex()
        return snap.allBlocks()
            .filter { block ->
                val owner = block.ownerId ?: snap.ownerOf(block.id)
                owner != null && owner != me && block.visibility == ModelVisibility.Public
            }
            .map { it.toSummary(mine = false) }
    }

    private fun match(block: BlockSummary, keyword: String, title: String): Boolean {
        if (keyword.isNotBlank() && block.keyword != keyword) return false
        if (title.isNotBlank() && block.title != title) return false
        return true
    }
}

/** Firestore `blocks` / `blockNames` 조회. */
class FirestoreBlockLookup(
    private val db: FirebaseFirestore,
    private val uid: String,
) : BlockLookup {
    override suspend fun findMine(keyword: String, title: String): List<BlockSummary> {
        if (keyword.isBlank() && title.isBlank()) return listMine()
        if (keyword.isNotBlank() && title.isNotBlank()) {
            val nameKey = "${uid}_${keyword}_$title"
            val snap = db.collection("blockNames").document(nameKey).get().await()
            val blockId = snap.getString("blockId") ?: return emptyList()
            // 예약만 남고 블록이 지워진 경우 규칙이 읽기를 거부한다.
            val block = runCatching { db.collection("blocks").document(blockId).get().await() }.getOrNull()
            if (block == null || !block.exists()) return emptyList()
            return listOf(
                BlockSummary(
                    id = BlockId(blockId),
                    keyword = block.getString("keyword").orEmpty(),
                    title = block.getString("title").orEmpty(),
                    mine = true,
                ),
            )
        }
        return listMine().filter {
            (keyword.isBlank() || it.keyword == keyword) && (title.isBlank() || it.title == title)
        }
    }

    override suspend fun findPublic(keyword: String, title: String): List<BlockSummary> {
        if (keyword.isBlank()) return emptyList()
        val query = db.collection("blocks")
            .whereEqualTo("keyword", keyword)
            .whereEqualTo("listable", true)
            .limit(20)
        val snap = query.get().await()
        return snap.documents.mapNotNull { doc ->
            val owner = doc.getString("ownerId") ?: return@mapNotNull null
            if (owner == uid) return@mapNotNull null
            val t = doc.getString("title").orEmpty()
            if (title.isNotBlank() && t != title) return@mapNotNull null
            BlockSummary(BlockId(doc.id), doc.getString("keyword").orEmpty(), t, mine = false)
        }
    }

    override suspend fun listMine(): List<BlockSummary> {
        val snap = db.collection("blocks")
            .whereEqualTo("ownerId", uid)
            .limit(50)
            .get()
            .await()
        return snap.documents.map { doc ->
            BlockSummary(
                id = BlockId(doc.id),
                keyword = doc.getString("keyword").orEmpty(),
                title = doc.getString("title").orEmpty(),
                mine = true,
                archiveNo = doc.getLong("archiveNo")?.toInt(),
            )
        }
    }

    override suspend fun getForCopy(blockId: BlockId): BlockDetail? {
        // 남의 비공개 블록이면 규칙이 읽기를 거부한다.
        val doc = runCatching { db.collection("blocks").document(blockId.value).get().await() }.getOrNull()
        if (doc == null || !doc.exists()) return null
        val owner = doc.getString("ownerId")
        val handle = owner?.let { id ->
            runCatching { db.collection("users").document(id).get().await().getString("handle") }.getOrNull()
        }
        return BlockDetail(
            id = blockId,
            keyword = doc.getString("keyword").orEmpty(),
            title = doc.getString("title").orEmpty(),
            visibility = if (doc.getString("visibility") == "private") DomainVisibility.Private else DomainVisibility.Public,
            fields = parseWireFields(doc.get("fields")),
            ownerId = owner,
            ownerHandle = handle?.ifBlank { null },
            archiveNo = doc.getLong("archiveNo")?.toInt(),
        )
    }

    override suspend fun findPostWithBlock(blockId: BlockId): String? {
        // 규칙: 링크는 공개 글이면 누구나 읽는다(postListable == true를 걸어야 목록 조회가 된다).
        val links = runCatching {
            db.collection("links")
                .whereEqualTo("blockId", blockId.value)
                .whereEqualTo("postListable", true)
                .limit(20)
                .get()
                .await()
        }.getOrNull() ?: return null
        return links.documents
            .maxByOrNull { it.getTimestamp("createdAt")?.seconds ?: 0L }
            ?.getString("postId")
    }

    override suspend fun getMine(blockId: BlockId): BlockDetail? {
        // 지워졌거나 남의 비공개 블록이면 규칙이 읽기를 거부한다.
        val doc = runCatching { db.collection("blocks").document(blockId.value).get().await() }.getOrNull()
        if (doc == null || !doc.exists() || doc.getString("ownerId") != uid) return null
        val visibility = when (doc.getString("visibility")) {
            "private" -> DomainVisibility.Private
            else -> DomainVisibility.Public
        }
        return BlockDetail(
            id = blockId,
            keyword = doc.getString("keyword").orEmpty(),
            title = doc.getString("title").orEmpty(),
            visibility = visibility,
            fields = parseWireFields(doc.get("fields")),
        )
    }

    override suspend fun listLinkedPosts(blockId: BlockId): List<LinkedPostRef> {
        // 내 블록의 링크. 규칙이 목록 쿼리를 허락하려면 blockOwnerId == 나 조건이 있어야 한다.
        val links = db.collection("links")
            .whereEqualTo("blockId", blockId.value)
            .whereEqualTo("blockOwnerId", uid)
            .limit(40)
            .get()
            .await()
        return links.documents.mapNotNull { link ->
            val postId = link.getString("postId") ?: return@mapNotNull null
            val authorId = link.getString("postAuthorId").orEmpty()
            // 남의 비공개 글은 읽기가 거부된다. 목록에서 뺀다.
            val post = runCatching { db.collection("posts").document(postId).get().await() }.getOrNull()
            if (post == null || !post.exists()) return@mapNotNull null
            LinkedPostRef(
                postId = PostId(postId),
                title = post.getString("title").orEmpty().ifBlank { post.getString("body").orEmpty().take(40) },
                authorId = authorId,
                mine = authorId == uid,
            )
        }
    }
}

private fun NoteBlock.toSummary(mine: Boolean) = BlockSummary(
    id = BlockId(id),
    keyword = keyword,
    title = title,
    mine = mine,
    archiveNo = archiveNo,
)

private fun NoteBlock.toDetail() = BlockDetail(
    id = BlockId(id),
    keyword = keyword,
    title = title,
    visibility = when (visibility) {
        ModelVisibility.Public -> DomainVisibility.Public
        ModelVisibility.Private -> DomainVisibility.Private
    },
    fields = fields.map { it.toPublishField() },
    archiveNo = archiveNo,
)
