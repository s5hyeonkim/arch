package com.arch.sns.core.data

import com.arch.sns.core.model.AppNotification
import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.model.User
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * 차단·신고·알림·팔로우(2026-11-16). [FirestoreSocialRepository]가 피드 가리기와 함께 쓴다.
 */
internal class FirestoreSocialSafety(
    private val db: FirebaseFirestore,
    private val currentUserId: String,
    private val functions: FirebaseFunctions?,
) {
    val blockedIds = MutableStateFlow<Set<String>>(emptySet())
    val reportedKeys = MutableStateFlow<Set<String>>(emptySet())
    private val blockedLock = Any()
    private var blockedListening = false

    fun observeBlocked(): Flow<List<User>> = callbackFlow {
        ensureBlockedListener()
        val registration = db.collection("blockings").whereEqualTo("blockerId", currentUserId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val ids = snapshot?.documents?.mapNotNull { it.getString("blockedId") }.orEmpty()
                launch {
                    val users = ids.mapNotNull { id ->
                        runCatching { db.collection("users").document(id).get().await().toUser() }.getOrNull()
                    }
                    trySend(users)
                }
            }
        awaitClose { registration.remove() }
    }

    suspend fun block(userId: String) {
        if (userId == currentUserId) return
        // 차단은 blockUser 함수만 한다(api.md). 상대가 나를 팔로우한 문서는 앱이 지울 수 없다.
        val callable = functions ?: return
        callable.getHttpsCallable("blockUser").call(mapOf("userId" to userId)).await()
    }

    fun observeNotifications(): Flow<List<AppNotification>> {
        ensureBlockedListener()
        val raw = callbackFlow {
            val registration = db.collection("users").document(currentUserId)
                .collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }
                    val documents = snapshot?.documents.orEmpty()
                    launch {
                        val actorIds = documents
                            .flatMap { it.stringList("actorIds") }
                            .distinct()
                        val names = actorIds.associateWith { id ->
                            runCatching {
                                val user = db.collection("users").document(id).get().await()
                                user.getString("displayName") ?: user.getString("name")
                            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "누군가"
                        }
                        trySend(documents.mapNotNull { it.toNotification(currentUserId, names) })
                    }
                }
            awaitClose { registration.remove() }
        }
        return combine(raw, blockedIds) { items, blocked ->
            items.mapNotNull { (actors, notice) ->
                if (actors.isNotEmpty() && actors.all { it in blocked }) null else notice
            }
        }
    }

    suspend fun report(
        kind: ReportTargetKind,
        targetId: String,
        reason: ReportReason,
        note: String,
        postId: String?,
    ): ReportResult {
        val trimmed = note.trim().take(500)
        if (reason == ReportReason.Other && trimmed.isBlank()) return ReportResult.Err("note_required")
        val wireId = reportTargetId(kind, targetId, postId) ?: return ReportResult.Err("missing")
        if (kind == ReportTargetKind.Post) {
            val post = runCatching { db.collection("posts").document(targetId).get().await() }.getOrNull()
            if (post == null || !post.exists()) return ReportResult.Err("missing")
            if (post.getString("visibility").equals("private", ignoreCase = true)) return ReportResult.Err("private")
        }
        val ownerId = runCatching { reportOwner(kind, targetId, postId) }.getOrNull()
            ?: return ReportResult.Err("missing")
        if (ownerId == currentUserId) return ReportResult.Err("self")
        val payload = mutableMapOf<String, Any>(
            "reporterId" to currentUserId,
            "target" to mapOf(
                "kind" to kind.name.lowercase(),
                "id" to wireId,
                "ownerId" to ownerId,
            ),
            "reason" to reason.name.lowercase(),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        if (trimmed.isNotEmpty()) payload["note"] = trimmed
        val ref = db.collection("reports").document("${currentUserId}_${kind.name.lowercase()}_$targetId")
        return runCatching {
            ref.set(payload).await()
            reportedKeys.value = reportedKeys.value + reportKey(kind, targetId)
            ReportResult.Ok
        }.getOrElse { error ->
            val denied = error is FirebaseFirestoreException &&
                error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            ReportResult.Err(if (denied) "already_reported" else "report_failed")
        }
    }

    suspend fun appeal(
        kind: ReportTargetKind,
        targetId: String,
        text: String,
        postId: String?,
    ): ReportResult {
        val trimmed = text.trim().take(200)
        if (trimmed.isBlank()) return ReportResult.Err("note_required")
        val wireId = reportTargetId(kind, targetId, postId) ?: return ReportResult.Err("missing")
        val callable = functions ?: return ReportResult.Err("appeal_failed")
        return runCatching {
            callable.getHttpsCallable("appealReport").call(
                mapOf(
                    "kind" to kind.name.lowercase(),
                    "targetId" to wireId,
                    "text" to trimmed,
                ),
            ).await()
            ReportResult.Ok
        }.getOrElse { ReportResult.Err("appeal_failed") }
    }

    private suspend fun reportOwner(kind: ReportTargetKind, targetId: String, postId: String?): String? =
        when (kind) {
            ReportTargetKind.Post -> {
                val post = db.collection("posts").document(targetId).get().await()
                if (!post.exists() || post.getString("visibility").equals("private", ignoreCase = true)) return null
                post.getString("authorId")
            }
            ReportTargetKind.User -> {
                val user = db.collection("users").document(targetId).get().await()
                if (user.exists()) targetId else null
            }
            ReportTargetKind.Comment -> {
                val parent = postId ?: return null
                val comment = db.collection("posts").document(parent).collection("comments").document(targetId).get().await()
                val post = db.collection("posts").document(parent).get().await()
                if (post.getString("visibility").equals("private", ignoreCase = true)) return null
                comment.getString("authorId")
            }
            // 블록의 주인은 그 블록을 넣은 글의 작성자와 다를 수 있다.
            ReportTargetKind.Block -> db.collection("blocks").document(targetId).get().await().getString("ownerId")
        }

    suspend fun markNotificationRead(id: String) {
        db.collection("users").document(currentUserId)
            .collection("notifications").document(id)
            .update("read", true)
            .await()
    }

    suspend fun unblock(userId: String) {
        val callable = functions ?: return
        callable.getHttpsCallable("unblockUser").call(mapOf("userId" to userId)).await()
    }

    suspend fun toggleFollow(userId: String) {
        if (userId == currentUserId || userId in blockedIds.value) return
        val ref = db.collection("follows").document(followId(currentUserId, userId))
        val snapshot = ref.get().await()
        if (snapshot.exists()) {
            ref.delete().await()
        } else {
            ref.set(
                mapOf(
                    "followerId" to currentUserId,
                    "followeeId" to userId,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }
    }

    /**
     * 규칙상 reports는 앱이 읽을 수 없다(신고자 보호). 내가 신고한 대상은 신고할 때
     * reportedKeys에 더한 것만 이 실행 동안 가린다.
     */
    fun ensureReportListener() = Unit

    fun ensureBlockedListener() {
        synchronized(blockedLock) {
            if (blockedListening) return
            blockedListening = true
        }
        // 규칙상 차단 문서는 차단한 사람만 읽는다. 나를 차단한 사람은 알 수 없으므로
        // 그쪽 글은 피드·검색에서 서버가 거른다(architecture.md "보안 규칙 요점").
        db.collection("blockings").whereEqualTo("blockerId", currentUserId)
            .addSnapshotListener { snapshot, _ ->
                blockedIds.value = snapshot?.documents?.mapNotNull { it.getString("blockedId") }?.toSet().orEmpty()
            }
    }

}
