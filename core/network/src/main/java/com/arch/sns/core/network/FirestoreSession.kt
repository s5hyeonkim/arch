package com.arch.sns.core.network

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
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

/**
 * 에뮬레이터 백엔드면 demo 앱을 띄우고 로컬 포트에 붙인다. 실제 서버(firebase)면 App Check를 켠다.
 * memory·local 에서는 아무것도 하지 않는다.
 */
fun prepareFirebase(context: Context) {
    if (BuildConfig.BACKEND == "firebase") { installAppCheck(context); return }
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

@Volatile private var appCheckInstalled = false

/**
 * App Check(2026-11-12): 함수·Firestore·Storage 요청에 "진짜 우리 앱"이라는 토큰을 붙인다.
 * 출시 빌드는 Play Integrity(Play에서 받은 앱만 통과). 디버그 빌드는 디버그 공급자: 처음 켜면 로그캣에
 * "Enter this debug secret into the allow list" 줄로 토큰이 찍히고, 그 값을 콘솔 App Check > 디버그 토큰 관리에 넣는다.
 * 디버그 공급자는 디버그 빌드에만 들어 있어서(debugImplementation) 이름으로 찾는다.
 */
private fun installAppCheck(context: Context) {
    if (appCheckInstalled || FirebaseApp.getApps(context).isEmpty()) return
    appCheckInstalled = true
    val debuggable = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val factory = (if (debuggable) debugAppCheckFactory() else null) ?: PlayIntegrityAppCheckProviderFactory.getInstance()
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory)
}

private fun debugAppCheckFactory(): AppCheckProviderFactory? = runCatching {
    Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
        .getMethod("getInstance").invoke(null) as AppCheckProviderFactory
}.getOrNull()
