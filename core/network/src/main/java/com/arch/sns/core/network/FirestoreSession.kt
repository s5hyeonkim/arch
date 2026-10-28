package com.arch.sns.core.network

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class FirestoreSession(context: Context) {
    val firestore: FirebaseFirestore?
    val uid: String?

    init {
        if (FirebaseApp.getApps(context).isEmpty()) {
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
}
