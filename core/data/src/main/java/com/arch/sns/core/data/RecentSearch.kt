package com.arch.sns.core.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

/** 최근 검색. 서버에서는 `users/{uid}/private/meta.recentSearches`. */
interface RecentSearchStore {
    fun observe(): Flow<List<String>>

    suspend fun rememberQuery(query: String)

    suspend fun rememberUser(uid: String, handle: String, photoPath: String?)

    suspend fun forget(label: String)

    suspend fun clear()
}

private const val RECENT_LIMIT = 20
private const val RECENT_TTL_MS = 30L * 24 * 60 * 60 * 1000

private data class RecentEntry(
    val label: String,
    val at: Long,
    val wire: Map<String, Any?>,
)

private fun List<RecentEntry>.kept(now: Long): List<RecentEntry> =
    filter { now - it.at <= RECENT_TTL_MS }
        .distinctBy { it.label }
        .sortedByDescending { it.at }
        .take(RECENT_LIMIT)

class MemoryRecentSearches : RecentSearchStore {
    private val entries = MutableStateFlow<List<RecentEntry>>(emptyList())

    override fun observe(): Flow<List<String>> =
        entries.map { list -> list.kept(System.currentTimeMillis()).map { it.label } }

    override suspend fun rememberQuery(query: String) {
        val text = query.trim()
        if (text.isEmpty()) return
        push(RecentEntry(text, System.currentTimeMillis(), emptyMap()))
    }

    override suspend fun rememberUser(uid: String, handle: String, photoPath: String?) {
        val name = handle.trim().removePrefix("~")
        if (name.isEmpty()) return
        push(RecentEntry("~$name", System.currentTimeMillis(), emptyMap()))
    }

    override suspend fun forget(label: String) {
        entries.update { list -> list.filterNot { it.label == label } }
    }

    override suspend fun clear() {
        entries.value = emptyList()
    }

    private fun push(entry: RecentEntry) {
        entries.update { list -> (listOf(entry) + list.filterNot { it.label == entry.label }).kept(entry.at) }
    }
}

class FirestoreRecentSearches(
    private val db: FirebaseFirestore,
    private val uid: String,
) : RecentSearchStore {
    private val ref
        get() = db.collection("users").document(uid).collection("private").document("meta")

    override fun observe(): Flow<List<String>> = callbackFlow {
        val registration = ref.addSnapshotListener { snapshot, _ ->
            trySend(read(snapshot?.get("recentSearches")).map { it.label })
        }
        awaitClose { registration.remove() }
    }

    override suspend fun rememberQuery(query: String) {
        val text = query.trim()
        if (text.isEmpty()) return
        val now = System.currentTimeMillis()
        write(RecentEntry(text, now, mapOf("kind" to "query", "query" to text, "at" to now)))
    }

    override suspend fun rememberUser(uid: String, handle: String, photoPath: String?) {
        val name = handle.trim().removePrefix("~")
        if (name.isEmpty()) return
        val now = System.currentTimeMillis()
        val wire = buildMap<String, Any?> {
            put("kind", "user")
            put("uid", uid)
            put("handle", name)
            if (photoPath != null) put("photoPath", photoPath)
            put("at", now)
        }
        write(RecentEntry("~$name", now, wire))
    }

    override suspend fun forget(label: String) {
        val next = read(ref.get().await().get("recentSearches")).filterNot { it.label == label }
        save(next)
    }

    override suspend fun clear() {
        save(emptyList())
    }

    private suspend fun write(entry: RecentEntry) {
        val next = (listOf(entry) + read(ref.get().await().get("recentSearches"))
            .filterNot { it.label == entry.label })
            .kept(entry.at)
        save(next)
    }

    private suspend fun save(entries: List<RecentEntry>) {
        // at은 Timestamp로 쓴다. 매일 정리 함수(cleanup.ts)가 Timestamp가 아닌 항목을 지운다.
        val wire = entries.map { it.wire + ("at" to Timestamp(java.util.Date(it.at))) }
        ref.set(mapOf("recentSearches" to wire), SetOptions.merge())
    }

    private fun read(raw: Any?): List<RecentEntry> {
        val now = System.currentTimeMillis()
        val rows = raw as? List<*> ?: return emptyList()
        return rows.mapNotNull { item ->
            val row = item as? Map<*, *> ?: return@mapNotNull null
            val at = when (val stamp = row["at"]) {
                is Number -> stamp.toLong()
                is Timestamp -> stamp.toDate().time
                else -> 0L
            }
            val label = when (row["kind"]) {
                "user" -> (row["handle"] as? String)?.takeIf { it.isNotBlank() }?.let { "~$it" }
                else -> row["query"] as? String
            } ?: return@mapNotNull null
            RecentEntry(label, at, row.entries.associate { it.key.toString() to it.value })
        }.kept(now)
    }
}
