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
                    ).copy(endAt = doc.getTimestamp("recordedEnd")?.toDate()?.time)
                }
                trySend(blocks)
            }
        awaitClose { registration.remove() }
    }

    override fun newBlockId(): String = db.collection("blocks").document().id

    // 종류 색(2026-11-10): users/{uid}/settings/keywordColors 문서 하나에 { colors: {종류: 0~9}, updatedAt }.
    private val colorsDoc get() = db.collection("users").document(uid).collection("settings").document("keywordColors")

    // 기록 색(12-09): users/{uid}/settings/recordColors 문서 하나에 { colors: {분류|타이틀: 0~9}, updatedAt }.
    private val recordColorsDoc get() = db.collection("users").document(uid).collection("settings").document("recordColors")

    // 묶음 이름(2026-11-11): users/{uid}/settings/groupNames 문서 하나에 { names: {핵 기록 id: 이름}, updatedAt }.
    private val groupNamesDoc get() = db.collection("users").document(uid).collection("settings").document("groupNames")

    // 길 찾기 줄 순서(2026-11-16): users/{uid}/settings/childOrder 문서 하나에 { orders: {회차 id: [열쇠…]}, updatedAt }.
    private val childOrderDoc get() = db.collection("users").document(uid).collection("settings").document("childOrder")

    override fun observeChildOrders(): Flow<Map<String, List<String>>> = callbackFlow {
        val registration = childOrderDoc.addSnapshotListener { snapshot, _ ->
            val raw = snapshot?.get("orders") as? Map<*, *>
            trySend(raw.orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> key to (v as? List<*>).orEmpty().mapNotNull { it as? String } } }.toMap())
        }
        awaitClose { registration.remove() }
    }

    override suspend fun setChildOrder(parentKey: String, keys: List<String>) {
        runCatching {
            childOrderDoc.set(
                mapOf(
                    "orders" to mapOf(parentKey to (keys.take(300).ifEmpty { null } ?: com.google.firebase.firestore.FieldValue.delete())),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                ),
                com.google.firebase.firestore.SetOptions.merge(),
            ).await()
        }
    }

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
    // 보기 스킨(2026-11-23): users/{uid}/settings/ui 문서 { skin, updatedAt }.
    private val uiDoc get() = db.collection("users").document(uid).collection("settings").document("ui")

    override fun observeStatsPrefs(): Flow<com.arch.sns.core.domain.graph.stats.StatsPrefs> = callbackFlow {
        val registration = statsPrefsDoc.addSnapshotListener { snapshot, error ->
            // 읽기 오류면 건너뜀(12-07): 빈 설정으로 덮어 숨긴 줄이 사라지지 않게.
            if (error != null || snapshot == null) {
                android.util.Log.w("ArchStats", "statsPrefs listen failed", error)
                return@addSnapshotListener
            }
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
        }.onFailure { android.util.Log.w("ArchStats", "statsPrefs save failed", it) }
    }

    override fun observeUiSkin(): Flow<com.arch.sns.core.domain.graph.UiSkin> = callbackFlow {
        val registration = uiDoc.addSnapshotListener { snapshot, _ ->
            trySend(com.arch.sns.core.domain.graph.UiSkin.fromWire(snapshot?.getString("skin")))
        }
        awaitClose { registration.remove() }
    }

    override suspend fun saveUiSkin(id: com.arch.sns.core.domain.graph.UiSkinId) {
        runCatching {
            uiDoc.set(
                mapOf(
                    "skin" to id.wire,
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                ),
                com.google.firebase.firestore.SetOptions.merge(),
            ).await()
        }
    }

    // 꾸미기 샵(2026-11-23): users/{uid}/settings/shop { owned, handFont, titleFont, stampPack, stickerPack, updatedAt }.
    private val shopDoc get() = db.collection("users").document(uid).collection("settings").document("shop")

    override fun observeShop(): Flow<com.arch.sns.core.domain.graph.UiShop> = callbackFlow {
        val registration = shopDoc.addSnapshotListener { snapshot, _ ->
            trySend(
                com.arch.sns.core.domain.graph.UiShop.fromWire(
                    snapshot?.get("owned") as? List<*>,
                    snapshot?.getString("handFont"),
                    snapshot?.getString("titleFont"),
                    snapshot?.getString("stampPack"),
                    snapshot?.getString("stickerPack"),
                ),
            )
        }
        awaitClose { registration.remove() }
    }

    private suspend fun writeShop(shop: com.arch.sns.core.domain.graph.UiShop) {
        runCatching {
            shopDoc.set(
                shop.wire() + ("updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()),
                com.google.firebase.firestore.SetOptions.merge(),
            ).await()
        }
    }

    private suspend fun shopIndex(): com.arch.sns.core.domain.graph.ShopIndex {
        val remote = runCatching {
            db.collection("shopListings").get().await().documents.mapNotNull { parseListing(it) }
        }.getOrElse { emptyList() }
        return com.arch.sns.core.domain.graph.ShopIndex.merge(remote)
    }

    override suspend fun claimShopItem(id: String) {
        val cur = runCatching { shopDoc.get().await() }.getOrNull()
        val index = shopIndex()
        val base = com.arch.sns.core.domain.graph.UiShop.fromWire(
            cur?.get("owned") as? List<*>,
            cur?.getString("handFont"),
            cur?.getString("titleFont"),
            cur?.getString("stampPack"),
            cur?.getString("stickerPack"),
            index,
        )
        val next = base.withClaim(id, index) ?: return
        writeShop(next)
    }

    override suspend fun applyShopSlot(id: String) {
        val cur = runCatching { shopDoc.get().await() }.getOrNull()
        val index = shopIndex()
        val base = com.arch.sns.core.domain.graph.UiShop.fromWire(
            cur?.get("owned") as? List<*>,
            cur?.getString("handFont"),
            cur?.getString("titleFont"),
            cur?.getString("stampPack"),
            cur?.getString("stickerPack"),
            index,
        )
        val next = base.withApply(id, index) ?: return
        writeShop(next)
    }

    private fun parseListing(doc: com.google.firebase.firestore.DocumentSnapshot): com.arch.sns.core.domain.graph.ShopListing? {
        val slot = when (doc.getString("slot")) {
            "stamp" -> com.arch.sns.core.domain.graph.ShopSlot.Stamp
            "sticker" -> com.arch.sns.core.domain.graph.ShopSlot.Sticker
            else -> return null
        }
        val itemId = doc.getString("itemId")?.trim().orEmpty()
        val title = doc.getString("title")?.trim().orEmpty()
        val preview = doc.getString("previewPath")?.trim().orEmpty()
        val creator = doc.getString("creatorUid")?.trim().orEmpty()
        if (itemId.isEmpty() || title.isEmpty() || preview.isEmpty() || creator.isEmpty()) return null
        return com.arch.sns.core.domain.graph.ShopListing(
            id = doc.id,
            itemId = itemId,
            slot = slot,
            skinScope = doc.getString("skinScope")?.trim()?.ifEmpty { null } ?: "diary",
            title = title,
            priceWon = (doc.getLong("priceWon") ?: 0L).toInt().coerceAtLeast(0),
            previewPath = preview,
            creatorUid = creator,
            approvedAt = doc.getTimestamp("approvedAt")?.toDate()?.time ?: 0L,
        )
    }

    private fun parseSubmission(doc: com.google.firebase.firestore.DocumentSnapshot): com.arch.sns.core.domain.graph.ShopSubmission? {
        val kind = com.arch.sns.core.domain.graph.ShopTokenKind.fromWire(doc.getString("kind")) ?: return null
        val title = doc.getString("title")?.trim().orEmpty()
        val preview = doc.getString("previewPath")?.trim().orEmpty()
        val uid = doc.getString("uid")?.trim().orEmpty()
        if (title.isEmpty() || preview.isEmpty() || uid.isEmpty()) return null
        return com.arch.sns.core.domain.graph.ShopSubmission(
            id = doc.id,
            uid = uid,
            kind = kind,
            title = title,
            previewPath = preview,
            priceWon = (doc.getLong("priceWon") ?: 0L).toInt().coerceAtLeast(0),
            attestOk = doc.getBoolean("attestOk") == true,
            status = com.arch.sns.core.domain.graph.ShopSubmissionStatus.fromWire(doc.getString("status")),
            rejectReason = doc.getString("rejectReason"),
            reviewerId = doc.getString("reviewerId"),
            createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        )
    }

    override fun observeShopListings(): Flow<List<com.arch.sns.core.domain.graph.ShopListing>> = callbackFlow {
        val registration = db.collection("shopListings").addSnapshotListener { snap, _ ->
            trySend(snap?.documents.orEmpty().mapNotNull { parseListing(it) })
        }
        awaitClose { registration.remove() }
    }

    override fun observeMyShopSubmissions(): Flow<List<com.arch.sns.core.domain.graph.ShopSubmission>> = callbackFlow {
        val registration = db.collection("shopSubmissions").whereEqualTo("uid", uid)
            .addSnapshotListener { snap, _ ->
                trySend(snap?.documents.orEmpty().mapNotNull { parseSubmission(it) })
            }
        awaitClose { registration.remove() }
    }

    override fun observePendingShopSubmissions(): Flow<List<com.arch.sns.core.domain.graph.ShopSubmission>> = callbackFlow {
        val registration = db.collection("shopSubmissions").whereEqualTo("status", "pending")
            .addSnapshotListener { snap, _ ->
                trySend(snap?.documents.orEmpty().mapNotNull { parseSubmission(it) })
            }
        awaitClose { registration.remove() }
    }

    override fun shopOpsUids(): Set<String> =
        // 빌드/원격 설정으로 덮어쓸 수 있게. 비우면 검토 UI 숨김.
        (System.getProperty("arch.shopOpsUids") ?: "").split(',')
            .map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    override suspend fun submitShopToken(
        kind: com.arch.sns.core.domain.graph.ShopTokenKind,
        title: String,
        previewPath: String,
        priceWon: Int,
        attestOk: Boolean,
    ): Result<String> {
        val err = com.arch.sns.core.domain.graph.ShopSubmission.validate(title, kind, previewPath, priceWon, attestOk)
        if (err != null) return Result.failure(IllegalArgumentException(err))
        val id = db.collection("shopSubmissions").document().id
        return runCatching {
            db.collection("shopSubmissions").document(id).set(
                mapOf(
                    "uid" to uid,
                    "kind" to kind.wire,
                    "title" to title.trim().take(com.arch.sns.core.domain.graph.ShopSubmission.TITLE_MAX),
                    "previewPath" to previewPath,
                    "priceWon" to priceWon.coerceAtLeast(0),
                    "attestOk" to true,
                    "status" to "pending",
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                ),
            ).await()
            id
        }
    }

    override suspend fun reviewShopSubmission(id: String, approve: Boolean, rejectReason: String?): Result<Unit> {
        val fns = functions ?: return Result.failure(IllegalStateException("no_functions"))
        return runCatching {
            fns.getHttpsCallable("reviewShopSubmission").call(
                mapOf(
                    "id" to id,
                    "approve" to approve,
                    "rejectReason" to rejectReason,
                ),
            ).await()
            Unit
        }.recoverCatching { e ->
            if (e is FirebaseFunctionsException) throw IllegalStateException(e.message ?: "review_failed")
            throw e
        }
    }

    /** 기록 신고(2026-11-30): 앱이 `reports`에 직접 쓴다(규칙이 모양을 본다). 판정·숨기기는 함수 `judgeReport`. */
    override suspend fun reportRecord(blockId: String, ownerId: String, reason: String, note: String?): Result<Unit> {
        if (ownerId.isBlank() || ownerId == uid) return Result.failure(IllegalStateException("report_failed"))
        val payload = mutableMapOf<String, Any>(
            "reporterId" to uid,
            "target" to mapOf("kind" to "block", "id" to blockId, "ownerId" to ownerId),
            "reason" to reason,
            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
        )
        note?.trim()?.take(500)?.takeIf { it.isNotEmpty() }?.let { payload["note"] = it }
        return runCatching {
            // 같은 사람이 같은 기록을 두 번 내면 규칙이 막는다(덮어쓰기 = update 금지).
            db.collection("reports").document("${uid}_block_$blockId").set(payload).await()
            Unit
        }.recoverCatching { e ->
            val denied = e is com.google.firebase.firestore.FirebaseFirestoreException &&
                e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
            throw IllegalStateException(if (denied) "already_reported" else "report_failed")
        }
    }

    override suspend fun reportShopListing(listingId: String, reason: String, note: String?): Result<Unit> {
        val fns = functions ?: return Result.failure(IllegalStateException("no_functions"))
        return runCatching {
            fns.getHttpsCallable("reportShopListing").call(
                mapOf("listingId" to listingId, "reason" to reason, "note" to note),
            ).await()
            Unit
        }.recoverCatching { e ->
            if (e is FirebaseFunctionsException) throw IllegalStateException(e.message ?: "report_failed")
            throw e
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

    override fun observeRecordColors(): Flow<Map<String, Int>> = callbackFlow {
        val registration = recordColorsDoc.addSnapshotListener { snapshot, _ ->
            val raw = snapshot?.get("colors") as? Map<*, *>
            trySend(raw.orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.toInt()?.let { key to it } } }.toMap())
        }
        awaitClose { registration.remove() }
    }

    override suspend fun setRecordColor(key: String, index: Int?) {
        runCatching {
            recordColorsDoc.set(
                mapOf(
                    "colors" to mapOf(key to (index ?: com.google.firebase.firestore.FieldValue.delete())),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                ),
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

    /** 한 번에(2026-11-17): createBlock에 언제·상태·요약을 같이 보낸다. 예전 서버(meta 없음)면 만든 뒤 따로 함께 적는다. */
    override suspend fun createRecord(
        blockId: String,
        keyword: String,
        title: String,
        fields: List<Map<String, Any?>>,
        asRecord: Boolean,
        photos: List<String>,
        recordedAt: Long?,
        planStatus: com.arch.sns.core.domain.graph.PlanStatus?,
        subtitle: String?,
    ): GraphWriteResult {
        val fns = functions ?: return GraphWriteResult.Err("functions_missing")
        val payload = buildMap<String, Any?> {
            put("blockId", blockId); put("keyword", keyword); put("title", title); put("fields", fields)
            put("asRecord", asRecord); put("photos", photos)
            if (recordedAt != null) put("recordedAt", recordedAt)
            if (planStatus != null) put("planStatus", planStatus.wire)
            com.arch.sns.core.domain.graph.RecordSubtitle.clean(subtitle)?.let { put("subtitle", it) }
        }
        val res = try {
            fns.getHttpsCallable("createBlock").call(payload).await()
        } catch (e: FirebaseFunctionsException) {
            return GraphWriteResult.Err(reason = e.reason() ?: "block_ops_failed", key = e.firstItem("key"), problem = e.firstItem("problem"))
        } catch (e: Exception) {
            android.util.Log.w("ArchGraph", "createBlock 실패(서버에 닿기 전)", e)
            return GraphWriteResult.Err(if (e.isAuthProblem()) "unauthenticated" else "block_ops_failed")
        }
        val written = (res.getData() as? Map<*, *>)?.get("meta") == true
        if (!written) writeMeta(blockId, recordedAt, planStatus, subtitle)
        return GraphWriteResult.Ok(blockId)
    }

    override suspend fun delete(blockId: String): GraphWriteResult = call("deleteBlock", mapOf("blockId" to blockId), blockId)

    /** 묶음 지우기(2026-11-12): 서버 deleteGroup이 나무 전체를 한 번에. 오래 걸릴 수 있어 5분까지 기다린다. */
    override suspend fun deleteGroup(coreId: String, ids: List<String>, subtree: Boolean): GraphWriteResult =
        call("deleteGroup", mapOf("coreId" to coreId, "subtree" to subtree), coreId, timeoutMinutes = 5)

    override suspend fun setRecordedAt(blockId: String, at: Long): GraphWriteResult =
        call("setRecordedAt", mapOf("blockId" to blockId, "at" to at), blockId)

    override suspend fun setPeriod(blockId: String, at: Long, end: Long?): GraphWriteResult =
        call("setRecordedAt", mapOf("blockId" to blockId, "at" to at, "end" to end), blockId)

    override suspend fun setPlanStatus(blockId: String, status: com.arch.sns.core.domain.graph.PlanStatus): GraphWriteResult =
        call("setPlanStatus", mapOf("blockId" to blockId, "status" to status.wire), blockId)

    override suspend fun setSubtitle(blockId: String, subtitle: String?): GraphWriteResult =
        call(
            "setSubtitle",
            mapOf("blockId" to blockId, "subtitle" to (com.arch.sns.core.domain.graph.RecordSubtitle.clean(subtitle) ?: "")),
            blockId,
        )

    override suspend fun setBody(blockId: String, body: String?): GraphWriteResult =
        call(
            "setBody",
            mapOf("blockId" to blockId, "body" to (com.arch.sns.core.domain.graph.RecordBody.clean(body) ?: "")),
            blockId,
        )

    override suspend fun setPublicLink(blockId: String, on: Boolean, children: Boolean): GraphWriteResult =
        call("setPublicLink", mapOf("blockId" to blockId, "on" to on, "children" to children), blockId)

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

    /** 시네마 하트(2026-11-24): 묶음 아래 cinemaHeartLikes 한 컬렉션을 듣고 사진별로 모은다. */
    override fun observeCinemaHearts(shareRootId: String): Flow<Map<String, com.arch.sns.core.domain.graph.CinemaHearts.Stat>> =
        callbackFlow {
            if (shareRootId.isBlank()) {
                trySend(emptyMap())
                awaitClose { }
                return@callbackFlow
            }
            val registration = db.collection("shares").document(shareRootId).collection("cinemaHeartLikes")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        android.util.Log.w("ArchGraph", "시네마 하트 읽기 실패", error)
                        trySend(emptyMap())
                        return@addSnapshotListener
                    }
                    val pairs = snapshot?.documents.orEmpty().mapNotNull { d ->
                        val photo = d.getString("photo")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val liker = d.getString("uid")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        photo to liker
                    }
                    val photos = pairs.map { it.first }.toSet()
                    trySend(com.arch.sns.core.domain.graph.CinemaHearts.tally(pairs, photos, uid))
                }
            awaitClose { registration.remove() }
        }

    override suspend fun toggleCinemaHeart(shareRootId: String, photo: String): GraphWriteResult {
        val p = photo.trim()
        if (shareRootId.isBlank() || p.isEmpty()) return GraphWriteResult.Err("invalid_argument")
        val photoId = com.arch.sns.core.domain.graph.CinemaHearts.photoId(p)
        val ref = db.collection("shares").document(shareRootId).collection("cinemaHeartLikes")
            .document(com.arch.sns.core.domain.graph.CinemaHearts.likeDocId(p, uid))
        return try {
            if (ref.get().await().exists()) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "uid" to uid,
                        "photo" to p,
                        "photoId" to photoId,
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            GraphWriteResult.Ok(shareRootId)
        } catch (e: Exception) {
            android.util.Log.w("ArchGraph", "시네마 하트 실패", e)
            GraphWriteResult.Err(e.message ?: "cinema_heart_failed")
        }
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
                // 신고로 가린 남의 기록(moderation 있음)은 멤버에게도 안 보인다(2026-11-30). 주인은 자기 쪽 구독에서 그대로 봄.
                snapshot?.documents.orEmpty().filter { it.getString("ownerId") != uid && it.getString("moderation").isNullOrEmpty() }.map { doc ->
                    GraphWire.block(
                        id = doc.id,
                        data = doc.data.orEmpty(),
                        createdAt = (doc.getTimestamp("recordedAt") ?: doc.getTimestamp("createdAt"))?.toDate()?.time ?: 0L,
                        updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
                        mine = false,
                    ).copy(endAt = doc.getTimestamp("recordedEnd")?.toDate()?.time)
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

    override suspend fun uploadShopPreview(localPath: String): String? {
        val st = storage ?: return null
        val ctx = context ?: return null
        return runCatching {
            val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                PhotoShrinker.shrink(ctx, localPath, maxSide = 512)
            } ?: return null
            val name = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
            val path = "shop/$uid/$name.jpg"
            val meta = com.google.firebase.storage.StorageMetadata.Builder().setContentType("image/jpeg").build()
            st.reference.child(path).putBytes(bytes, meta).await()
            path
        }.onFailure { android.util.Log.w("ArchGraph", "샵 미리보기 올리기 실패", it) }.getOrNull()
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

