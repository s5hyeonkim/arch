package com.arch.sns.core.data

import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.composer.PostPublisher
import com.arch.sns.core.domain.composer.PublishField
import com.arch.sns.core.domain.composer.PublishFrame
import com.arch.sns.core.domain.composer.PublishRequest
import com.arch.sns.core.domain.composer.PublishResult
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.Visibility
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

/**
 * Cloud Functions `publishPost` 호출형.
 * 에뮬레이터·실서버 모두 [FirebaseFunctions]가 가리키는 곳을 쓴다.
 */
class CallablePostPublisher(
    private val functions: FirebaseFunctions,
    private val loadForEdit: (suspend (PostId) -> ComposerState?)? = null,
) : PostPublisher {
    override suspend fun publish(request: PublishRequest): PublishResult {
        return try {
            val raw = functions
                .getHttpsCallable("publishPost")
                .call(request.toWire())
                .await()
                .data
            parseOk(raw)
        } catch (e: FirebaseFunctionsException) {
            mapFunctionsError(e)
        } catch (e: Exception) {
            // 함수를 부르기 전에 로그인 토큰을 못 얻으면 Firebase가 "N underlying tasks failed"를 낸다.
            // 에뮬레이터를 다시 켜 계정이 지워졌거나 로그인이 만료된 때다(2026-11-06).
            val tokenLost = e.message.orEmpty().contains("underlying tasks failed") ||
                e is com.google.firebase.auth.FirebaseAuthException ||
                e.cause is com.google.firebase.auth.FirebaseAuthException
            if (tokenLost) {
                PublishResult.Err(code = "unauthenticated", message = "로그인이 만료됐어요. 로그아웃한 뒤 다시 로그인해 주세요.")
            } else {
                PublishResult.Err(code = "publish_failed", message = e.message.orEmpty())
            }
        }
    }

    override suspend fun loadForEdit(postId: PostId): ComposerState? = loadForEdit?.invoke(postId)

    @Suppress("UNCHECKED_CAST")
    private fun parseOk(raw: Any?): PublishResult {
        val map = raw as? Map<*, *> ?: return PublishResult.Err("publish_failed", "empty response")
        val postId = map["postId"] as? String ?: return PublishResult.Err("publish_failed", "no postId")
        val publishedAt = map["publishedAt"] as? String ?: ""
        return PublishResult.Ok(PostId(postId), publishedAt)
    }

    private fun mapFunctionsError(e: FirebaseFunctionsException): PublishResult.Err {
        val details = e.details as? Map<*, *>
        val localId = details?.get("localId") as? String ?: e.firstItem("blockId")
        val existing = details?.get("blockId") as? String ?: e.firstItem("existingBlockId")
        val reason = e.reason()
        val code = reason?.takeIf { it in KNOWN_CODES } ?: when (e.code) {
            FirebaseFunctionsException.Code.FAILED_PRECONDITION,
            FirebaseFunctionsException.Code.INVALID_ARGUMENT,
            -> "post_invalid"
            FirebaseFunctionsException.Code.ALREADY_EXISTS -> "name_taken"
            FirebaseFunctionsException.Code.PERMISSION_DENIED -> "not_owner"
            FirebaseFunctionsException.Code.UNAUTHENTICATED -> "unauthenticated"
            FirebaseFunctionsException.Code.NOT_FOUND -> "block_unavailable"
            else -> "publish_failed"
        }
        return PublishResult.Err(
            code = code,
            message = e.message.orEmpty(),
            localId = localId,
            existingBlockId = existing,
        )
    }

    private companion object {
        val KNOWN_CODES = setOf(
            "invalid_block",
            "name_taken",
            "block_unavailable",
            "photo_missing",
            "post_invalid",
            "not_owner",
            "unauthenticated",
            "bad_id",
            "profile_missing",
        )
    }
}

internal fun PublishRequest.toWire(): Map<String, Any?> {
    val published = frames.filterIsInstance<PublishFrame.NewBlock>()
    return mapOf(
        "postId" to postId?.value.orEmpty(),
        "title" to title,
        "body" to body,
        "visibility" to when (visibility) {
            Visibility.Public -> "public"
            Visibility.Private -> "private"
        },
        "frames" to frames.map { frame ->
            when (frame) {
                is PublishFrame.Photo -> if (frame.caption.isBlank()) {
                    mapOf("photo" to frame.path)
                } else {
                    mapOf("photo" to frame.path, "caption" to frame.caption)
                }
                is PublishFrame.Link -> mapOf("block" to frame.blockId.value)
                is PublishFrame.NewBlock -> mapOf("block" to (frame.blockId?.value ?: frame.localId))
            }
        },
        "blocks" to published.map { frame ->
            buildMap {
                put("id", frame.blockId?.value ?: frame.localId)
                put("keyword", frame.keyword)
                put("title", frame.title)
                put("fields", frame.fields.map { it.toWire() })
                // 복사해 고친 블록이면 원작 블록 id. 서버가 원작자를 함께 적는다(api.md).
                frame.forkOf?.let { put("forkOf", it.value) }
                // 같은 기록으로 추가(2026-11-10): 이름이 같은 내 블록이 있어도 새 블록으로.
                if (frame.asRecord) put("asRecord", true)
            }
        },
    )
}

private fun PublishField.toWire(): Map<String, Any?> = mapOf(
    "key" to key,
    "type" to type.toWire(),
    "value" to value.toWireValue(),
)

private fun FieldType.toWire(): Map<String, Any?> = when (this) {
    FieldType.Text -> mapOf("kind" to "text")
    FieldType.Link -> mapOf("kind" to "url")
    FieldType.Items -> mapOf("kind" to "items")
    FieldType.Percent -> mapOf("kind" to "percent")
    FieldType.Number -> mapOf("kind" to "number")
    is FieldType.Score -> mapOf("kind" to "score", "max" to max)
    is FieldType.Currency -> mapOf("kind" to "money", "code" to code.name)
    is FieldType.Table -> mapOf("kind" to "table", "rows" to rows, "cols" to cols)
    FieldType.Place -> mapOf("kind" to "place")
    FieldType.BlockRef -> mapOf("kind" to "block")
    FieldType.Parent -> mapOf("kind" to "parent")
    FieldType.Date -> mapOf("kind" to "date")
}

private fun Any?.toWireValue(): Any? = when (this) {
    null -> null
    is FieldValue.Text -> value
    is FieldValue.Link -> href
    is FieldValue.Items -> items
    is FieldValue.Percent -> value
    is FieldValue.Number -> value
    is FieldValue.Score -> value
    is FieldValue.Money -> minor
    is FieldValue.Pairs -> pairs.map { mapOf("k" to it.first, "v" to it.second) }
    is FieldValue.Place -> placeWire()
    is FieldValue.BlockRef -> blockRefWire()
    is FieldValue.Date -> value
    // 빈 칸은 값 없음(null). 예전엔 아래 toString()으로 "Empty" 글자가 저장됐다(2026-11-04 고침).
    is FieldValue.Empty -> null
    is String, is Number, is Boolean, is List<*>, is Map<*, *> -> this
    else -> toString()
}
