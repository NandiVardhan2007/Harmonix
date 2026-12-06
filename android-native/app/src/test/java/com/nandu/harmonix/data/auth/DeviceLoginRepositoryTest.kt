package com.nandu.harmonix.data.auth

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceLoginRepositoryTest {
    @Test
    fun approveAndDenyUseOneTimeRequestTransitions() = runBlocking {
        val gateway = FakeDeviceLoginGateway()
        val repository = DeviceLoginRepository(gateway)

        repository.approve("request-1")
        repository.deny("request-2")

        assertEquals(listOf("approve:request-1", "deny:request-2"), gateway.calls)
    }

    @Test
    fun duplicatePushNotificationDoesNotQueueTheSameApprovalTwice() {
        val repository = DeviceLoginRepository(FakeDeviceLoginGateway())

        assertTrue(repository.acceptNotification("request-1"))
        assertFalse(repository.acceptNotification("request-1"))
        assertFalse(repository.acceptNotification(""))
    }

    @Test
    fun unregisteringPushTokenCallsTheServerDeleteOperation() = runBlocking {
        val gateway = FakeDeviceLoginGateway()
        val repository = DeviceLoginRepository(gateway)

        repository.unregisterPushToken("fcm-token-123456789")

        assertEquals(listOf("unregister:fcm-token-123456789"), gateway.calls)
    }
}

private class FakeDeviceLoginGateway : DeviceLoginGateway {
    val calls = mutableListOf<String>()
    override suspend fun listPending() = emptyList<DeviceLoginRequest>()
    override suspend fun transition(id: String, approve: Boolean) { calls += "${if (approve) "approve" else "deny"}:$id" }
    override suspend fun registerPushToken(token: String) { calls += "register:$token" }
    override suspend fun unregisterPushToken(token: String) { calls += "unregister:$token" }
    override suspend fun listSessions() = emptyList<DeviceSession>()
    override suspend fun revokeSession(id: String) { calls += "revoke:$id" }
    override suspend fun registerSession() { calls += "register-session" }
}
