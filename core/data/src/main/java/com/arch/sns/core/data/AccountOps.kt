package com.arch.sns.core.data

import com.arch.sns.core.model.ProfileProblem
import com.arch.sns.core.model.ProfileRules
import com.arch.sns.core.model.User
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.tasks.await

data class DeletionPreview(
    val foreignPostCount: Int,
    val foreignBlockCount: Int,
)

sealed interface AccountResult {
    data object Ok : AccountResult

    data class Err(val code: String) : AccountResult
}

interface AccountOps {
    /** 첫 로그인. `users/{uid}`가 없을 때만. 이미 있으면 같은 아이디일 때 성공. */
    suspend fun createProfile(name: String, handle: String): AccountResult

    suspend fun updateProfile(name: String, handle: String, bio: String, photoPath: String? = null): AccountResult

    suspend fun previewDeletion(): DeletionPreview

    suspend fun requestDeletion(): AccountResult

    suspend fun restoreAccount(): AccountResult
}

class LocalAccountOps(
    private val store: SocialStore,
    private val auth: AuthClient? = null,
) : AccountOps {
    override suspend fun createProfile(name: String, handle: String): AccountResult {
        val now = Instant.now()
        var result: AccountResult = AccountResult.Ok
        store.update { snapshot ->
            val me = snapshot.users[snapshot.currentUserId]
            val taken = snapshot.users.values.filter { it.id != me?.id }.map { it.handle }.toSet()
            val problem = ProfileRules.check(
                name = name,
                handle = handle,
                bio = "",
                currentHandle = me?.handle.orEmpty(),
                takenHandles = taken,
                handleChangedAt = null,
                now = now,
            )
            if (problem != null) {
                result = AccountResult.Err(problem.name)
                return@update snapshot
            }
            if (me != null) return@update snapshot
            val id = snapshot.currentUserId
            snapshot.copy(
                users = snapshot.users + (
                    id to User(
                        id = id,
                        handle = ProfileRules.normalizeHandle(handle),
                        displayName = name.trim(),
                        bio = "",
                    )
                    ),
            )
        }
        return result
    }

    override suspend fun updateProfile(name: String, handle: String, bio: String, photoPath: String?): AccountResult {
        val now = Instant.now()
        var result: AccountResult = AccountResult.Ok
        store.update { snapshot ->
            val me = snapshot.users[snapshot.currentUserId]
            if (me == null) {
                result = AccountResult.Err("missing")
                return@update snapshot
            }
            val taken = snapshot.users.values.filter { it.id != me.id }.map { it.handle }.toSet()
            val problem = ProfileRules.check(
                name = name,
                handle = handle,
                bio = bio,
                currentHandle = me.handle,
                takenHandles = taken,
                handleChangedAt = me.handleChangedAt,
                now = now,
            )
            if (problem != null) {
                result = AccountResult.Err(problem.name)
                return@update snapshot
            }
            val nextHandle = ProfileRules.normalizeHandle(handle)
            val changed = nextHandle != ProfileRules.normalizeHandle(me.handle)
            snapshot.copy(
                users = snapshot.users + (
                    me.id to me.copy(
                        displayName = name.trim(),
                        handle = nextHandle,
                        bio = bio,
                        photoPath = if (photoPath == null) me.photoPath else photoPath.ifBlank { null },
                        handleChangedAt = if (changed) now else me.handleChangedAt,
                    )
                    ),
            )
        }
        return result
    }

    override suspend fun previewDeletion(): DeletionPreview = deletionPreview(store.current())

    override suspend fun requestDeletion(): AccountResult {
        val now = Instant.now()
        var result: AccountResult = AccountResult.Ok
        var markedId: String? = null
        store.update { snapshot ->
            val me = snapshot.users[snapshot.currentUserId]
            if (me == null) {
                result = AccountResult.Err("missing")
                return@update snapshot
            }
            if (me.deleteRequestedAt != null) return@update snapshot
            markedId = me.id
            snapshot.copy(
                users = snapshot.users + (me.id to me.copy(deleteRequestedAt = now)),
            )
        }
        markedId?.let { auth?.setDeletion(it, now) }
        return result
    }

    override suspend fun restoreAccount(): AccountResult {
        val now = Instant.now()
        var result: AccountResult = AccountResult.Ok
        var clearedId: String? = null
        var expiredId: String? = null
        store.update { snapshot ->
            val me = snapshot.users[snapshot.currentUserId]
            val requested = me?.deleteRequestedAt
            if (me == null || requested == null) {
                result = AccountResult.Err("not_deleting")
                return@update snapshot
            }
            if (!now.isBefore(requested.plus(ProfileRules.HANDLE_COOLDOWN_DAYS.toLong(), ChronoUnit.DAYS))) {
                result = AccountResult.Err("deletion_expired")
                expiredId = me.id
                return@update snapshot.withoutAccount(me.id)
            }
            clearedId = me.id
            snapshot.copy(users = snapshot.users + (me.id to me.copy(deleteRequestedAt = null)))
        }
        clearedId?.let { auth?.setDeletion(it, null) }
        expiredId?.let { auth?.forget(it) }
        return result
    }
}

