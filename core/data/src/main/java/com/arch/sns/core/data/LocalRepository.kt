package com.arch.sns.core.data

import com.arch.sns.core.database.ComposerDraftEntity
import com.arch.sns.core.database.LocalDao
import com.arch.sns.core.model.NoteDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class Draft(
    val body: String,
    val note: NoteDraft? = null,
    val links: List<Pair<String, String>> = emptyList(),
    val mode: String = "Inline",
    val source: String = "draft",
)

interface LocalRepository {
    fun observeDraft(): Flow<Draft>

    suspend fun saveNote(
        draft: NoteDraft,
        links: List<Pair<String, String>>,
        mode: String = "Inline",
        source: String = "draft",
    )

    suspend fun clearDraft()
}

class RoomLocalRepository(
    private val dao: LocalDao,
) : LocalRepository {
    override fun observeDraft(): Flow<Draft> =
        dao.observeComposerDraft().map { entity ->
            if (entity == null) {
                Draft(body = "")
            } else {
                val stored = NoteDraftJson.decode(entity.state)
                if (stored != null) {
                    Draft(
                        body = stored.draft.body,
                        note = stored.draft,
                        links = stored.links,
                        mode = stored.mode,
                        source = stored.source,
                    )
                } else {
                    Draft(body = "")
                }
            }
        }

    override suspend fun saveNote(
        draft: NoteDraft,
        links: List<Pair<String, String>>,
        mode: String,
        source: String,
    ) {
        if (!draft.hasContent) {
            dao.clearComposerDraft()
            return
        }
        dao.upsertComposerDraft(
            ComposerDraftEntity(
                schemaVersion = NoteDraftJson.SCHEMA_VERSION,
                state = NoteDraftJson.encode(draft, links, mode, source),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun clearDraft() {
        dao.clearComposerDraft()
    }
}

object EmptyLocalRepository : LocalRepository {
    override fun observeDraft(): Flow<Draft> = flowOf(Draft(body = ""))

    override suspend fun saveNote(
        draft: NoteDraft,
        links: List<Pair<String, String>>,
        mode: String,
        source: String,
    ) = Unit

    override suspend fun clearDraft() = Unit
}
