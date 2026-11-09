package com.arch.sns.core.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryAuthClientTest {
    private val store = MapAuthStore()
    private val auth = MemoryAuthClient(store)

    @Test
    fun signUpThenSignInRestoresTheSameAccount() = runBlocking {
        val created = auth.signUpEmail("Me@Arch.app", "password1")
        val user = (created as AuthResult.SignedIn).user
        assertEquals("me@arch.app", user.email)
        assertEquals("", user.handle)
        auth.signOut()
        assertNull(auth.current())

        val again = MemoryAuthClient(store).signInEmail("me@arch.app", "password1")
        assertEquals(user.id, (again as AuthResult.SignedIn).user.id)
        assertEquals(user.id, MemoryAuthClient(store).current()?.id)
    }

    @Test
    fun rejectsShortPasswordTakenEmailAndWrongPassword() = runBlocking {
        assertEquals("email_invalid", (auth.signUpEmail("nope", "password1") as AuthResult.Err).code)
        assertEquals("password_short", (auth.signUpEmail("a@b.co", "short") as AuthResult.Err).code)
        assertTrue(auth.signUpEmail("a@b.co", "password1") is AuthResult.SignedIn)
        assertEquals("email_taken", (auth.signUpEmail("a@b.co", "password1") as AuthResult.Err).code)
        auth.signOut()
        assertEquals("wrong_password", (auth.signInEmail("a@b.co", "password2") as AuthResult.Err).code)
        assertTrue(auth.signInEmail("a@b.co", "password1") is AuthResult.SignedIn)
        assertEquals("wrong_password", (auth.confirmSignIn(null, "a@b.co", "password2") as AuthResult.Err).code)
        assertTrue(auth.confirmSignIn(null, "a@b.co", "password1") is AuthResult.SignedIn)
        assertEquals("unknown_email", (auth.signInEmail("other@b.co", "password1") as AuthResult.Err).code)
    }

    @Test
    fun providerAndSampleThenProfileStick() = runBlocking {
        val google = auth.signInProvider(null, MemoryAuthClient.GOOGLE) as AuthResult.SignedIn
        assertEquals("", google.user.handle)
        auth.saveProfile(google.user.id, "소현", "arch_note", "소개", "/tmp/me.jpg")
        val again = MemoryAuthClient(store).current()
        assertEquals("arch_note", again?.handle)
        assertEquals("/tmp/me.jpg", again?.photoPath)

        val sample = auth.continueSample() as AuthResult.SignedIn
        assertEquals(SampleSocial.ME, sample.user.id)
        assertEquals("sohyeon", sample.user.handle)
    }
}

private class MapAuthStore : AuthStore {
    private val values = mutableMapOf<String, String>()

    override fun get(key: String): String? = values[key]

    override fun put(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}
