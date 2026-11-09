package com.arch.sns.feature.post

import com.arch.sns.core.domain.composer.ComposerSource
import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.composer.DraftFrame
import com.arch.sns.core.domain.model.Visibility as DomainVisibility
import com.arch.sns.core.domain.rules.RawField
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.Visibility

fun Post.toComposerState(forms: List<com.arch.sns.core.model.CuratorForm> = emptyList()): ComposerState {
    val byId = blocks.associateBy { it.id }
    // 글을 고칠 때 이미 고른 장소를 이름으로 기억해 둔다. 이름을 그대로 두면 다시 발행해도 확인된 장소로 남는다.
    val pickedPlaces = blocks.flatMap { block ->
        block.fields.mapNotNull { field ->
            field.place?.let { ref ->
                ref.name to com.arch.sns.core.domain.model.FieldValue.Place(
                    ref.name, ref.kakaoId, ref.address.ifBlank { null }, ref.area.ifBlank { null }, ref.x, ref.y, ref.category.ifBlank { null },
                )
            }
        }
    }.toMap()
    // 가리킨 블록도 칸 글자로 기억해 둔다. 글자를 그대로 두면 다시 발행해도 같은 블록을 가리킨다.
    val pickedRefs = blocks.flatMap { block ->
        block.fields.mapNotNull { field ->
            field.blockRef?.let { ref ->
                field.value.trim() to com.arch.sns.core.domain.model.FieldValue.BlockRef(
                    field.value.trim(), ref.blockId, ref.keyword.ifBlank { null }, ref.title.ifBlank { null }, ref.ownerId.ifBlank { null },
                )
            }
        }
    }.toMap()
    return ComposerState(
        places = pickedPlaces,
        blockRefs = pickedRefs,
        source = ComposerSource.Edit(id),
        postId = id,
        title = title,
        body = body,
        visibility = if (visibility == Visibility.Public) DomainVisibility.Public else DomainVisibility.Private,
        frames = frames.mapNotNull { it.toDraftFrame(byId, author.id) },
        templates = forms.map { it.toTemplate() },
    )
}

private fun NoteFrame.toDraftFrame(blocks: Map<String, NoteBlock>, me: String): DraftFrame? {
    val photo = photoKey
    if (!photo.isNullOrBlank()) return DraftFrame.Photo(id = id, storagePath = photo, caption = caption.orEmpty())
    val blockId = blockId ?: return null
    val block = blocks[blockId] ?: return DraftFrame.LinkedBlock(
        id = id,
        keyword = "",
        title = "",
        fields = emptyList(),
        blockId = blockId,
    )
    // 남이 만든 블록은 링크한 장(LinkedBlock)으로 둔다. 내가 고쳐 다시 발행할 수 없다(2026-11-05).
    val ownerId = block.ownerId
    if (ownerId != null && ownerId != me) {
        return DraftFrame.LinkedBlock(
            id = id,
            keyword = block.keyword,
            title = block.title,
            fields = block.fields.map { RawField(it.form.key, it.form.typeLabel, it.value) },
            blockId = block.id,
        )
    }
    return DraftFrame.PublishedBlock(
        id = id,
        keyword = block.keyword,
        title = block.title,
        fields = block.fields.map { RawField(it.form.key, it.form.typeLabel, it.value) },
        serverBlockId = block.id,
    )
}
