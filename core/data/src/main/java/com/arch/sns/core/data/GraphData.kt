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


/** shares 문서 → [com.arch.sns.core.domain.graph.ShareInfo]. */
internal fun shareInfoOf(id: String, data: Map<String, Any?>): com.arch.sns.core.domain.graph.ShareInfo {
    fun roles(v: Any?): Map<String, String> = (v as? Map<*, *>).orEmpty().mapNotNull { (k, r) -> (k as? String)?.let { key -> (r as? String)?.let { key to it } } }.toMap()
    return com.arch.sns.core.domain.graph.ShareInfo(
        rootId = id,
        ownerUid = data["ownerUid"] as? String ?: "",
        name = data["name"] as? String ?: "",
        members = roles(data["members"]),
        pending = roles(data["pending"]),
        ended = data["ended"] == true,
    )
}

/** 묶음 이름 최대 글자 수(2026-11-11). */
internal const val GROUP_NAME_MAX = 20

/**
 * 서버 모드: 내 블록 전체를 실시간으로 읽는다(Firestore 오프라인 캐시가 다시 열 때 바뀐 것만 받게 한다).
 * 만들기와 다시 발행은 함수(createBlock, republishBlock)로.
 */
class FirestoreGraphRepository(
    private val db: FirebaseFirestore,
    private val functions: FirebaseFunctions?,
    private val uid: String,
    /** 기록 사진 올리기(2026-11-10). 없으면 사진을 올리지 못한다. */
    private val storage: com.google.firebase.storage.FirebaseStorage? = null,
    private val context: android.content.Context? = null,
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
                        // 기록 시간을 바꿨으면(recordedAt) 그 시간을 쓴다(2026-11-11).
                        createdAt = (doc.getTimestamp("recordedAt") ?: doc.getTimestamp("createdAt"))?.toDate()?.time ?: 0L,
                        updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
                    )
                }
                trySend(blocks)
            }
        awaitClose { registration.remove() }
    }

    override fun newBlockId(): String = db.collection("blocks").document().id

    // 종류 색(2026-11-10): users/{uid}/settings/keywordColors 문서 하나에 { colors: {종류: 0~9}, updatedAt }.
    private val colorsDoc get() = db.collection("users").document(uid).collection("settings").document("keywordColors")

    // 묶음 이름(2026-11-11): users/{uid}/settings/groupNames 문서 하나에 { names: {핵 기록 id: 이름}, updatedAt }.
    private val groupNamesDoc get() = db.collection("users").document(uid).collection("settings").document("groupNames")

    override fun observeGroupNames(): Flow<Map<String, String>> = callbackFlow {
        val registration = groupNamesDoc.addSnapshotListener { snapshot, _ ->
            val raw = snapshot?.get("names") as? Map<*, *>
            trySend(raw.orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? String)?.takeIf { it.isNotBlank() }?.let { key to it } } }.toMap())
        }
        awaitClose { registration.remove() }
    }

    override suspend fun setGroupName(coreId: String, name: String?) {
        val clean = name?.trim()?.take(GROUP_NAME_MAX)?.ifEmpty { null }
        runCatching {
            groupNamesDoc.set(
                mapOf(
                    "names" to mapOf(coreId to (clean ?: com.google.firebase.firestore.FieldValue.delete())),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                ),
                com.google.firebase.firestore.SetOptions.merge(),
            ).await()
        }
    }

    // 통계 설정(2026-11-14): users/{uid}/settings/statsPrefs 문서 하나에 { roles, methods, hidden, updatedAt }.
    private val statsPrefsDoc get() = db.collection("users").document(uid).collection("settings").document("statsPrefs")

    override fun observeStatsPrefs(): Flow<com.arch.sns.core.domain.graph.stats.StatsPrefs> = callbackFlow {
        val registration = statsPrefsDoc.addSnapshotListener { snapshot, _ ->
            trySend(com.arch.sns.core.domain.graph.stats.StatsPrefs.fromWire(snapshot?.get("roles") as? Map<*, *>, snapshot?.get("methods") as? Map<*, *>, snapshot?.get("hidden") as? List<*>))
        }
        awaitClose { registration.remove() }
    }

    override suspend fun saveStatsPrefs(prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs) {
        runCatching {
            statsPrefsDoc.set(
                mapOf(
                    "roles" to prefs.rolesWire(),
                    "methods" to prefs.methodsWire(),
                    "hidden" to prefs.hidden,
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                ),
            ).await()
        }
    }

    override fun observeKeywordColors(): Flow<Map<String, Int>> = callbackFlow {
        val registration = colorsDoc.addSnapshotListener { snapshot, _ ->
            val raw = snapshot?.get("colors") as? Map<*, *>
            trySend(raw.orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.toInt()?.let { key to it } } }.toMap())
        }
        awaitClose { registration.remove() }
    }

    override suspend fun setKeywordColor(keyword: String, index: Int) {
        runCatching {
            colorsDoc.set(
                mapOf("colors" to mapOf(keyword to index), "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()),
                com.google.firebase.firestore.SetOptions.merge(),
            ).await()
        }
    }

    override suspend fun create(
        blockId: String,
        keyword: String,
        title: String,
        fields: List<Map<String, Any?>>,
        asRecord: Boolean,
        photos: List<String>,
    ): GraphWriteResult = call(
        "createBlock",
        mapOf("blockId" to blockId, "keyword" to keyword, "title" to title, "fields" to fields, "asRecord" to asRecord, "photos" to photos),
        blockId,
    )

    override suspend fun delete(blockId: String): GraphWriteResult = call("deleteBlock", mapOf("blockId" to blockId), blockId)

    /** 묶음 지우기(2026-11-12): 서버 deleteGroup이 나무 전체를 한 번에. 오래 걸릴 수 있어 5분까지 기다린다. */
    override suspend fun deleteGroup(coreId: String, ids: List<String>, subtree: Boolean): GraphWriteResult =
        call("deleteGroup", mapOf("coreId" to coreId, "subtree" to subtree), coreId, timeoutMinutes = 5)

    override suspend fun setRecordedAt(blockId: String, at: Long): GraphWriteResult =
        call("setRecordedAt", mapOf("blockId" to blockId, "at" to at), blockId)

    // ---------- 공유 묶음(2026-11-13) ----------

    override val myUid: String get() = uid

    override fun observeShares(): Flow<List<com.arch.sns.core.domain.graph.ShareInfo>> = callbackFlow {
        val registration = db.collection("shares").whereArrayContains("memberIds", uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                // 규칙이 아직 배포되지 않았거나 잠깐 끊김: 공유 없이 연결 화면은 그대로.
                android.util.Log.w("ArchGraph", "공유 묶음 읽기 실패", error)
                trySend(emptyList())
                return@addSnapshotListener
            }
            trySend(snapshot?.documents.orEmpty().map { d -> shareInfoOf(d.id, d.data.orEmpty()) })
        }
        awaitClose { registration.remove() }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeShared(): Flow<List<GraphBlock>> = observeShares()
        .map { list -> list.map { it.rootId }.sorted() }
        .distinctUntilChanged()
        .flatMapLatest { ids ->
            if (ids.isEmpty()) flowOf(emptyList())
            else combine(ids.map { sharedBlocks(it) }) { parts -> parts.flatMap { it } }
        }

    /** 공유 묶음 하나의 남의 기록. 멤버에서 빠지면 읽기가 막혀 빈 목록. */
    private fun sharedBlocks(rootId: String): Flow<List<GraphBlock>> = callbackFlow {
        val registration = db.collection("blocks").whereEqualTo("shareId", rootId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            trySend(
                snapshot?.documents.orEmpty().filter { it.getString("ownerId") != uid }.map { doc ->
                    GraphWire.block(
                        id = doc.id,
                        data = doc.data.orEmpty(),
                        createdAt = (doc.getTimestamp("recordedAt") ?: doc.getTimestamp("createdAt"))?.toDate()?.time ?: 0L,
                        updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
                        mine = false,
                    )
                },
            )
        }
        awaitClose { registration.remove() }
    }

    override fun observeInvites(): Flow<List<com.arch.sns.core.domain.graph.ShareInvite>> = callbackFlow {
        val registration = db.collection("users").document(uid).collection("shareInvites").addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            trySend(
                snapshot?.documents.orEmpty().map { d ->
                    com.arch.sns.core.domain.graph.ShareInvite(
                        rootId = d.id,
                        ownerUid = d.getString("ownerUid").orEmpty(),
                        ownerHandle = d.getString("ownerHandle").orEmpty(),
                        name = d.getString("name").orEmpty(),
                        role = d.getString("role").orEmpty(),
                        createdAt = d.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                    )
                }.sortedByDescending { it.createdAt },
            )
        }
        awaitClose { registration.remove() }
    }

    override suspend fun people(uids: Collection<String>): Map<String, com.arch.sns.core.domain.graph.SharePerson> =
        uids.distinct().filter { it.isNotBlank() }.mapNotNull { id ->
            runCatching {
                val d = db.collection("users").document(id).get().await()
                if (!d.exists()) null
                else com.arch.sns.core.domain.graph.SharePerson(id, d.getString("handle").orEmpty(), d.getString("name").orEmpty(), d.getString("photoPath"))
            }.getOrNull()
        }.associateBy { it.uid }

    override suspend fun share(function: String, payload: Map<String, Any?>): GraphWriteResult =
        call(function, payload, payload["rootId"] as? String ?: "", timeoutMinutes = 2)

    override suspend fun rename(blockId: String, keyword: String, title: String, all: Boolean): GraphWriteResult =
        call("renameRecord", mapOf("blockId" to blockId, "keyword" to keyword, "title" to title, "all" to all), blockId, timeoutMinutes = 2)

    override suspend fun moveSame(blockId: String, fromParentId: String?): GraphWriteResult =
        call("moveSameRecords", mapOf("blockId" to blockId, "fromParentId" to fromParentId), blockId, timeoutMinutes = 2)

    /** CSV 가져오기(2026-11-13): 200줄을 서버가 계층부터 차례로 만든다. 2분까지 기다린다. */
    override suspend fun importRows(body: Map<String, Any?>): com.arch.sns.core.domain.graph.GraphImportResult {
        val fns = functions ?: return com.arch.sns.core.domain.graph.GraphImportResult.Err("functions_missing")
        return try {
            val res = fns.getHttpsCallable("importBlocks").apply { setTimeout(2, java.util.concurrent.TimeUnit.MINUTES) }.call(body).await()
            val data = res.getData() as? Map<*, *> ?: emptyMap<String, Any?>()
            fun int(k: String) = (data[k] as? Number)?.toInt() ?: 0
            com.arch.sns.core.domain.graph.GraphImportResult.Ok(
                created = int("created"),
                reused = int("reused"),
                merged = int("merged"),
                skipped = (data["skipped"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.map {
                    com.arch.sns.core.domain.graph.CsvProblem((it["row"] as? Number)?.toInt() ?: 0, it["reason"] as? String ?: "", it["key"] as? String)
                },
                rootIds = (data["rootIds"] as? List<*>).orEmpty().filterIsInstance<String>(),
            )
        } catch (e: FirebaseFunctionsException) {
            com.arch.sns.core.domain.graph.GraphImportResult.Err(e.reason() ?: "import_failed", e.firstItem("problem"), e.firstItem("key"))
        } catch (e: Exception) {
            android.util.Log.w("ArchGraph", "importBlocks 실패(서버에 닿기 전)", e)
            com.arch.sns.core.domain.graph.GraphImportResult.Err(if (e.isAuthProblem()) "unauthenticated" else "import_failed")
        }
    }

    /** 기록 사진: 줄인 원본(긴 변 2048px)과 작은 사진(256px)을 `users/{uid}/blocks/{blockId}/`에 올린다. */
    override suspend fun uploadPhoto(blockId: String, localPath: String): String? {
        val st = storage ?: return null
        val ctx = context ?: return null
        return runCatching {
            val (full, thumb) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                PhotoShrinker.shrink(ctx, localPath) to PhotoShrinker.shrink(ctx, localPath, maxSide = PhotoShrinker.THUMB_SIDE)
            }
            if (full == null || thumb == null) return null
            val name = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
            val path = "users/$uid/blocks/$blockId/$name.jpg"
            val meta = com.google.firebase.storage.StorageMetadata.Builder().setContentType("image/jpeg").build()
            st.reference.child(path).putBytes(full, meta).await()
            st.reference.child(GraphWire.thumbOf(path)).putBytes(thumb, meta).await()
            path
        }.onFailure { android.util.Log.w("ArchGraph", "기록 사진 올리기 실패", it) }.getOrNull()
    }

    override suspend fun republish(
        blockId: String,
        title: String,
        fields: List<Map<String, Any?>>,
        photos: List<String>?,
    ): GraphWriteResult = call(
        "republishBlock",
        buildMap {
            put("blockId", blockId); put("title", title); put("fields", fields)
            // 사진을 고쳤을 때만 보낸다(안 보내면 서버가 그대로 둔다).
            if (photos != null) put("photos", photos)
        },
        blockId,
    )

    override suspend fun seedSamples(sets: List<String>): GraphWriteResult {
        val fns = functions ?: return GraphWriteResult.Err("functions_missing")
        return try {
            val res = fns.getHttpsCallable("seedSamples").call(mapOf("sets" to sets)).await()
            GraphWriteResult.Ok(((res.getData() as? Map<*, *>)?.get("firstId") as? String).orEmpty())
        } catch (e: FirebaseFunctionsException) {
            GraphWriteResult.Err(e.reason() ?: "block_ops_failed")
        } catch (e: Exception) {
            android.util.Log.w("ArchGraph", "seedSamples 실패(서버에 닿기 전)", e)
            GraphWriteResult.Err(if (e.isAuthProblem()) "unauthenticated" else "block_ops_failed")
        }
    }

    private suspend fun call(name: String, payload: Map<String, Any?>, blockId: String, timeoutMinutes: Long? = null): GraphWriteResult {
        val fns = functions ?: return GraphWriteResult.Err("functions_missing")
        return try {
            fns.getHttpsCallable(name).apply { timeoutMinutes?.let { setTimeout(it, java.util.concurrent.TimeUnit.MINUTES) } }.call(payload).await()
            GraphWriteResult.Ok(blockId)
        } catch (e: FirebaseFunctionsException) {
            GraphWriteResult.Err(
                reason = e.reason() ?: "block_ops_failed",
                key = e.firstItem("key"),
                problem = e.firstItem("problem"),
            )
        } catch (e: Exception) {
            // 서버에 닿기 전에 실패(2026-11-10): 대개 로그인 토큰을 못 얻은 것("2 underlying tasks failed").
            // 에뮬레이터 데이터가 지워졌는데 앱에 예전 로그인이 남아 있을 때 난다.
            android.util.Log.w("ArchGraph", "$name 실패(서버에 닿기 전)", e)
            GraphWriteResult.Err(if (e.isAuthProblem()) "unauthenticated" else "block_ops_failed")
        }
    }
}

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
    /** 바꾼 기록 시간(id → 밀리초, 2026-11-11). 글에서 온 블록에도 쓰도록 따로 둔다. */
    private val times = MutableStateFlow<Map<String, Long>>(emptyMap())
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
                st.deleted.forEach { LocalBlockOverrides.markDeleted(it) }
            }
            loaded = true
        } finally {
            loadLock.unlock()
        }
    }

    private suspend fun persist() {
        persistence?.save(LocalGraphPersistence.State(edits.value, deleted.value, colors.value, times.value, groupNames.value))
    }

    override fun observeMine(): Flow<List<GraphBlock>> = kotlinx.coroutines.flow.flow {
        ensureLoaded()
        emitAll(observeLoaded())
    }

    private fun observeLoaded(): Flow<List<GraphBlock>> =
        combine(store.snapshot(), edits, deleted, times) { snap, changed, gone, at ->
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
                val b = at[it0.id]?.let { t -> it0.copy(createdAt = t) } ?: it0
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

    private val groupNames = MutableStateFlow<Map<String, String>>(emptyMap())

    // 통계 설정: 기기 모드에서는 앱을 켜 둔 동안만.
    private val statsPrefs = MutableStateFlow(com.arch.sns.core.domain.graph.stats.StatsPrefs())
    override fun observeStatsPrefs(): Flow<com.arch.sns.core.domain.graph.stats.StatsPrefs> = statsPrefs
    override suspend fun saveStatsPrefs(prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs) { statsPrefs.value = prefs }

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

/** 로그인 토큰을 못 얻어 실패했는가(원인 사슬에 인증 오류가 있거나, 호출 준비 작업이 실패). */
private fun Throwable.isAuthProblem(): Boolean =
    generateSequence(this) { it.cause }.take(8).any { t ->
        t is com.google.firebase.auth.FirebaseAuthException ||
            t.message?.contains("underlying tasks", ignoreCase = true) == true ||
            t.javaClass.simpleName.contains("FirebaseAuth")
    }
