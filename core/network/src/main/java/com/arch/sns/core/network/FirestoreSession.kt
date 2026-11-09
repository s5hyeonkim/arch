package com.arch.sns.core.network

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage

class FirestoreSession(context: Context) {
    val firestore: FirebaseFirestore?
    val functions: FirebaseFunctions?
    val storage: FirebaseStorage?
    val uid: String?

    init {
        prepareFirebase(context)
        // memory·local 이면 google-services.json이 있어도 Firebase를 쓰지 않는다.
        if (BuildConfig.BACKEND == "memory" || BuildConfig.BACKEND == "local" || FirebaseApp.getApps(context).isEmpty()) {
            firestore = null
            functions = null
            storage = null
            uid = null
        } else {
            val db = FirebaseFirestore.getInstance()
            runCatching {
                db.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    .build()
            }
            firestore = db
            functions = FirebaseFunctions.getInstance("asia-northeast3")
            storage = FirebaseStorage.getInstance()
            uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        }
    }

}

/** 에뮬레이터 백엔드면 demo 앱을 띄우고 로컬 포트에 붙인다. memory 에서는 아무것도 하지 않는다. */
fun prepareFirebase(context: Context) {
    if (BuildConfig.BACKEND != "emulator" || FirebaseApp.getApps(context).isNotEmpty()) return
    FirebaseApp.initializeApp(context, DEMO_OPTIONS)
    FirebaseFirestore.getInstance().useEmulator(BuildConfig.EMULATOR_HOST, 8080)
    FirebaseAuth.getInstance().useEmulator(BuildConfig.EMULATOR_HOST, 9099)
    FirebaseFunctions.getInstance("asia-northeast3").useEmulator(BuildConfig.EMULATOR_HOST, 5001)
    FirebaseStorage.getInstance().useEmulator(BuildConfig.EMULATOR_HOST, 9199)
}

// demo- 로 시작하는 프로젝트 id는 에뮬레이터 전용이라 실제 Firebase에 닿지 않는다.
private val DEMO_OPTIONS: FirebaseOptions = FirebaseOptions.Builder()
    .setProjectId("demo-arch")
    .setApplicationId("1:000000000000:android:0000000000000000")
    .setApiKey("AIzaSyDemoKeyForEmulatorOnly00000000000")
    .build()
