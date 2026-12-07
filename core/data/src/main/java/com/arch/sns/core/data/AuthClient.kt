package com.arch.sns.core.data

import android.app.Activity
import android.content.Context
import com.arch.sns.core.model.User
import com.arch.sns.core.network.BuildConfig
import com.arch.sns.core.network.prepareFirebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.GoogleAuthProvider
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.tasks.await

data class SignedInUser(
    val id: String,
    val email: String,
    val handle: String,
    val name: String,
    val bio: String,
    val provider: String,
    val handleChangedAt: Instant? = null,
    val photoPath: String = "",
    val deleteRequestedAt: Instant? = null,
) {
    fun toUser(): User = User(
        id = id,
        handle = handle,
        displayName = name,
        bio = bio,
        photoPath = photoPath.ifBlank { null },
        handleChangedAt = handleChangedAt,
        deleteRequestedAt = deleteRequestedAt,
    )
}

sealed interface AuthResult {
    data class SignedIn(val user: SignedInUser) : AuthResult

    data class Err(val code: String) : AuthResult
}

interface AuthClient {
    fun current(): SignedInUser?

    fun knownUsers(): List<SignedInUser>

    suspend fun signUpEmail(email: String, password: String): AuthResult

    suspend fun signInEmail(email: String, password: String): AuthResult

    suspend fun signInProvider(activity: Activity?, provider: String): AuthResult

    suspend fun continueSample(): AuthResult

    /**
     * 이메일 인증(2026-11-12). 이메일·비밀번호로 가입했는데 아직 메일 링크를 누르지 않았으면 true.
     * Google 가입, 기기 안 계정(memory·local), 에뮬레이터는 늘 false.
     */
    fun needsEmailVerification(): Boolean = false

    /** 인증 메일을 (다시) 보낸다. 성공하면 null, 아니면 오류 코드. */
    suspend fun sendEmailVerification(): String? = null

    /** 서버에서 인증 여부를 다시 읽는다(토큰도 새로 받아 서버 함수가 확인된 걸 보게). 확인됐으면 true. */
    suspend fun refreshEmailVerified(): Boolean = true

    /** 비밀번호 재설정 메일. 성공하면 null, 아니면 오류 코드. */
    suspend fun sendPasswordReset(email: String): String? = "provider_unavailable"

    /** 계정 삭제 전에 같은 계정으로 다시 로그인한다. */
    suspend fun confirmSignIn(activity: Activity?, email: String, password: String): AuthResult

    fun saveProfile(id: String, name: String, handle: String, bio: String, photoPath: String? = null)

    fun setDeletion(id: String, at: Instant?)

    fun forget(id: String)

    fun signOut()
}

interface AuthStore {
    fun get(key: String): String?

    fun put(key: String, value: String?)
}

object AuthClients {
    fun create(context: Context): AuthClient {
        val appContext = context.applicationContext
        val memory = MemoryAuthClient(PreferenceAuthStore(appContext))
        if (BuildConfig.BACKEND == "memory" || BuildConfig.BACKEND == "local") return memory
        prepareFirebase(appContext)
        return if (FirebaseApp.getApps(appContext).isEmpty()) memory else FirebaseAuthClient(memory)
    }
}

class PreferenceAuthStore(context: Context) : AuthStore {
    private val prefs = context.getSharedPreferences("auth", Context.MODE_PRIVATE)

    override fun get(key: String): String? = prefs.getString(key, null)

    override fun put(key: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(key) else putString(key, value)
        }.apply()
    }
}

