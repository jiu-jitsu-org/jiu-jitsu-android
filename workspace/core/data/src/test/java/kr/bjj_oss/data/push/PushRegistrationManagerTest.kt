package kr.bjj_oss.data.push

import kr.bjj_oss.data.repository.PushTokenClient
import kr.bjj_oss.data.session.TokenSnapshot
import kr.bjj_oss.model.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

/** 네트워크/SDK 대신 지연 가능한 fake로 계정 경계·폐기 barrier·중복을 재현한다. */
class PushRegistrationManagerTest {
    private class Store : PushRegistrationStorage {
        var cached: String? = null
        var pending = false
        override suspend fun cachedToken() = cached
        override suspend fun cacheToken(token: String?) { cached = token }
        override suspend fun pendingDeletion() = pending
        override suspend fun setPendingDeletion(pending: Boolean) { this.pending = pending }
        override suspend fun deviceId() = "FAKE_INSTALLATION"
    }
    private class Client : PushTokenClient {
        var allowed = true
        var current = "FAKE_TOKEN_A"
        var tokenCalls = 0
        var deleteCalls = 0
        var deleteFails = false
        var cleared = false
        override fun canDisplayNotifications() = allowed
        override suspend fun token(): String { tokenCalls++; return current }
        override suspend fun deleteToken() {
            deleteCalls++
            if (deleteFails) throw IllegalStateException("FAKE_OFFLINE")
        }
        override fun clearNotifications() { cleared = true }
    }
    private class Fixture {
        val store = Store()
        val client = Client()
        var session = TokenSnapshot(1, "FAKE_ACCOUNT_A", "FAKE_REFRESH_A")
        val registrations = mutableListOf<Pair<Long, String>>()
        val logouts = mutableListOf<Pair<Long, String?>>()
        var failRegistration = false
        var failLogout = false
        var registering: suspend () -> Unit = {}
        fun manager() = PushRegistrationManager(store, client, { session }, { before, token, id ->
            assertEquals("FAKE_INSTALLATION", id)
            registering()
            if (failRegistration) AppResult.Failure(AppError(AppErrorKind.NETWORK, retryable = true))
            else { registrations += before.revision to token; AppResult.Success(Unit) }
        }, { before, token ->
            logouts += before.revision to token
            if (failLogout) throw IllegalStateException("FAKE_LOGOUT_FAILURE")
        })
    }

    @Test fun guestOrDeniedPermissionDoesNotFetchOrRegisterToken() = runBlocking {
        val f = Fixture(); val manager = f.manager()
        f.session = TokenSnapshot(1, null, null)
        manager.synchronize()
        f.session = TokenSnapshot(2, "FAKE_ACCOUNT_A", "FAKE_REFRESH_A")
        f.client.allowed = false
        manager.synchronize()
        assertEquals(0, f.client.tokenCalls)
        assertTrue(f.registrations.isEmpty())
    }

    @Test fun simultaneousTriggersRegisterOnceAndRotationRegistersAgain() = runBlocking {
        val f = Fixture(); val manager = f.manager()
        (1..8).map { async { manager.synchronize() } }.awaitAll()
        assertEquals(listOf(1L to "FAKE_TOKEN_A"), f.registrations)
        f.client.current = "FAKE_TOKEN_B"
        manager.synchronize()
        assertEquals(2, f.registrations.size)
    }

    @Test fun cachedRegistrationRetriesUntilSdkConfirmsLatestToken() = runBlocking {
        val f = Fixture()
        val manager = f.manager()
        f.store.cached = "FAKE_TOKEN_A"
        f.client.current = ""

        repeat(2) {
            val failure = manager.synchronize() as AppResult.Failure
            assertTrue(failure.error.retryable)
        }
        assertEquals(listOf(1L to "FAKE_TOKEN_A"), f.registrations)

        f.client.current = "FAKE_TOKEN_B"
        assertTrue(manager.synchronize() is AppResult.Success)
        assertEquals(listOf(1L to "FAKE_TOKEN_A", 1L to "FAKE_TOKEN_B"), f.registrations)
    }

