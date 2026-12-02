package com.arch.sns.core.data

import com.arch.sns.core.network.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * 앱이 꺼진 이유 보고하기(2026-12-01). 첫 화면 창(`CrashReport`)에서 [보고하기]를 누르면
 * `crashReports`에 오류 이름·스택·버전·기기를 남긴다. 서버가 없거나(기기 모드) 로그인 전이면 false(앱은 공유 창으로 넘긴다).
 */
object CrashReports {
    data class Headline(val name: String, val message: String)

    /** 저장된 글(첫 줄은 시각·스레드, 그다음 스택)에서 오류 이름과 메시지: `IllegalStateException`, `값이 없어요`. */
    fun headline(text: String): Headline {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.contains("thread=") && !it.startsWith("at ") }
            ?: return Headline("알 수 없는 오류", "")
        val cls = line.substringBefore(":").trim()
        val name = cls.substringAfterLast('.').ifBlank { cls }
        val message = if (line.contains(":")) line.substringAfter(":").trim() else ""
        return Headline(name, message)
    }

    suspend fun send(text: String, appVersion: String, device: String, sdk: Int): Boolean {
        if (BuildConfig.BACKEND == "memory" || BuildConfig.BACKEND == "local") return false
        return runCatching {
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return false
            val h = headline(text)
            FirebaseFirestore.getInstance().collection("crashReports").add(
                mapOf(
                    "uid" to uid,
                    "error" to (h.name + if (h.message.isNotEmpty()) ": ${h.message}" else "").take(300),
                    "stack" to text.take(8000),
                    "appVersion" to appVersion.take(40),
                    "device" to device.take(80),
                    "sdk" to sdk,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            true
        }.getOrDefault(false)
    }
}