class MemoryAuthClient(
    private val store: AuthStore,
) : AuthClient {
    override fun current(): SignedInUser? {
        val id = store.get(CURRENT) ?: return null
        return records().find { it.user.id == id }?.user
    }

    override fun knownUsers(): List<SignedInUser> = records().map { it.user }

    override suspend fun signUpEmail(email: String, password: String): AuthResult {
        val normalized = normalizeEmail(email) ?: return AuthResult.Err("email_invalid")
        if (password.length < MIN_PASSWORD) return AuthResult.Err("password_short")
        val existing = records()
        if (existing.any { it.user.email.equals(normalized, ignoreCase = true) && it.user.provider == EMAIL }) {
            return AuthResult.Err("email_taken")
        }
        val salt = UUID.randomUUID().toString()
        val user = SignedInUser(
            id = "user-${UUID.randomUUID()}",
            email = normalized,
            handle = "",
            name = "",
            bio = "",
            provider = EMAIL,
        )
        write(existing + Record(user, salt, hash(salt, password)))
        store.put(CURRENT, user.id)
        return AuthResult.SignedIn(user)
    }

    override suspend fun signInEmail(email: String, password: String): AuthResult {
        val normalized = normalizeEmail(email) ?: return AuthResult.Err("email_invalid")
        val record = records().find { it.user.email.equals(normalized, ignoreCase = true) && it.user.provider == EMAIL }
            ?: return AuthResult.Err("unknown_email")
        if (record.salt.isEmpty() || hash(record.salt, password) != record.hash) {
            return AuthResult.Err("wrong_password")
        }
        store.put(CURRENT, record.user.id)
        return AuthResult.SignedIn(record.user)
    }

    override suspend fun signInProvider(activity: Activity?, provider: String): AuthResult {
        val name = provider.lowercase()
        if (name != GOOGLE && name != APPLE) return AuthResult.Err("provider_unavailable")
        val existing = records().find { it.user.provider == name }
        if (existing != null) {
            store.put(CURRENT, existing.user.id)
            return AuthResult.SignedIn(existing.user)
        }
        val user = SignedInUser(
            id = "user-$name",
            email = "",
            handle = "",
            name = "",
            bio = "",
            provider = name,
        )
        write(records() + Record(user, "", ""))
        store.put(CURRENT, user.id)
        return AuthResult.SignedIn(user)
    }

    override suspend fun confirmSignIn(activity: Activity?, email: String, password: String): AuthResult {
        val me = current() ?: return AuthResult.Err("unauthenticated")
        return when (me.provider) {
            EMAIL -> {
                val normalized = normalizeEmail(email) ?: return AuthResult.Err("email_invalid")
                if (!me.email.equals(normalized, ignoreCase = true)) return AuthResult.Err("reauth_mismatch")
                val record = records().find { it.user.id == me.id } ?: return AuthResult.Err("unauthenticated")
                if (record.salt.isEmpty() || hash(record.salt, password) != record.hash) {
                    return AuthResult.Err("wrong_password")
                }
                AuthResult.SignedIn(me)
            }
            GOOGLE, APPLE -> {
                val result = signInProvider(activity, me.provider)
                if (result is AuthResult.SignedIn && result.user.id != me.id) {
                    store.put(CURRENT, me.id)
                    AuthResult.Err("reauth_mismatch")
                } else {
                    result
                }
            }
            SAMPLE -> {
                val result = continueSample()
                if (result is AuthResult.SignedIn && result.user.id != me.id) {
                    AuthResult.Err("reauth_mismatch")
                } else {
                    result
                }
            }
            else -> AuthResult.Err("reauth_required")
        }
    }

    override suspend fun continueSample(): AuthResult {
        val existing = records().find { it.user.id == SampleSocial.ME }
        val user = existing?.user ?: SignedInUser(
            id = SampleSocial.ME,
            email = "",
            handle = "sohyeon",
            name = "소현",
            bio = "만들고 있는 것들을 적어요.",
            provider = SAMPLE,
        )
        if (existing == null) write(records() + Record(user, "", ""))
        store.put(CURRENT, user.id)
        return AuthResult.SignedIn(user)
    }

    override fun saveProfile(id: String, name: String, handle: String, bio: String, photoPath: String?) {
        val all = records().toMutableList()
        val index = all.indexOfFirst { it.user.id == id }
        if (index < 0) {
            all += Record(
                SignedInUser(id, "", handle, name.trim(), bio, EMAIL, photoPath = photoPath.orEmpty()),
                "",
                "",
            )
            write(all)
            return
        }
        val current = all[index].user
        val changed = current.handle != handle
        all[index] = all[index].copy(
            user = current.copy(
                name = name.trim(),
                handle = handle,
                bio = bio,
                photoPath = photoPath ?: current.photoPath,
                handleChangedAt = if (changed) Instant.now() else current.handleChangedAt,
            ),
        )
        write(all)
    }

    override fun setDeletion(id: String, at: Instant?) {
        val all = records().toMutableList()
        val index = all.indexOfFirst { it.user.id == id }
        if (index < 0) return
        all[index] = all[index].copy(user = all[index].user.copy(deleteRequestedAt = at))
        write(all)
    }

    override fun forget(id: String) {
        write(records().filter { it.user.id != id })
        if (store.get(CURRENT) == id) store.put(CURRENT, null)
    }

    override fun signOut() {
        store.put(CURRENT, null)
    }

    internal fun remember(user: SignedInUser) {
        val all = records()
        if (all.none { it.user.id == user.id }) write(all + Record(user, "", ""))
        store.put(CURRENT, user.id)
    }

    private fun records(): List<Record> =
        store.get(ACCOUNTS).orEmpty().lineSequence().mapNotNull { decode(it) }.toList()

    private fun write(records: List<Record>) {
        store.put(ACCOUNTS, records.joinToString("\n") { encode(it) })
    }

    private fun encode(record: Record): String = listOf(
        record.user.id,
        record.user.email,
        record.user.handle,
        record.user.name.replace(SEP, " ").replace("\n", " "),
        record.user.bio.replace(SEP, " ").replace("\n", " "),
        record.user.provider,
        record.user.handleChangedAt?.toEpochMilli()?.toString().orEmpty(),
        record.salt,
        record.hash,
        record.user.photoPath.replace(SEP, " ").replace("\n", " "),
        record.user.deleteRequestedAt?.toEpochMilli()?.toString().orEmpty(),
    ).joinToString(SEP)

    private fun decode(line: String): Record? {
        val parts = line.split(SEP)
        if (parts.size < 9) return null
        val user = SignedInUser(
            id = parts[0],
            email = parts[1],
            handle = parts[2],
            name = parts[3],
            bio = parts[4],
            provider = parts[5],
            handleChangedAt = parts[6].toLongOrNull()?.let(Instant::ofEpochMilli),
            photoPath = parts.getOrNull(9).orEmpty(),
            deleteRequestedAt = parts.getOrNull(10)?.toLongOrNull()?.let(Instant::ofEpochMilli),
        )
        return Record(user, parts[7], parts[8])
    }

    private data class Record(val user: SignedInUser, val salt: String, val hash: String)

    companion object {
        const val EMAIL = "email"
        const val GOOGLE = "google"
        const val APPLE = "apple"
        const val SAMPLE = "sample"
        private const val CURRENT = "current"
        private const val ACCOUNTS = "accounts"
        private const val SEP = "\u001f"
        private const val MIN_PASSWORD = 8
    }
}

