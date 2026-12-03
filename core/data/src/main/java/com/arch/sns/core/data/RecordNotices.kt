package com.arch.sns.core.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.arch.sns.core.network.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** 기록 앱 알림 한 줄(2026-12-03, 서버 notices.ts). */
data class RecordNotice(
    val id: String,
    val kind: Kind,
    val title: String,
    val body: String,
    val shareId: String?,
    val blockId: String?,
    val read: Boolean,
    val at: Long,
) {
    enum class Kind { ShareInvite, ShareRecord, ShareJoined, RecordHidden }
}

/**
 * 알림 설정. 없으면 모두 켬(12-03). 내 기록이 가려짐은 끌 수 없음.
 * [mutedShares]: 멤버 창에서 `알림 받기`를 끈 공유 기록(새 기록·새 멤버 알림을 안 받음).
 */
data class NoticeSettings(
    val push: Boolean = true,
    val shareInvite: Boolean = true,
    val mutedShares: Set<String> = emptySet(),
)

/**
 * 알림함·알림 설정·폰 푸시 토큰(2026-12-03). 기기 모드(memory·local)나 로그인 전이면 비어 있고 아무것도 하지 않는다.
 * 소셜 알림(팔로우·좋아요 등)은 1.0에서 보이지 않게 거른다.
 */
object RecordNotices {
    private val server get() = BuildConfig.BACKEND != "memory" && BuildConfig.BACKEND != "local"
    private val uid: String? get() = if (!server) null else runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()

    fun available(): Boolean = uid != null

    fun kindOf(raw: String?): RecordNotice.Kind? = when (raw) {
        "ShareInvite" -> RecordNotice.Kind.ShareInvite
        "ShareRecord" -> RecordNotice.Kind.ShareRecord
        "ShareJoined" -> RecordNotice.Kind.ShareJoined
        "Report" -> RecordNotice.Kind.RecordHidden
        else -> null
    }

    fun observe(): Flow<List<RecordNotice>> {
        val me = uid ?: return flowOf(emptyList())
        return callbackFlow {
            val reg = FirebaseFirestore.getInstance().collection("users").document(me).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING).limit(60)
                .addSnapshotListener { snap, err ->
                    if (err != null) { trySend(emptyList()); return@addSnapshotListener }
                    trySend(snap?.documents.orEmpty().mapNotNull { d ->
                        val kind = kindOf(d.getString("kind")) ?: return@mapNotNull null
                        RecordNotice(
                            id = d.id,
                            kind = kind,
                            title = d.getString("title").orEmpty().ifBlank { if (kind == RecordNotice.Kind.RecordHidden) "기록이 가려졌어요" else "알림" },
                            body = d.getString("body").orEmpty().ifBlank { if (kind == RecordNotice.Kind.RecordHidden) "내 기록이 신고 확인 중이라 다른 사람에게 보이지 않아요" else "" },
                            shareId = d.getString("shareId")?.takeIf { it.isNotBlank() },
                            blockId = d.getString("targetBlockId")?.takeIf { it.isNotBlank() },
                            read = d.getBoolean("read") == true,
                            at = (d.getTimestamp("updatedAt") ?: d.getTimestamp("createdAt"))?.toDate()?.time ?: 0L,
                        )
                    })
                }
            awaitClose { reg.remove() }
        }
    }

    suspend fun markRead(ids: List<String>) {
        val me = uid ?: return
        if (ids.isEmpty()) return
        runCatching {
            val db = FirebaseFirestore.getInstance()
            ids.chunked(400).forEach { part ->
                val batch = db.batch()
                part.forEach { batch.update(db.collection("users").document(me).collection("notifications").document(it), "read", true) }
                batch.commit().await()
            }
        }
    }

    fun observeSettings(): Flow<NoticeSettings> {
        val me = uid ?: return flowOf(NoticeSettings())
        return callbackFlow {
            val reg = FirebaseFirestore.getInstance().collection("users").document(me).collection("settings").document("notifications")
                .addSnapshotListener { snap, _ ->
                    fun b(k: String) = snap?.getBoolean(k) != false
                    val muted = (snap?.get("mutedShares") as? List<*>).orEmpty().filterIsInstance<String>().toSet()
                    trySend(NoticeSettings(b("push"), b("shareInvite"), muted))
                }
            awaitClose { reg.remove() }
        }
    }

    suspend fun saveSettings(s: NoticeSettings): Boolean {
        val me = uid ?: return false
        return runCatching {
            FirebaseFirestore.getInstance().collection("users").document(me).collection("settings").document("notifications").set(
                mapOf(
                    "push" to s.push, "shareInvite" to s.shareInvite,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
            true
        }.getOrDefault(false)
    }

    /** 멤버 창의 `알림 받기`: 이 공유 기록의 새 기록·새 멤버 알림을 끄거나 켠다. */
    suspend fun setShareMuted(shareId: String, muted: Boolean): Boolean {
        val me = uid ?: return false
        return runCatching {
            FirebaseFirestore.getInstance().collection("users").document(me).collection("settings").document("notifications").set(
                mapOf(
                    "mutedShares" to if (muted) FieldValue.arrayUnion(shareId) else FieldValue.arrayRemove(shareId),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
            true
        }.getOrDefault(false)
    }

    /** 로그인한 뒤 한 번: 이 기기를 푸시 대상으로 등록하고 설치 ID(FID)를 내 계정에 남긴다. */
    suspend fun registerThisDevice() {
        val me = uid ?: return
        runCatching {
            FirebaseMessaging.getInstance().register().await()
            saveToken(me, installationId())
        }
    }

    /** V1 등록에서는 이 설치 ID가 곧 푸시 토큰이다. */
    private suspend fun installationId(): String = FirebaseInstallations.getInstance().id.await()

    internal suspend fun saveToken(me: String, token: String) {
        if (token.isBlank() || token.length > 400) return
        FirebaseFirestore.getInstance().collection("users").document(me).collection("pushTokens").document(token)
            .set(mapOf("platform" to "android", "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
    }

    /** 로그아웃 전에: 이 기기로 더 보내지 않게 설치 ID를 지우고 등록을 해제한다. */
    suspend fun unregisterThisDevice() {
        val me = uid ?: return
        runCatching {
            val id = installationId()
            FirebaseFirestore.getInstance().collection("users").document(me).collection("pushTokens").document(id).delete().await()
            FirebaseMessaging.getInstance().unregister().await()
        }
    }

    const val CHANNEL = "arch_default"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "아치 알림", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "공유 초대, 공유 묶음의 새 기록, 내 기록이 가려졌을 때"
            })
        }
    }
}

/** 폰 푸시 받기(2026-12-03). 앱이 켜져 있을 때 온 알림도 알림줄에 띄운다. 누르면 앱을 연다(알림함으로). */
class ArchMessagingService : FirebaseMessagingService() {
    /** V1 등록: 설치 ID가 새로 등록될 때 불린다(옛 onNewToken은 V1에서 오지 않는다). */
    override fun onRegistered(installationId: String) {
        val me = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: return
        CoroutineScope(Dispatchers.IO).launch { runCatching { RecordNotices.saveToken(me, installationId) } }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val n = message.notification ?: return
        RecordNotices.ensureChannel(this)
        val open = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("route", message.data["route"] ?: "notices")
        } ?: return
        val pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val built = NotificationCompat.Builder(this, RecordNotices.CHANNEL)
            .setSmallIcon(applicationInfo.icon)
            .setContentTitle(n.title)
            .setContentText(n.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(n.body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val nm = getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.notify(n.tag ?: message.messageId ?: "arch", 0, built) }
    }
}