class CallableAccountOps(
    private val functions: FirebaseFunctions,
) : AccountOps {
    override suspend fun createProfile(name: String, handle: String): AccountResult =
        call("createProfile", mapOf("name" to name, "handle" to handle))

    override suspend fun updateProfile(name: String, handle: String, bio: String, photoPath: String?): AccountResult {
        val payload = mutableMapOf<String, Any>("name" to name, "handle" to handle, "bio" to bio)
        if (photoPath != null) payload["photoPath"] = photoPath
        return call("updateProfile", payload)
    }

    override suspend fun previewDeletion(): DeletionPreview {
        return try {
            val data = functions.getHttpsCallable("requestAccountDeletion")
                .call(mapOf("preview" to true))
                .await()
                .data as? Map<*, *>
            DeletionPreview(
                foreignPostCount = (data?.get("foreignPostCount") as? Number)?.toInt() ?: 0,
                foreignBlockCount = (data?.get("foreignBlockCount") as? Number)?.toInt() ?: 0,
            )
        } catch (_: Exception) {
            DeletionPreview(0, 0)
        }
    }

    override suspend fun requestDeletion(): AccountResult =
        call("requestAccountDeletion", mapOf("preview" to false))

    override suspend fun restoreAccount(): AccountResult = call("restoreAccount", emptyMap())

    private suspend fun call(name: String, data: Map<String, Any>): AccountResult {
        return try {
            functions.getHttpsCallable(name).call(data).await()
            AccountResult.Ok
        } catch (e: FirebaseFunctionsException) {
            android.util.Log.e("AccountOps", "$name failed: ${e.code} ${e.details}", e)
            AccountResult.Err(accountCode(e))
        } catch (e: Exception) {
            android.util.Log.e("AccountOps", "$name failed", e)
            AccountResult.Err("account_failed")
        }
    }
}

internal fun deletionPreview(snapshot: SocialSnapshot): DeletionPreview {
    val me = snapshot.currentUserId
    val indexed = snapshot.ensureBlockIndex()
    val myBlockIds = indexed.allBlocks()
        .filter { block ->
            val owner = block.ownerId.value.ifBlank { null } ?: indexed.ownerOf(block.id.value)
            owner == me
        }
        .map { it.id.value }
        .toSet()
    val withLinks = indexed.ensureLinkIndex()
    val foreignLinks = withLinks.links.filter { link ->
        link.blockId.value in myBlockIds &&
            withLinks.posts.find { it.id == link.postId.value }?.authorId?.let { it != me } == true
    }
    val foreignPosts = foreignLinks.map { it.postId.value }.toSet().mapNotNull { id ->
        withLinks.posts.find { it.id == id }
    }
    val linked = foreignLinks.map { it.blockId.value }.toSet()
    return DeletionPreview(foreignPosts.size, linked.size)
}

private fun accountCode(error: FirebaseFunctionsException): String {
    val message = error.reason().orEmpty()
    PROFILE_CODES[message]?.let { return it }
    if (message in KNOWN_CODES) return message
    return when (error.code) {
        FirebaseFunctionsException.Code.UNAUTHENTICATED -> "unauthenticated"
        FirebaseFunctionsException.Code.ALREADY_EXISTS -> ProfileProblem.HandleTaken.name
        FirebaseFunctionsException.Code.FAILED_PRECONDITION -> message.ifBlank { "account_failed" }
        else -> "account_failed"
    }
}

private val PROFILE_CODES = mapOf(
    "name_empty" to ProfileProblem.NameEmpty.name,
    "name_too_long" to ProfileProblem.NameTooLong.name,
    "handle_shape" to ProfileProblem.HandleShape.name,
    "handle_taken" to ProfileProblem.HandleTaken.name,
    "profile_exists" to "profile_exists",
)

private val KNOWN_CODES = setOf(
    ProfileProblem.NameEmpty.name,
    ProfileProblem.NameTooLong.name,
    ProfileProblem.BioTooLong.name,
    ProfileProblem.HandleShape.name,
    ProfileProblem.HandleTaken.name,
    ProfileProblem.HandleTooSoon.name,
    "reauth_required",
    "reauth_mismatch",
    "deletion_expired",
    "not_deleting",
    "unauthenticated",
)