/**
 * Firebase Auth 이메일·Google·Apple.
 * 프로필 글자는 로컬 기록에 남겨 다음 실행에서 이름과 아이디를 바로 쓴다.
 */
class FirebaseAuthClient(
    private val local: MemoryAuthClient,
) : AuthClient {
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    override fun current(): SignedInUser? {
        val firebase = auth.currentUser ?: return null
        return local.knownUsers().find { it.id == firebase.uid } ?: SignedInUser(
            id = firebase.uid,
            email = firebase.email.orEmpty(),
            handle = "",
            name = firebase.displayName.orEmpty(),
            bio = "",
            provider = firebase.providerData.firstOrNull()?.providerId ?: MemoryAuthClient.EMAIL,
        )
    }

    override fun knownUsers(): List<SignedInUser> = local.knownUsers()

    override suspend fun signUpEmail(email: String, password: String): AuthResult =
        emailAuth(email, password, create = true)

    override suspend fun signInEmail(email: String, password: String): AuthResult =
        emailAuth(email, password, create = false)

    override suspend fun signInProvider(activity: Activity?, provider: String): AuthResult {
        val host = activity ?: return AuthResult.Err("provider_unavailable")
        val id = when (provider.lowercase()) {
            MemoryAuthClient.GOOGLE -> "google.com"
            MemoryAuthClient.APPLE -> "apple.com"
            else -> return AuthResult.Err("provider_unavailable")
        }
        return try {
            if (id == "google.com") {
                // Google(2026-12-04): Credential Manager로 계정을 고르고 ID 토큰으로 Firebase에 로그인.
                val credential = googleCredential(host) ?: return AuthResult.Err("provider_unavailable")
                auth.signInWithCredential(credential).await()
            } else {
                val built = OAuthProvider.newBuilder(id).apply {
                    scopes = listOf("email", "name")
                }.build()
                auth.startActivityForSignInWithProvider(host, built).await()
            }
            AuthResult.SignedIn(cacheCurrent(provider.lowercase()))
        } catch (error: GetCredentialCancellationException) {
            AuthResult.Err("canceled")
        } catch (error: Exception) {
            android.util.Log.w("ArchAuth", "provider sign-in failed: $id", error)
            AuthResult.Err(authCode(error))
        }
    }

    /**
     * Google 계정 고르기 창 → Firebase 자격 증명. 웹 클라이언트 ID는 google-services 플러그인이 앱에 만든
     * `default_web_client_id`(app/src/main/res/raw/keep.xml로 줄이기에서 지켜 둠). 없으면 null.
     * 이 앱의 패키지와 서명 지문(SHA-1)이 Firebase 콘솔에 등록돼 있어야 창이 뜬다.
     */
    private suspend fun googleCredential(activity: Activity): AuthCredential? {
        val resId = activity.resources.getIdentifier("default_web_client_id", "string", activity.packageName)
        if (resId == 0) return null
        val option = GetSignInWithGoogleOption.Builder(activity.getString(resId)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = CredentialManager.create(activity).getCredential(activity, request)
        val credential = result.credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return null
        }
        val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
        return GoogleAuthProvider.getCredential(token, null)
    }

    override suspend fun confirmSignIn(activity: Activity?, email: String, password: String): AuthResult {
        val user = auth.currentUser ?: return AuthResult.Err("unauthenticated")
        val me = current() ?: return AuthResult.Err("unauthenticated")
        return when (me.provider) {
            MemoryAuthClient.EMAIL -> {
                val normalized = normalizeEmail(email) ?: return AuthResult.Err("email_invalid")
                if (!user.email.orEmpty().equals(normalized, ignoreCase = true)) {
                    return AuthResult.Err("reauth_mismatch")
                }
                try {
                    user.reauthenticate(EmailAuthProvider.getCredential(normalized, password)).await()
                    AuthResult.SignedIn(me)
                } catch (error: Exception) {
                    AuthResult.Err(authCode(error))
                }
            }
            MemoryAuthClient.GOOGLE, MemoryAuthClient.APPLE -> {
                val host = activity ?: return AuthResult.Err("provider_unavailable")
                val id = if (me.provider == MemoryAuthClient.GOOGLE) "google.com" else "apple.com"
                try {
                    if (id == "google.com") {
                        val credential = googleCredential(host) ?: return AuthResult.Err("provider_unavailable")
                        user.reauthenticate(credential).await()
                    } else {
                        val built = OAuthProvider.newBuilder(id).apply {
                            scopes = listOf("email", "name")
                        }.build()
                        user.startActivityForReauthenticateWithProvider(host, built).await()
                    }
                    AuthResult.SignedIn(cacheCurrent(me.provider))
                } catch (error: GetCredentialCancellationException) {
                    AuthResult.Err("canceled")
                } catch (error: Exception) {
                    AuthResult.Err(authCode(error))
                }
            }
            MemoryAuthClient.SAMPLE -> local.confirmSignIn(activity, email, password)
            else -> AuthResult.Err("reauth_required")
        }
    }

    override suspend fun continueSample(): AuthResult {
        auth.signOut()
        return local.continueSample()
    }

    override fun needsEmailVerification(): Boolean {
        if (BuildConfig.BACKEND == "emulator") return false
        val user = auth.currentUser ?: return false
        val byPassword = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
        val byOther = user.providerData.any { it.providerId == "google.com" || it.providerId == "apple.com" }
        return byPassword && !byOther && !user.isEmailVerified
    }

    override suspend fun sendEmailVerification(): String? {
        val user = auth.currentUser ?: return "unauthenticated"
        return try {
            auth.setLanguageCode("ko")
            user.sendEmailVerification().await()
            null
        } catch (error: Exception) {
            authCode(error)
        }
    }

    override suspend fun refreshEmailVerified(): Boolean {
        val user = auth.currentUser ?: return false
        return try {
            user.reload().await()
            val fresh = auth.currentUser ?: return false
            if (fresh.isEmailVerified) fresh.getIdToken(true).await()
            fresh.isEmailVerified
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun sendPasswordReset(email: String): String? {
        val normalized = normalizeEmail(email) ?: return "email_invalid"
        return try {
            auth.setLanguageCode("ko")
            auth.sendPasswordResetEmail(normalized).await()
            null
        } catch (error: Exception) {
            authCode(error)
        }
    }

    override fun saveProfile(id: String, name: String, handle: String, bio: String, photoPath: String?) {
        local.saveProfile(id, name, handle, bio, photoPath)
    }

    override fun setDeletion(id: String, at: Instant?) {
        local.setDeletion(id, at)
    }

    override fun forget(id: String) {
        local.forget(id)
        if (auth.currentUser?.uid == id) auth.signOut()
    }

    override fun signOut() {
        auth.signOut()
        local.signOut()
    }

    private suspend fun emailAuth(email: String, password: String, create: Boolean): AuthResult {
        val normalized = normalizeEmail(email) ?: return AuthResult.Err("email_invalid")
        if (password.length < 8) return AuthResult.Err("password_short")
        return try {
            if (create) {
                auth.createUserWithEmailAndPassword(normalized, password).await()
                // 가입하면 바로 인증 메일(실패해도 확인 화면에서 다시 보낼 수 있다).
                runCatching { sendEmailVerification() }
            } else {
                auth.signInWithEmailAndPassword(normalized, password).await()
            }
            AuthResult.SignedIn(cacheCurrent(MemoryAuthClient.EMAIL))
        } catch (error: Exception) {
            AuthResult.Err(authCode(error))
        }
    }

    private fun cacheCurrent(provider: String): SignedInUser {
        val firebase = auth.currentUser ?: return SignedInUser("", "", "", "", "", provider)
        val cached = local.knownUsers().find { it.id == firebase.uid }
        val user = SignedInUser(
            id = firebase.uid,
            email = firebase.email.orEmpty(),
            handle = cached?.handle.orEmpty(),
            name = cached?.name?.ifBlank { firebase.displayName.orEmpty() }.orEmpty(),
            bio = cached?.bio.orEmpty(),
            provider = provider,
            handleChangedAt = cached?.handleChangedAt,
        )
        local.remember(user)
        return local.current() ?: user
    }
}

private fun authCode(error: Exception): String = when {
    // 콘솔 비밀번호 정책(2026-11-12: 대·소문자, 숫자, 특수문자, 8자 이상)에 어긋남. 하위 예외보다 먼저 본다.
    (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode == "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS" -> "password_policy"
    error is com.google.firebase.FirebaseTooManyRequestsException -> "too_many_requests"
    error is FirebaseAuthUserCollisionException -> "email_taken"
    error is FirebaseAuthWeakPasswordException -> "password_short"
    error is FirebaseAuthInvalidCredentialsException -> "wrong_password"
    error is FirebaseAuthInvalidUserException -> "unknown_email"
    else -> "auth_failed"
}

private fun normalizeEmail(email: String): String? {
    val trimmed = email.trim().lowercase()
    if (!trimmed.contains("@") || !trimmed.contains(".") || trimmed.any { it.isWhitespace() }) return null
    return trimmed
}

private fun hash(salt: String, password: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest("$salt:$password".toByteArray())
    return digest.joinToString("") { "%02x".format(it) }
}
