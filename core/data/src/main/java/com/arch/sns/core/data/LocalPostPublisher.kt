package com.arch.sns.core.data

import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.composer.PostPublisher
import com.arch.sns.core.domain.composer.PublishField
import com.arch.sns.core.domain.composer.PublishFrame
import com.arch.sns.core.domain.composer.PublishRequest
import com.arch.sns.core.domain.composer.PublishResult
import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.Visibility as DomainVisibility
import com.arch.sns.core.domain.rules.Values
import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Visibility
import java.time.Instant
import java.util.UUID

/**
 * 인메모리·Firestore 직접 쓰기 경로. `publishPost` callable이 없을 때 쓴다.
 */
class LocalPostPublisher(
    private val publishPost: PublishPostUseCase,
    private val loadForEdit: (suspend (PostId) -> ComposerState?)? = null,
) : PostPublisher {
    override suspend fun publish(request: PublishRequest): PublishResult {
        return publishPost.publish(request.toNoteDraft()).fold(
            onSuccess = {
                PublishResult.Ok(
                    postId = request.postId ?: PostId("pst_${UUID.randomUUID().toString().take(8)}"),
                    publishedAt = Instant.now().toString(),
                    blockIds = request.frames
                        .filterIsInstance<PublishFrame.NewBlock>()
                        .associate { it.localId to (it.blockId ?: BlockId("blk_${it.localId}")) },
                )
            },
            onFailure = { err ->
                PublishResult.Err(code = mapErrorCode(err), message = err.message.orEmpty())
            },
        )
    }

    override suspend fun loadForEdit(postId: PostId): ComposerState? = loadForEdit?.invoke(postId)

    private fun mapErrorCode(err: Throwable): String {
        val msg = err.message.orEmpty().lowercase()
        return when {
            "name" in msg || "taken" in msg || "duplicate" in msg -> "name_taken"
            "photo" in msg || "storage" in msg -> "photo_missing"
            "owner" in msg || "permission" in msg -> "not_owner"
            "unavailable" in msg || "private" in msg -> "block_unavailable"
            "empty" in msg || "invalid" in msg || "내용" in msg -> "post_invalid"
            "block" in msg -> "invalid_block"
            else -> "publish_failed"
        }
    }
}

internal fun PublishRequest.toNoteDraft(): NoteDraft = NoteDraft(
    title = title,
    body = body,
    visibility = if (visibility == DomainVisibility.Public) Visibility.Public else Visibility.Private,
    frames = frames.mapIndexed { index, frame ->
        when (frame) {
            is PublishFrame.Photo -> DraftFrame.Photo("photo-$index", frame.path, frame.caption)
            is PublishFrame.NewBlock -> DraftFrame.Block(
                id = frame.localId,
                keyword = frame.keyword,
                title = frame.title,
                fields = frame.fields.map { it.toFilled() },
                linked = false,
            )
            is PublishFrame.Link -> DraftFrame.Block(
                id = frame.blockId.value,
                keyword = "",
                title = "",
                fields = emptyList(),
                linked = true,
            )
        }
    },
)

private fun PublishField.toFilled(): FilledField {
    val raw = when (val value = value) {
        null -> ""
        is FieldValue -> Values.format(type, value)
        else -> value.toString()
    }
    return FilledField(
        type.toFieldForm(key),
        raw,
        place = (value as? FieldValue.Place)?.toRef(),
        blockRef = (value as? FieldValue.BlockRef)?.toRef(),
    )
}

private fun FieldType.toFieldForm(key: String): FieldForm = when (this) {
    FieldType.Text -> FieldForm(key, FieldKind.Text)
    FieldType.Link -> FieldForm(key, FieldKind.Link)
    FieldType.Items -> FieldForm(key, FieldKind.List)
    FieldType.Percent -> FieldForm(key, FieldKind.Percent)
    FieldType.Number -> FieldForm(key, FieldKind.Number)
    is FieldType.Score -> FieldForm(key, FieldKind.Score, scoreMax = max)
    is FieldType.Currency -> FieldForm(key, FieldKind.Currency, unit = code.label)
    is FieldType.Table -> FieldForm(key, FieldKind.Table, rows = rows, cols = cols)
    FieldType.Place -> FieldForm(key, FieldKind.Place)
    FieldType.BlockRef -> FieldForm(key, FieldKind.BlockRef)
    FieldType.Date -> FieldForm(key, FieldKind.Date)
}
