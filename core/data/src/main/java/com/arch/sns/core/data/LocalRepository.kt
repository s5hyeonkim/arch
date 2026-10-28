package com.arch.sns.core.data

import com.arch.sns.core.database.DraftEntity
import com.arch.sns.core.database.LocalDao
import com.arch.sns.core.database.SearchHistoryEntity
import com.arch.sns.core.model.NoteDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class Draft(
    val body: String,
    val tags: List<String>,
    val note: NoteDraft? = null,
    val links: List<Pair<String, String>> = emptyList(),
)

interface LocalRepository {
    fun observeDraft(): Flow<Draft>

    suspend fun saveDraft(body: String, tags: List<String>)

    suspend fun saveNote(draft: NoteDraft, links: List<Pair<String, String>>)

    suspend fun clearDraft()

    fun observeSearchHistory(): Flow<List<String>>

    suspend fun rememberSearch(tags: List<String>)
}

class RoomLocalRepository(
    private val dao: LocalDao,
) : LocalRepository {
    override fun observeDraft(): Flow<Draft> =
        dao.observeDraft().map { entity ->
            if (entity == null) {
                Draft(body = "", tags = emptyList())
            } else {
                val stored = NoteDraftJson.decode(entity.body)
                if (stored != null) {
                    Draft(body = stored.draft.body, tags = emptyList(), note = stored.draft, links = stored.links)
                } else {
                    Draft(body = entity.body, tags = entity.tags.toTagList())
                }
            }
        }

    override suspend fun saveDraft(body: String, tags: List<String>) {
        if (body.isBlank() && tags.isEmpty()) {
            dao.clearDraft()
            return
        }
        dao.upsertDraft(
            DraftEntity(
                body = body,
                tags = tags.joinToString(","),
                updatedAtEpochMilli = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun saveNote(draft: NoteDraft, links: List<Pair<String, String>>) {
        if (!draft.hasContent) {
            dao.clearDraft()
            return
        }
        dao.upsertDraft(
            DraftEntity(
                body = NoteDraftJson.encode(draft, links),
                tags = "",
                updatedAtEpochMilli = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun clearDraft() {
        dao.clearDraft()
    }

    override fun observeSearchHistory(): Flow<List<String>> =
        dao.observeSearchHistory().map { entries -> entries.map { it.query } }

    override suspend fun rememberSearch(tags: List<String>) {
        if (tags.isEmpty()) return
        dao.upsertSearch(
            SearchHistoryEntity(
                query = tags.joinToString(","),
                searchedAtEpochMilli = System.currentTimeMillis(),
            ),
        )
    }
}

object EmptyLocalRepository : LocalRepository {
    override fun observeDraft(): Flow<Draft> = flowOf(Draft(body = "", tags = emptyList()))

    override suspend fun saveDraft(body: String, tags: List<String>) = Unit

    override suspend fun saveNote(draft: NoteDraft, links: List<Pair<String, String>>) = Unit

    override suspend fun clearDraft() = Unit

    override fun observeSearchHistory(): Flow<List<String>> = flowOf(emptyList())

    override suspend fun rememberSearch(tags: List<String>) = Unit
}

private fun String.toTagList(): List<String> =
    split(',').map { it.trim() }.filter { it.isNotEmpty() }
