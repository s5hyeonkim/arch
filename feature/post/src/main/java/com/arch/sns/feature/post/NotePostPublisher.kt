package com.arch.sns.feature.post

import com.arch.sns.core.domain.composer.ComposerSource
import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.composer.DraftFrame
import com.arch.sns.core.domain.composer.PostPublisher
import com.arch.sns.core.domain.composer.PublishField
import com.arch.sns.core.domain.composer.PublishFrame
import com.arch.sns.core.domain.composer.PublishRequest
import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.rules.Values
import com.arch.sns.core.domain.rules.ValueResult
import java.util.UUID

/**
 * 도메인 발행 요청으로 바꾸고, [PostPublisher]에 loadForEdit를 붙인다.
 */
class BridgedPostPublisher(
    private val delegate: PostPublisher,
    private val loadPost: suspend (PostId) -> ComposerState?,
) : PostPublisher {
    override suspend fun publish(request: PublishRequest) = delegate.publish(request)
    override suspend fun loadForEdit(postId: PostId): ComposerState? =
        loadPost(postId) ?: delegate.loadForEdit(postId)
}

fun ComposerState.toPublishRequest(requestId: String = UUID.randomUUID().toString()): PublishRequest {
    val id = postId.ifBlank { (source as? ComposerSource.Edit)?.postId }.orEmpty()
    val publishedId = id.takeIf { it.isNotBlank() }?.let(::PostId)
    return PublishRequest(
        requestId = requestId,
        postId = publishedId,
        title = title,
        body = body,
        visibility = visibility,
        frames = frames.map { frame ->
            when (frame) {
                is DraftFrame.Photo -> PublishFrame.Photo(frame.storagePath, frame.caption)
                is DraftFrame.PublishedBlock -> PublishFrame.NewBlock(
                    localId = frame.id,
                    blockId = frame.serverBlockId?.let(::BlockId),
                    keyword = frame.keyword,
                    title = frame.title,
                    fields = frame.fields.map { raw ->
                        val type = FieldType.parse(raw.typeLabel.orEmpty()) ?: FieldType.Text
                        val parsed = Values.parse(type, raw.raw)
                        PublishField(
                            key = raw.key,
                            type = type,
                            value = when (parsed) {
                                // 장소: 이름이 같은 고른 장소가 있으면 주소·좌표·카카오 id를 붙인다.
                                is ValueResult.Ok -> when (val v = parsed.value) {
                                    is com.arch.sns.core.domain.model.FieldValue.Place -> places[v.name] ?: v
                                    // 블록 자료형: 글자가 같은 고른 블록이 있으면 블록 id를 붙인다.
                                    is com.arch.sns.core.domain.model.FieldValue.BlockRef -> blockRefs[v.label] ?: v
                                    else -> v
                                }
                                is ValueResult.Error -> raw.raw.ifBlank { null }
                            },
                        )
                    },
                    forkOf = frame.forkOf?.let(::BlockId),
                    asRecord = frame.asRecord,
                )
                is DraftFrame.LinkedBlock -> PublishFrame.Link(BlockId(frame.blockId))
            }
        },
    )
}
