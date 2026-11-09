package com.arch.sns.core.data

import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

sealed interface DeletePostResult {
    data object Ok : DeletePostResult
    data class Err(val code: String, val message: String) : DeletePostResult
}

interface PostDeleter {
    suspend fun delete(postId: String): DeletePostResult
}

class LocalPostDeleter(
    private val repository: SocialRepository,
) : PostDeleter {
    override suspend fun delete(postId: String): DeletePostResult = runCatching {
        repository.deletePost(postId)
        DeletePostResult.Ok
    }.getOrElse {
        DeletePostResult.Err("delete_failed", it.message.orEmpty())
    }
}

class CallablePostDeleter(
    private val functions: FirebaseFunctions,
) : PostDeleter {
    override suspend fun delete(postId: String): DeletePostResult {
        return try {
            functions.getHttpsCallable("deletePost")
                .call(mapOf("postId" to postId, "preview" to false))
                .await()
            DeletePostResult.Ok
        } catch (e: FirebaseFunctionsException) {
            val code = e.reason()?.takeIf { it in DELETE_CODES } ?: when (e.code) {
                FirebaseFunctionsException.Code.PERMISSION_DENIED -> "not_owner"
                FirebaseFunctionsException.Code.UNAUTHENTICATED -> "unauthenticated"
                FirebaseFunctionsException.Code.NOT_FOUND -> "post_invalid"
                else -> "delete_failed"
            }
            DeletePostResult.Err(code, e.message.orEmpty())
        } catch (e: Exception) {
            DeletePostResult.Err("delete_failed", e.message.orEmpty())
        }
    }
}

class DeletePostUseCase(
    private val deleter: PostDeleter,
) {
    suspend operator fun invoke(postId: String): DeletePostResult = deleter.delete(postId)
}

private val DELETE_CODES = setOf("not_owner", "unauthenticated", "post_invalid", "bad_id")