    @Test fun failedRegistrationCanRetryAndIsNotCachedAsSuccessful() = runBlocking {
        val f = Fixture(); val manager = f.manager()
        f.failRegistration = true
        assertTrue(manager.synchronize() is AppResult.Failure)
        f.failRegistration = false
        assertTrue(manager.synchronize() is AppResult.Success)
        assertEquals(1, f.registrations.size)
    }

    @Test fun logoutFailureStillDeletesSdkTokenAndClearsLocalSession() = runBlocking {
        val f = Fixture(); val manager = f.manager()
        manager.synchronize(); f.failLogout = true
        manager.changeSession({ true }) { f.session = TokenSnapshot(2, null, null) }
        assertEquals(listOf(1L to "FAKE_TOKEN_A"), f.logouts)
        assertNull(f.session.accessToken)
        assertNull(f.store.cached)
        assertFalse(f.store.pending)
        assertTrue(f.client.cleared)
    }

    @Test fun pendingDeletionSurvivesManagerRecreationAndBlocksNewAccountRegistration() = runBlocking {
        val f = Fixture(); var manager = f.manager()
        manager.synchronize(); f.client.deleteFails = true
        manager.changeSession({ true }) { f.session = TokenSnapshot(2, "FAKE_ACCOUNT_B", "FAKE_REFRESH_B") }
        assertTrue(f.store.pending)
        manager = f.manager() // 프로세스 재시작: in-memory 성공 캐시는 사라지고 영속 대기는 남는다.
        assertTrue(manager.synchronize() is AppResult.Failure)
        assertEquals(1, f.registrations.size)
        f.client.deleteFails = false; f.client.current = "FAKE_TOKEN_B"
        assertTrue(manager.synchronize() is AppResult.Success)
        assertFalse(f.store.pending)
        assertEquals(2L to "FAKE_TOKEN_B", f.registrations.last())
    }

    @Test fun deletionRetriesEvenForGuestWithoutDisplayPermission() = runBlocking {
        val f = Fixture(); f.store.pending = true; f.client.allowed = false
        f.session = TokenSnapshot(2, null, null)
        f.manager().synchronize()
        assertEquals(1, f.client.deleteCalls)
        assertEquals(0, f.client.tokenCalls)
        assertFalse(f.store.pending)
    }

    @Test fun accountChangeWaitsForRegistrationThenUnlinksOldAccountBeforeNewRegistration() = runBlocking {
        val f = Fixture(); val manager = f.manager()
        val started = CompletableDeferred<Unit>(); val finish = CompletableDeferred<Unit>()
        f.registering = { started.complete(Unit); finish.await() }
        val registration = async { manager.synchronize() }
        started.await()
        val switch = async(start = CoroutineStart.UNDISPATCHED) {
            manager.changeSession({ true }) { f.session = TokenSnapshot(2, "FAKE_ACCOUNT_B", "FAKE_REFRESH_B") }
        }
        assertFalse(switch.isCompleted)
        finish.complete(Unit); registration.await(); switch.await()
        f.registering = {}; f.client.current = "FAKE_TOKEN_B"
        manager.synchronize()
        assertEquals(listOf(1L to "FAKE_TOKEN_A", 2L to "FAKE_TOKEN_B"), f.registrations)
        assertEquals(listOf(1L to "FAKE_TOKEN_A"), f.logouts)
    }

    @Test fun cancellationIsPropagatedAndNeverMarksRegistrationComplete() = runBlocking {
        val f = Fixture(); val manager = f.manager()
        f.registering = { throw CancellationException("FAKE_CANCEL") }
        try { manager.synchronize(); fail("Cancellation must propagate") } catch (_: CancellationException) { }
        f.registering = {}
        assertTrue(manager.synchronize() is AppResult.Success)
        assertEquals(1, f.registrations.size)
    }
}
