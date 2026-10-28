package com.arch.sns.core.network

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class FirestoreSession(context: Context) {
    val firestore: FirebaseFirestore?
    val uid: String?

    init {
        if (BuildConfig.BACKEND == "emulator" && FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context, DEMO_OPTIONS)
            FirebaseFirestore.getInstance().useEmulator(BuildConfig.EMULATOR_HOST, 8080)
            FirebaseAuth.getInstance().useEmulator(BuildConfig.EMULATOR_HOST, 9099)
        }
        // memory 이면 google-services.json이 있어도 Firebase를 쓰지 않는다.
        if (BuildConfig.BACKEND == "memory" || FirebaseApp.getApps(context).isEmpty()) {
            firestore = null
            uid = null
        } else {
            val db = FirebaseFirestore.getInstance()
            runCatching {
                db.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    .build()
            }
            firestore = db
            uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        }
    }

    private companion object {
        // demo- 로 시작하는 프로젝트 id는 에뮬레이터 전용이라 실제 Firebase에 닿지 않는다.
        val DEMO_OPTIONS: FirebaseOptions = FirebaseOptions.Builder()
            .setProjectId("demo-arch")
            .setApplicationId("1:000000000000:android:0000000000000000")
            .setApiKey("demo-api-key")
            .build()
    }
}
