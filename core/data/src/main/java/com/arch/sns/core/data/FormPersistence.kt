package com.arch.sns.core.data

import com.arch.sns.core.database.CuratorFormsEntity
import com.arch.sns.core.database.LocalDao
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

/**
 * 내 양식 저장(2026-11-05). 명세: 양식은 내 것이고 다음 글에서 다시 부른다 → 앱을 껐다 켜도 남아야 한다.
 *
 * - 모든 모드: 기기 안 Room(`curator_forms`)에 바뀔 때마다 적는다.
 * - 서버 모드(firebase·emulator): 켤 때 서버 `users/{uid}/templates`를 읽어 합치고,
 *   앱에서 고친 것(양식으로 저장, 내 양식 편집·이름 바꾸기·삭제)을 서버에도 적는다.
 *   글을 발행할 때의 양식 갱신은 서버(publishPost)가 따로 한다.
 */
object FormPersistence {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun bind(ownerId: String, dao: LocalDao, db: FirebaseFirestore?) {
        val local = runCatching { dao.loadCuratorForms(ownerId) }.getOrNull()?.let { decode(ownerId, it.json) }
        val server = if (db != null) loadServer(db, ownerId) else null
        val merged = when {
            local == null && server == null -> null // 처음: 예시 양식으로 시작
            local == null -> server
            server == null -> local
            else -> merge(local, server)
        }
        // 마지막으로 서버에 적은 모양. 바뀐 것만 다시 적는다.
        var pushed: Map<String, List<FieldForm>> = server.orEmpty().associate { it.keyword to it.fields }
        val changes = Channel<List<CuratorForm>>(Channel.CONFLATED)
        val forms = CuratorFormStore.bind(ownerId, merged) { list -> changes.trySend(list) }
        scope.launch {
            for (list in changes) {
                runCatching {
                    dao.saveCuratorForms(CuratorFormsEntity(ownerId, encode(list), System.currentTimeMillis()))
                }
                if (db != null) {
                    pushed = runCatching { pushServer(db, ownerId, pushed, list) }.getOrDefault(pushed)
                }
            }
        }
        // 합친 결과(또는 처음의 예시 양식)를 한 번 적어 둔다.
        changes.trySend(forms.all())
    }

    /** 같은 키워드면 기기 쪽 순서를 두고 서버에만 있는 키를 뒤에 붙인다. 서버에만 있는 키워드는 더한다. */
    private fun merge(local: List<CuratorForm>, server: List<CuratorForm>): List<CuratorForm> {
        val byKeyword = server.associateBy { it.keyword }
        val kept = local.map { form ->
            val remote = byKeyword[form.keyword] ?: return@map form
            val extra = remote.fields.filter { field -> form.fields.none { it.key == field.key } }
            if (extra.isEmpty()) form else form.copy(fields = form.fields + extra)
        }
        val added = server.filter { remote -> local.none { it.keyword == remote.keyword } }
        return kept + added
    }

    private suspend fun loadServer(db: FirebaseFirestore, uid: String): List<CuratorForm>? = runCatching {
        db.collection("users").document(uid).collection("templates").get().await().documents.mapNotNull { doc ->
            val keyword = doc.getString("keyword") ?: doc.id
            val fields = (doc.get("fields") as? List<*>).orEmpty().mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val key = map["key"] as? String ?: return@mapNotNull null
                val type = (map["type"] as? Map<*, *>)?.toFieldType() ?: return@mapNotNull null
                val tableKeys = (map["tableKeys"] as? List<*>).orEmpty().filterIsInstance<String>()
                formOf(key, type).copy(tableKeys = tableKeys)
            }
            CuratorForm(uid, keyword, fields)
        }
    }.getOrNull()

    private suspend fun pushServer(
        db: FirebaseFirestore,
        uid: String,
        pushed: Map<String, List<FieldForm>>,
        now: List<CuratorForm>,
    ): Map<String, List<FieldForm>> {
        val collection = db.collection("users").document(uid).collection("templates")
        val next = now.associate { it.keyword to it.fields }
        for (gone in pushed.keys - next.keys) {
            runCatching { collection.document(gone).delete().await() }
        }
        for ((keyword, fields) in next) {
            if (pushed[keyword] == fields) continue
            if (keyword.length > 20 || keyword.contains('/') || fields.size > 30) continue
            runCatching {
                collection.document(keyword).set(
                    mapOf(
                        "keyword" to keyword,
                        "fields" to fields.map { field ->
                            buildMap {
                                put("key", field.key)
                                put("type", field.toFieldType().toWireMap())
                                if (field.tableKeys.isNotEmpty()) put("tableKeys", field.tableKeys)
                            }
                        },
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
        }
        return next
    }

    private fun formOf(key: String, type: FieldType): FieldForm = when (type) {
        FieldType.Text -> FieldForm(key, FieldKind.Text)
        FieldType.Link -> FieldForm(key, FieldKind.Link)
        FieldType.Items -> FieldForm(key, FieldKind.List)
        FieldType.Percent -> FieldForm(key, FieldKind.Percent)
        FieldType.Number -> FieldForm(key, FieldKind.Number)
        is FieldType.Score -> FieldForm(key, FieldKind.Score, scoreMax = type.max)
        is FieldType.Currency -> FieldForm(key, FieldKind.Currency, unit = type.code.label)
        is FieldType.Table -> FieldForm(key, FieldKind.Table, rows = type.rows, cols = type.cols)
        FieldType.Place -> FieldForm(key, FieldKind.Place)
        FieldType.BlockRef -> FieldForm(key, FieldKind.BlockRef)
        FieldType.Date -> FieldForm(key, FieldKind.Date)
    }

    fun encode(forms: List<CuratorForm>): String = JSONArray().apply {
        forms.forEach { form ->
            put(
                JSONObject().put("keyword", form.keyword).put(
                    "fields",
                    JSONArray().apply {
                        form.fields.forEach { f ->
                            put(
                                JSONObject().put("key", f.key).put("kind", f.kind.name)
                                    .putOpt("scoreMax", f.scoreMax).putOpt("rows", f.rows)
                                    .putOpt("cols", f.cols).putOpt("unit", f.unit)
                                    .put("tableKeys", JSONArray(f.tableKeys)),
                            )
                        }
                    },
                ),
            )
        }
    }.toString()

    fun decode(ownerId: String, text: String): List<CuratorForm>? = runCatching {
        val array = JSONArray(text)
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val fields = o.optJSONArray("fields") ?: JSONArray()
            CuratorForm(
                ownerId = ownerId,
                keyword = o.getString("keyword"),
                fields = (0 until fields.length()).mapNotNull { j ->
                    val f = fields.optJSONObject(j) ?: return@mapNotNull null
                    runCatching {
                        FieldForm(
                            key = f.getString("key"),
                            kind = FieldKind.valueOf(f.getString("kind")),
                            scoreMax = if (f.has("scoreMax")) f.getInt("scoreMax") else null,
                            rows = if (f.has("rows")) f.getInt("rows") else null,
                            cols = if (f.has("cols")) f.getInt("cols") else null,
                            unit = if (f.has("unit")) f.getString("unit") else null,
                            tableKeys = f.optJSONArray("tableKeys")?.let { a ->
                                (0 until a.length()).mapNotNull { a.optString(it, null) }
                            }.orEmpty(),
                        )
                    }.getOrNull()
                },
            )
        }
    }.getOrNull()
}
