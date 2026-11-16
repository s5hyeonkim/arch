package com.arch.sns.core.data

import com.arch.sns.core.domain.composer.BlockDetail
import com.arch.sns.core.domain.composer.BlockLookup
import com.arch.sns.core.domain.composer.BlockSummary
import com.arch.sns.core.domain.composer.FakeComposerData
import com.arch.sns.core.domain.composer.LinkedPostRef
import com.arch.sns.core.domain.composer.PublishField
import com.arch.sns.core.domain.model.Block
import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.Visibility as DomainVisibility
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
            .filter { block ->
                val owner = block.ownerId.value.ifBlank { null } ?: snap.ownerOf(block.id.value)
                owner == me
            }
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
        val owner = block.ownerId.value.ifBlank { null } ?: snapshot.ownerOf(blockId.value)
        return block.toDetail()
            .copy(ownerId = owner, ownerHandle = owner?.let { snapshot.users[it]?.handle })
    }

    override suspend fun findPostWithBlock(blockId: BlockId): String? =
        store.current().postsLinking(blockId.value)
            .filter { it.visibility == ModelVisibility.Public }
            .maxByOrNull { it.createdAt }
            ?.id

    override suspend fun getMine(blockId: BlockId): BlockDetail? {
        if (LocalBlockOverrides.isDeleted(blockId.value)) return null
        val snap = store.current().ensureBlockIndex()
        val me = store.currentUserId
        val fromStore = snap.blockOrNull(blockId.value)
            ?.takeIf { block ->
                val owner = block.ownerId.value.ifBlank { null } ?: snap.ownerOf(block.id.value)
                owner == me
            }
        val base = fromStore?.toDetail()
            ?: seedDetails[blockId.value]
            ?: return null
        val fields = LocalBlockOverrides.fieldsOf(blockId.value) ?: base.fields
        val nextVis = LocalBlockOverrides.visibilityOf(blockId.value, base.visibility.toModel())
        return base.copy(
            title = LocalBlockOverrides.titleOf(blockId.value, base.title),
            visibility = nextVis.toDomain(),
            fields = fields,
        )
    }

    override suspend fun listLinkedPosts(blockId: BlockId): List<LinkedPostRef> {
        val me = store.currentUserId
        val fromStore = store.current().postsLinking(blockId.value)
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
                val owner = block.ownerId.value.ifBlank { null } ?: snap.ownerOf(block.id.value)
                owner != null && owner != me && block.visibility == DomainVisibility.Public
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
            // 같은 이름이 여러 상위에 있을 수 있다(2026-11-16). 그 분류의 내 기록에서 이름이 같은 것을 모아
            // 같은 기록은 하나로 접고, 상위 타이틀을 붙여 고르게 한다.
            val norm = com.arch.sns.core.domain.graph.ConnectionGraph.normalize(title)
            val snap = runCatching {
                db.collection("blocks").whereEqualTo("ownerId", uid).whereEqualTo("keyword", keyword).get().await()
            }.getOrNull() ?: return emptyList()
            val hits = snap.documents
                .filter { com.arch.sns.core.domain.graph.ConnectionGraph.normalize(it.getString("title").orEmpty()) == norm }
                .map { it.toMineSummary() }
            return withParentTitles(com.arch.sns.core.domain.composer.LinkChoices.fold(hits))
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
        return withParentTitles(snap.documents.map { it.toMineSummary() })
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toMineSummary() = BlockSummary(
        id = BlockId(id),
        keyword = getString("keyword").orEmpty(),
        title = getString("title").orEmpty(),
        mine = true,
        archiveNo = getLong("archiveNo")?.toInt(),
        parentId = getString("parentId"),
    )

    /** 상위 타이틀 채우기: 목록 안에 있으면 그대로, 없으면 읽는다(같은 이름을 경로로 가를 때 쓴다). */
    private suspend fun withParentTitles(list: List<BlockSummary>): List<BlockSummary> {
        val known = list.associate { it.id.value to it.title }.toMutableMap()
        for (pid in list.mapNotNull { it.parentId }.distinct().filter { it !in known }) {
            val doc = runCatching { db.collection("blocks").document(pid).get().await() }.getOrNull()
            if (doc != null && doc.exists()) known[pid] = doc.getString("title").orEmpty()
        }
        return list.map { b -> b.parentId?.let { known[it] }?.let { b.copy(parentTitle = it) } ?: b }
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
            visibility = visibilityFromWire(doc.getString("visibility")),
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
        return BlockDetail(
            id = blockId,
            keyword = doc.getString("keyword").orEmpty(),
            title = doc.getString("title").orEmpty(),
            visibility = visibilityFromWire(doc.getString("visibility")),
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

private fun Block.toSummary(mine: Boolean) = BlockSummary(
    id = id,
    keyword = keyword,
    title = title,
    mine = mine,
    archiveNo = archiveNo,
)

private fun Block.toDetail() = BlockDetail(
    id = id,
    keyword = keyword,
    title = title,
    visibility = visibility,
    fields = fields.map { field ->
        PublishField(field.key, field.type, field.value.takeUnless { it is FieldValue.Empty })
    },
    archiveNo = archiveNo,
)
