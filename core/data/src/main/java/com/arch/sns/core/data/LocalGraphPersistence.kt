package com.arch.sns.core.data

import com.arch.sns.core.database.LocalDao
import com.arch.sns.core.database.LocalGraphEntity
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import org.json.JSONArray
import org.json.JSONObject

/**
 * local 모드 연결 화면 기록을 Room(`local_graph`)에 저장한다(2026-11-10).
 * 한 사람 한 행: { blocks: [{id, keyword, title, archiveNo, photos, fields, createdAt, updatedAt}], deleted: [id], colors: {종류: 0~9}, times, statuses, groupNames: {핵 id: 이름} }.
 * 칸은 서버와 같은 모양(wire)으로 두고, 읽을 때 [GraphWire.block]으로 다시 만든다.
 */
internal class LocalGraphPersistence(private val dao: LocalDao, private val ownerId: String) {
    data class State(
        val blocks: Map<String, GraphBlock> = emptyMap(),
        val deleted: Set<String> = emptySet(),
        val colors: Map<String, Int> = emptyMap(),
        /** 바꾼 언제(id → 밀리초). */
        val times: Map<String, Long> = emptyMap(),
        /** 계획 상태(id → planned|held|done, 2026-11-16). */
        val statuses: Map<String, String> = emptyMap(),
        /** 예정·보류 짧은 메모(id → 글, 2026-11-16). */
        val notes: Map<String, String> = emptyMap(),
        /** 묶음 이름(핵 기록 id → 이름, 2026-11-11). */
        val groupNames: Map<String, String> = emptyMap(),
        /** 본문(id → 글, 2026-11-30). */
        val bodies: Map<String, String> = emptyMap(),
        /** 기간 끝(id → 밀리초, 2026-11-30). */
        val ends: Map<String, Long> = emptyMap(),
    )

    suspend fun load(): State {
        val json = runCatching { dao.loadLocalGraph(ownerId)?.json }.getOrNull() ?: return State()
        return runCatching { decode(JSONObject(json)) }.getOrElse { State() }
    }

    suspend fun save(state: State) {
        runCatching { dao.saveLocalGraph(LocalGraphEntity(ownerId, encode(state).toString(), System.currentTimeMillis())) }
    }

    private fun encode(s: State): JSONObject = JSONObject().apply {
        put("blocks", JSONArray(s.blocks.values.map { b ->
            JSONObject().apply {
                put("id", b.id)
                put("keyword", b.keyword)
                put("title", b.title)
                b.archiveNo?.let { put("archiveNo", it) }
                put("photos", JSONArray(b.photos))
                put("fields", toJson(b.wire))
                put("createdAt", b.createdAt)
                put("updatedAt", b.updatedAt)
            }
        }))
        put("deleted", JSONArray(s.deleted.toList()))
        put("colors", JSONObject(s.colors as Map<*, *>))
        put("times", JSONObject(s.times as Map<*, *>))
        put("statuses", JSONObject(s.statuses as Map<*, *>))
        put("notes", JSONObject(s.notes as Map<*, *>))
        put("groupNames", JSONObject(s.groupNames as Map<*, *>))
        put("bodies", JSONObject(s.bodies as Map<*, *>))
        put("ends", JSONObject(s.ends as Map<*, *>))
    }

    private fun decode(o: JSONObject): State {
        val blocks = mutableMapOf<String, GraphBlock>()
        val arr = o.optJSONArray("blocks") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val b = arr.getJSONObject(i)
            val id = b.getString("id")
            @Suppress("UNCHECKED_CAST")
            val data = mapOf(
                "keyword" to b.optString("keyword"),
                "title" to b.optString("title"),
                "archiveNo" to (if (b.has("archiveNo")) b.getInt("archiveNo") else null),
                "photos" to fromJson(b.optJSONArray("photos") ?: JSONArray()),
                "fields" to fromJson(b.optJSONArray("fields") ?: JSONArray()),
            )
            blocks[id] = GraphWire.block(id, data, b.optLong("createdAt"), b.optLong("updatedAt"))
        }
        val deleted = (o.optJSONArray("deleted") ?: JSONArray()).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
        val colors = o.optJSONObject("colors")?.let { c -> c.keys().asSequence().associateWith { c.getInt(it) } }.orEmpty()
        val times = o.optJSONObject("times")?.let { c -> c.keys().asSequence().associateWith { c.getLong(it) } }.orEmpty()
        val statuses = o.optJSONObject("statuses")?.let { c -> c.keys().asSequence().associateWith { c.getString(it) } }.orEmpty()
        val notes = o.optJSONObject("notes")?.let { c -> c.keys().asSequence().associateWith { c.getString(it) } }.orEmpty()
        val names = o.optJSONObject("groupNames")?.let { c -> c.keys().asSequence().associateWith { c.getString(it) } }.orEmpty()
        val bodies = o.optJSONObject("bodies")?.let { c -> c.keys().asSequence().associateWith { c.getString(it) } }.orEmpty()
        val ends = o.optJSONObject("ends")?.let { c -> c.keys().asSequence().associateWith { c.getLong(it) } }.orEmpty()
        return State(blocks, deleted, colors, times, statuses, notes, names, bodies, ends)
    }

    companion object {
        /** 지도·목록·글자·수 값을 JSON으로(칸 wire). */
        fun toJson(value: Any?): Any = when (value) {
            null -> JSONObject.NULL
            is Map<*, *> -> JSONObject().apply { value.forEach { (k, v) -> put(k.toString(), toJson(v)) } }
            is List<*> -> JSONArray().apply { value.forEach { put(toJson(it)) } }
            is Number, is Boolean, is String -> value
            else -> value.toString()
        }

        /** JSON을 지도·목록·글자·수로. */
        fun fromJson(value: Any?): Any? = when (value) {
            null, JSONObject.NULL -> null
            is JSONObject -> value.keys().asSequence().associateWith { fromJson(value.get(it)) }
            is JSONArray -> (0 until value.length()).map { fromJson(value.get(it)) }
            else -> value
        }
    }
}
