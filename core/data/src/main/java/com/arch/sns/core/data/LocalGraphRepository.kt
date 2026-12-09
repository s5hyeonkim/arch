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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

/**
 * 기기 모드(local, 예시 데이터): 내 글의 블록을 그래프 블록으로 보이고, 만든 것과 고친 것은 기기 메모리에 둔다.
 * 상위 칸은 이 모드에서만 메모리에 남는다.
 */
class LocalGraphRepository(
    private val store: SocialStore,
    /** 있으면 연결 화면에서 만들고 고친 기록·지운 기록·종류 색을 Room에 저장한다(2026-11-10). 없으면 메모리에만. */
    private val dao: com.arch.sns.core.database.LocalDao? = null,
    /** 기록 사진을 앱 폴더로 옮겨 둔다(고른 사진 주소는 앱을 다시 켜면 못 읽을 수 있다). */
    private val context: android.content.Context? = null,
) : GraphRepository {
    private val edits = MutableStateFlow<Map<String, GraphBlock>>(emptyMap())
    private val deleted = MutableStateFlow<Set<String>>(emptySet())
    /** 바꾼 언제(id → 밀리초, 2026-11-11). 글에서 온 블록에도 쓰도록 따로 둔다. */
    private val times = MutableStateFlow<Map<String, Long>>(emptyMap())
    /** 계획 상태(id → planned|held|done, 2026-11-16). */
    private val statuses = MutableStateFlow<Map<String, String>>(emptyMap())
    /** 예정·보류 짧은 메모(id → 글, 2026-11-16). */
    private val notes = MutableStateFlow<Map<String, String>>(emptyMap())
    /** 본문(2026-11-30). */
    private val bodies = MutableStateFlow<Map<String, String>>(emptyMap())
    /** 기간 끝(2026-11-30). */
    private val ends = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val persistence = dao?.let { LocalGraphPersistence(it, store.currentUserId) }
    private val loadLock = kotlinx.coroutines.sync.Mutex()
    @Volatile private var loaded = false

    /** 처음 한 번 Room에서 읽어 온다. 지운 기록은 글에서 온 블록도 숨기도록 덮어쓰기 표에 다시 적는다. */
    private suspend fun ensureLoaded() {
        if (loaded) return
        loadLock.lock()
        try {
            if (loaded) return
            persistence?.load()?.let { st ->
                edits.value = st.blocks + edits.value
                deleted.value = st.deleted + deleted.value
                colors.value = st.colors + colors.value
                groupNames.value = st.groupNames + groupNames.value
                times.value = st.times + times.value
                statuses.value = st.statuses + statuses.value
                notes.value = st.notes + notes.value
                bodies.value = st.bodies + bodies.value
                ends.value = st.ends + ends.value
                st.deleted.forEach { LocalBlockOverrides.markDeleted(it) }
            }
            loaded = true
        } finally {
            loadLock.unlock()
        }
    }

    private suspend fun persist() {
        persistence?.save(LocalGraphPersistence.State(edits.value, deleted.value, colors.value, times.value, statuses.value, notes.value, groupNames.value, bodies.value, ends.value))
    }

    override fun observeMine(): Flow<List<GraphBlock>> = kotlinx.coroutines.flow.flow {
        ensureLoaded()
        emitAll(observeLoaded())
    }

    private fun observeLoaded(): Flow<List<GraphBlock>> =
        combine(store.snapshot(), edits, deleted, times, statuses) { snap, changed, gone, at, st ->
            Triple(snap to changed, gone to at, st)
        }.combine(kotlinx.coroutines.flow.combine(notes, bodies, ends) { a, b, c -> Triple(a, b, c) }) { pack, nb ->
            val (nt, bd, en) = nb
            val (snapChanged, goneAt, st) = pack
            val (snap, changed) = snapChanged
            val (gone, at) = goneAt
            val me = store.currentUserId
            val indexed = snap.ensureBlockIndex()
            val fromBlocks = indexed.allBlocks()
                .filter { block ->
                    val owner = block.ownerId.value.ifBlank { null } ?: indexed.ownerOf(block.id.value)
                    owner == me
                }
                .filterNot { LocalBlockOverrides.isDeleted(it.id.value) }
                .mapIndexed { i, b ->
                    val note = b.toNoteBlock()
                    GraphBlock(
                        id = note.id,
                        keyword = note.keyword,
                        title = LocalBlockOverrides.titleOf(note.id, note.title),
                        links = note.fields.mapNotNull { f ->
                            f.blockRef?.let { GraphLink(f.form.key, listOf(it.blockId), f.value) }
                        },
                        fields = note.fields.filter { it.blockRef == null }.map { GraphField(it.form.key, it.value) },
                        updatedAt = i.toLong(),
                        createdAt = i.toLong(),
                        archiveNo = note.archiveNo,
                    )
                }
            val byId = fromBlocks.associateBy { it.id }.toMutableMap()
            byId.putAll(changed)
            // 지운 기록은 빼고, 남은 기록에서 그 기록을 가리키던 상위·링크를 뗀다(서버 deleteBlock과 같게).
            byId.values.filter { it.id !in gone }.map { it0 ->
                var b = at[it0.id]?.let { t -> it0.copy(createdAt = t) } ?: it0
                st[it0.id]?.let { raw -> com.arch.sns.core.domain.graph.PlanStatus.parse(raw)?.let { s -> b = b.copy(planStatus = s) } }
                nt[it0.id]?.let { n -> b = b.copy(subtitle = n) }
                bd[it0.id]?.let { t -> b = b.copy(body = t) }
                en[it0.id]?.let { t -> b = b.copy(endAt = t) }
                if (b.parentId in gone || b.links.any { l -> l.targetIds.any { it in gone } }) {
                    b.copy(parentId = b.parentId.takeIf { it !in gone }, links = b.links.map { l -> l.copy(targetIds = l.targetIds.filterNot { it in gone }) })
                } else b
            }
        }

    override fun newBlockId(): String = "local-" + UUID.randomUUID().toString().take(12)

    private val colors = MutableStateFlow<Map<String, Int>>(emptyMap())

    override fun observeKeywordColors(): Flow<Map<String, Int>> = kotlinx.coroutines.flow.flow {
        ensureLoaded()
        emitAll(colors)
    }

    override suspend fun setKeywordColor(keyword: String, index: Int) {
        ensureLoaded()
        colors.update { it + (keyword to index) }
        persist()
    }

    // 기록 색(12-09): 기기 모드에서는 앱을 켜 둔 동안만.
    private val recordColors = MutableStateFlow<Map<String, Int>>(emptyMap())

    override fun observeRecordColors(): Flow<Map<String, Int>> = recordColors

    override suspend fun setRecordColor(key: String, index: Int?) {
        recordColors.update { if (index == null) it - key else it + (key to index) }
    }

    private val groupNames = MutableStateFlow<Map<String, String>>(emptyMap())

    // 통계 설정: 기기 모드에서는 앱을 켜 둔 동안만.
    private val statsPrefs = MutableStateFlow(com.arch.sns.core.domain.graph.stats.StatsPrefs())
    override fun observeStatsPrefs(): Flow<com.arch.sns.core.domain.graph.stats.StatsPrefs> = statsPrefs
    override suspend fun saveStatsPrefs(prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs) { statsPrefs.value = prefs }

    private val uiSkin = MutableStateFlow(com.arch.sns.core.domain.graph.UiSkin.Default)
    override fun observeUiSkin(): Flow<com.arch.sns.core.domain.graph.UiSkin> = uiSkin
    override suspend fun saveUiSkin(id: com.arch.sns.core.domain.graph.UiSkinId) {
        uiSkin.value = com.arch.sns.core.domain.graph.UiSkin.of(id)
    }

    private val uiShop = MutableStateFlow(com.arch.sns.core.domain.graph.UiShop.Default)
    private val shopListings = MutableStateFlow<List<com.arch.sns.core.domain.graph.ShopListing>>(emptyList())
    private val shopSubs = MutableStateFlow<List<com.arch.sns.core.domain.graph.ShopSubmission>>(emptyList())
    override fun observeShop(): Flow<com.arch.sns.core.domain.graph.UiShop> = uiShop
    override fun observeShopListings(): Flow<List<com.arch.sns.core.domain.graph.ShopListing>> = shopListings
    override fun observeMyShopSubmissions(): Flow<List<com.arch.sns.core.domain.graph.ShopSubmission>> = shopSubs
    override fun observePendingShopSubmissions(): Flow<List<com.arch.sns.core.domain.graph.ShopSubmission>> =
        shopSubs.map { list -> list.filter { it.status == com.arch.sns.core.domain.graph.ShopSubmissionStatus.Pending } }
    override val myUid: String get() = "local"

    /** 기기 모드 시네마 하트(shareRoot → photo → uid 집합). */
    private val cinemaHearts = MutableStateFlow<Map<String, Map<String, Set<String>>>>(emptyMap())

    override fun observeCinemaHearts(shareRootId: String): Flow<Map<String, com.arch.sns.core.domain.graph.CinemaHearts.Stat>> =
        cinemaHearts.map { all ->
            val byPhoto = all[shareRootId].orEmpty()
            com.arch.sns.core.domain.graph.CinemaHearts.tally(
                byPhoto.flatMap { (photo, uids) -> uids.map { photo to it } },
                byPhoto.keys,
                myUid,
            )
        }

    override suspend fun toggleCinemaHeart(shareRootId: String, photo: String): GraphWriteResult {
        val p = photo.trim()
        if (shareRootId.isBlank() || p.isEmpty()) return GraphWriteResult.Err("invalid_argument")
        cinemaHearts.update { all ->
            val root = all[shareRootId].orEmpty().toMutableMap()
            val set = root[p].orEmpty().toMutableSet()
            if (myUid in set) set.remove(myUid) else set.add(myUid)
            if (set.isEmpty()) root.remove(p) else root[p] = set
            all + (shareRootId to root)
        }
        return GraphWriteResult.Ok(shareRootId)
    }
    /** 기기 모드: 로그인 사용자=운영자로 검토 UI 확인용. */
    override fun shopOpsUids(): Set<String> = setOf("local")
    override suspend fun claimShopItem(id: String) {
        val index = com.arch.sns.core.domain.graph.ShopIndex.merge(shopListings.value)
        uiShop.update { it.withClaim(id, index) ?: it }
    }
    override suspend fun applyShopSlot(id: String) {
        val index = com.arch.sns.core.domain.graph.ShopIndex.merge(shopListings.value)
        uiShop.update { it.withApply(id, index) ?: it }
    }
    override suspend fun submitShopToken(
        kind: com.arch.sns.core.domain.graph.ShopTokenKind,
        title: String,
        previewPath: String,
        priceWon: Int,
        attestOk: Boolean,
    ): Result<String> {
        val err = com.arch.sns.core.domain.graph.ShopSubmission.validate(title, kind, previewPath, priceWon, attestOk)
        if (err != null) return Result.failure(IllegalArgumentException(err))
        val id = "sub-${System.currentTimeMillis()}"
        val sub = com.arch.sns.core.domain.graph.ShopSubmission(
            id = id,
            uid = "local",
            kind = kind,
            title = title.trim().take(com.arch.sns.core.domain.graph.ShopSubmission.TITLE_MAX),
            previewPath = previewPath,
            priceWon = priceWon.coerceAtLeast(0),
            attestOk = true,
            status = com.arch.sns.core.domain.graph.ShopSubmissionStatus.Pending,
            createdAt = System.currentTimeMillis(),
        )
        shopSubs.update { listOf(sub) + it }
        return Result.success(id)
    }
    override suspend fun reviewShopSubmission(id: String, approve: Boolean, rejectReason: String?): Result<Unit> {
        val cur = shopSubs.value.firstOrNull { it.id == id }
            ?: return Result.failure(IllegalArgumentException("missing"))
        if (cur.status != com.arch.sns.core.domain.graph.ShopSubmissionStatus.Pending) {
            return Result.failure(IllegalArgumentException("not_pending"))
        }
        if (approve) {
            val listingId = "L-$id"
            val publicPath = "shop/public/$listingId.jpg"
            val listing = com.arch.sns.core.domain.graph.ShopListing.fromSubmission(
                cur, listingId, publicPath, System.currentTimeMillis(),
            )
            shopListings.update { listOf(listing) + it }
            shopSubs.update { list ->
                list.map {
                    if (it.id == id) it.copy(
                        status = com.arch.sns.core.domain.graph.ShopSubmissionStatus.Approved,
                        reviewerId = "local-ops",
                    ) else it
                }
            }
        } else {
            shopSubs.update { list ->
                list.map {
                    if (it.id == id) it.copy(
                        status = com.arch.sns.core.domain.graph.ShopSubmissionStatus.Rejected,
                        rejectReason = rejectReason?.trim()?.take(200),
                        reviewerId = "local-ops",
                    ) else it
                }
            }
        }
        return Result.success(Unit)
    }
    override suspend fun reportRecord(blockId: String, ownerId: String, reason: String, note: String?): Result<Unit> = Result.success(Unit)

    override suspend fun reportShopListing(listingId: String, reason: String, note: String?): Result<Unit> {
        shopListings.update { it.filterNot { L -> L.id == listingId } }
        return Result.success(Unit)
    }

    // 길 찾기 줄 순서(2026-11-16): 기기 모드는 앱을 쓰는 동안만 기억한다.
    private val childOrders = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    override fun observeChildOrders(): Flow<Map<String, List<String>>> = childOrders
    override suspend fun setChildOrder(parentKey: String, keys: List<String>) {
        childOrders.update { if (keys.isEmpty()) it - parentKey else it + (parentKey to keys) }
    }

    override fun observeGroupNames(): Flow<Map<String, String>> = kotlinx.coroutines.flow.flow {
        ensureLoaded()
        emitAll(groupNames)
    }

    override suspend fun setGroupName(coreId: String, name: String?) {
        ensureLoaded()
        val clean = name?.trim()?.take(GROUP_NAME_MAX)?.ifEmpty { null }
        groupNames.update { if (clean == null) it - coreId else it + (coreId to clean) }
        persist()
    }

    /** 기록 사진: 앱 폴더(`files/blocks/{blockId}/`)에 줄여서 옮긴다. 옮기지 못하면 고른 주소 그대로. */
    override suspend fun uploadPhoto(blockId: String, localPath: String): String? {
        val ctx = context ?: return localPath
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val bytes = PhotoShrinker.shrink(ctx, localPath) ?: error("shrink")
                val dir = java.io.File(ctx.filesDir, "blocks/$blockId").apply { mkdirs() }
                val file = java.io.File(dir, UUID.randomUUID().toString().take(12) + ".jpg")
                file.writeBytes(bytes)
                file.absolutePath
            }.getOrDefault(localPath)
        }
    }

    override suspend fun create(
        blockId: String,
        keyword: String,
        title: String,
        fields: List<Map<String, Any?>>,
        asRecord: Boolean,
        photos: List<String>,
    ): GraphWriteResult {
        ensureLoaded()
        val now = System.currentTimeMillis()
        val no = edits.value.values.count { it.keyword == keyword } + 1
        edits.update {
            it + (blockId to GraphWire.block(blockId, mapOf("keyword" to keyword, "title" to title, "fields" to fields, "archiveNo" to no, "photos" to photos), now, now))
        }
        persist()
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun republish(
        blockId: String,
        title: String,
        fields: List<Map<String, Any?>>,
        photos: List<String>?,
    ): GraphWriteResult {
        ensureLoaded()
        val now = System.currentTimeMillis()
        val current = observeCurrent(blockId)
        LocalBlockOverrides.putTitle(blockId, title)
        edits.update {
            it + (
                blockId to GraphWire.block(
                    blockId,
                    mapOf("keyword" to (current?.keyword ?: ""), "title" to title, "fields" to fields, "archiveNo" to current?.archiveNo, "photos" to (photos ?: current?.photos.orEmpty())),
                    current?.createdAt ?: now,
                    now,
                )
                )
        }
        persist()
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun setRecordedAt(blockId: String, at: Long): GraphWriteResult {
        ensureLoaded()
        times.update { it + (blockId to at) }
        persist()
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun setPeriod(blockId: String, at: Long, end: Long?): GraphWriteResult {
        ensureLoaded()
        times.update { it + (blockId to at) }
        ends.update { if (end == null) it - blockId else it + (blockId to end) }
        persist()
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun setPlanStatus(blockId: String, status: com.arch.sns.core.domain.graph.PlanStatus): GraphWriteResult {
        ensureLoaded()
        statuses.update { it + (blockId to status.wire) }
        persist()
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun setSubtitle(blockId: String, subtitle: String?): GraphWriteResult {
        ensureLoaded()
        val cleaned = com.arch.sns.core.domain.graph.RecordSubtitle.clean(subtitle)
        notes.update { if (cleaned == null) it - blockId else it + (blockId to cleaned) }
        persist()
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun setBody(blockId: String, body: String?): GraphWriteResult {
        ensureLoaded()
        val cleaned = com.arch.sns.core.domain.graph.RecordBody.clean(body)
        bodies.update { if (cleaned == null) it - blockId else it + (blockId to cleaned) }
        persist()
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun delete(blockId: String): GraphWriteResult {
        ensureLoaded()
        LocalBlockOverrides.markDeleted(blockId)
        edits.update { it - blockId }
        // 지운 id를 남겨 두고, 보일 때 상위·링크를 뗀다(observeLoaded).
        deleted.update { it + blockId }
        persist()
        // 기록 사진 파일도 지운다.
        context?.let { ctx -> runCatching { java.io.File(ctx.filesDir, "blocks/$blockId").deleteRecursively() } }
        return GraphWriteResult.Ok(blockId)
    }

    private fun observeCurrent(blockId: String): GraphBlock? =
        edits.value[blockId] ?: store.current().ensureBlockIndex().blockOrNull(blockId)?.let {
            GraphBlock(it.id.value, it.keyword, it.title, archiveNo = it.archiveNo)
        }
}

