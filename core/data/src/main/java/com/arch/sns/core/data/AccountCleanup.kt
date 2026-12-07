package com.arch.sns.core.data

import android.content.Context
import com.arch.sns.core.database.ArchDatabase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * 로그아웃과 계정 삭제 때 이 폰에 남은 그 사람의 데이터를 정리한다(2026-12-04).
 * 한 폰에서 계정을 바꿔도 앞 사람 것이 섞이지 않게, 지운 계정의 사본이 남지 않게.
 *
 * 늘: Firestore 기기 캐시, 사진 올리기 대기열, 글쓰기 임시글, 최근 검색어, 올리기 전 사진·공유 이미지 임시 파일.
 * 계정 삭제면 더: 이 폰에 남은 그 계정의 프로필 사본(auth), 내 양식 사본, 기기 저장 모드 기록.
 * 오류 보고 파일과 화면 설정(전체 화면 등)은 기기 것이라 둔다.
 * 실패해도 로그아웃은 막지 않는다. FirebaseAuth.signOut 전에 불러야 uid를 안다.
 */
object AccountCleanup {
    suspend fun clear(context: Context, deleted: Boolean) = withContext(NonCancellable + Dispatchers.IO) {
        val app = context.applicationContext
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        runCatching {
            val db = ArchDatabase.create(app)
            try {
                db.localDao().clearComposerDraft()
                db.uploadQueueDao().clearAll()
                if (deleted && uid != null) {
                    db.localDao().clearCuratorForms(uid)
                    db.localDao().clearLocalGraph(uid)
                }
            } finally {
                db.close()
            }
        }
        runCatching {
            app.getSharedPreferences("graph_view", Context.MODE_PRIVATE).edit().remove("recent_search").apply()
        }
        if (deleted && uid != null) {
            runCatching { MemoryAuthClient(PreferenceAuthStore(app)).forget(uid) }
        }
        listOf(
            File(app.filesDir, "composer-photos"),
            File(app.filesDir, "avatars"),
            File(app.cacheDir, "share"),
        ).forEach { dir -> runCatching { dir.deleteRecursively() } }
        // Firestore 캐시는 인스턴스를 닫은 뒤에만 지울 수 있다. 다음 로그인에서 getInstance()가 새로 연다.
        runCatching {
            val firestore = FirebaseFirestore.getInstance()
            firestore.terminate().await()
            firestore.clearPersistence().await()
        }
        Unit
    }
}
