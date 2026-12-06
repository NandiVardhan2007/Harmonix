package com.nandu.harmonix.data.auth

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRepositoryTest {
    @Test
    fun signupRequiresEmailOtpBeforeTheSessionIsStored() = runBlocking {
        val gateway = FakeAuthGateway()
        val repository = AuthRepository(gateway, MemorySessionStore())

        repository.signUp("listener@example.test", "correct horse battery")

        assertEquals(listOf("signup:listener@example.test"), gateway.calls)
        assertNull(repository.currentUser.value)

        repository.confirmSignupOtp("listener@example.test", "123456")

        assertEquals("verify-signup:listener@example.test:123456", gateway.calls.last())
        assertEquals("user-1", repository.currentUser.value?.id)
    }

    @Test
    fun routinePasswordSignInDoesNotStartOtpFlow() = runBlocking {
        val gateway = FakeAuthGateway()
        val repository = AuthRepository(gateway, MemorySessionStore())

        repository.signInWithPassword("listener@example.test", "secret")

        assertEquals(listOf("password:listener@example.test"), gateway.calls)
        assertEquals("user-1", repository.currentUser.value?.id)
    }

    @Test
    fun passwordResetRequiresRecoveryOtpBeforeUpdatingPassword() = runBlocking {
        val gateway = FakeAuthGateway()
        val repository = AuthRepository(gateway, MemorySessionStore())

        repository.requestPasswordReset("listener@example.test")
        assertTrue(gateway.calls.last().startsWith("recovery-email:listener@example.test"))

        repository.confirmPasswordReset("listener@example.test", "654321", "new-secret")

        assertEquals(
            listOf("recovery-email:listener@example.test", "verify-recovery:listener@example.test:654321", "update-password", "sign-out"),
            gateway.calls,
        )
    }
}

private class FakeAuthGateway : SupabaseAuthGateway {
    val calls = mutableListOf<String>()
    private val user = AuthUser("user-1", "listener@example.test")
    private val session = AuthSession("access", "refresh", user, Long.MAX_VALUE)

    override suspend fun signUp(email: String, password: String) {
        calls += "signup:$email"
    }

    override suspend fun verifySignupOtp(email: String, token: String): AuthSession {
        calls += "verify-signup:$email:$token"
        return session
    }

    override suspend fun signInWithPassword(email: String, password: String): AuthSession {
        calls += "password:$email"
        return session
    }

    override suspend fun requestPasswordReset(email: String) {
        calls += "recovery-email:$email"
    }

    override suspend fun verifyRecoveryOtp(email: String, token: String): AuthSession {
        calls += "verify-recovery:$email:$token"
        return session
    }

    override suspend fun updatePassword(session: AuthSession, password: String) {
        calls += "update-password"
    }

    override suspend fun signOut(session: AuthSession) {
        calls += "sign-out"
    }

    override suspend fun refresh(session: AuthSession) = session
    override suspend fun exchangeOAuthCode(code: String, verifier: String) = session
    override fun googleOAuthUrl(challenge: String) = "https://auth.example.test?challenge=$challenge"
}

private class MemorySessionStore : AuthSessionStore {
    private var session: AuthSession? = null
    override fun load() = session
    override fun save(session: AuthSession) { this.session = session }
    override fun clear() { session = null }
}
