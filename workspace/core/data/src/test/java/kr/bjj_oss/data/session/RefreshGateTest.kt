package kr.bjj_oss.data.session

import kr.bjj_oss.model.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class RefreshGateTest {
    @Test fun webDelegationReusesCommittedRotationUntilThirtySeconds() = runBlocking {
        var state = TokenSnapshot(0, "FAKE_OLD", "FAKE_REFRESH")
        var now = 0L
        var calls = 0
        val gate = RefreshGate(
            snapshot = { state },
            fetch = {
                calls++
                AppResult.Success("FAKE_ACCESS_$calls" to "FAKE_REFRESH_$calls")
            },
            commit = { before, access, refresh ->
                state = TokenSnapshot(before.revision, access, refresh)
                true
            },
            elapsedMillis = { now },
        )
        gate.refresh(state.accessToken)
        now = 29_999
        assertEquals(AppResult.Success("FAKE_ACCESS_1"), gate.refresh(state.accessToken, reusableWebToken = { true }))
        now = 30_000
        assertEquals(AppResult.Success("FAKE_ACCESS_2"), gate.refresh(state.accessToken, reusableWebToken = { true }))
        assertEquals(AppResult.Success("FAKE_ACCESS_3"), gate.refresh(state.accessToken, reusableWebToken = { false }))
        assertEquals(AppResult.Success("FAKE_ACCESS_4"), gate.refresh(state.accessToken))
    }

    @Test fun simultaneousRestAndWebRequestsRotateOnlyOnce() = runBlocking {
        val state = AtomicReference(TokenSnapshot(0, "FAKE_OLD", "FAKE_REFRESH"))
        val calls = AtomicInteger()
        val gate = RefreshGate({ state.get() }, {
            calls.incrementAndGet(); delay(40); AppResult.Success("FAKE_NEW" to "FAKE_ROTATED")
        }, { before, access, refresh -> state.compareAndSet(before, TokenSnapshot(before.revision, access, refresh)) })
        val results = (1..12).map { async(Dispatchers.Default) { gate.refresh("FAKE_OLD") } }.awaitAll()
        assertEquals(1, calls.get())
        assertTrue(results.all { it == AppResult.Success("FAKE_NEW") })
    }
    @Test fun logoutDuringRefreshCannotResurrectSession() = runBlocking {
        val state = AtomicReference(TokenSnapshot(0, "FAKE_OLD", "FAKE_REFRESH"))
        val started = CompletableDeferred<Unit>(); val finish = CompletableDeferred<Unit>()
        val gate = RefreshGate({ state.get() }, {
            started.complete(Unit); finish.await(); AppResult.Success("FAKE_NEW" to "FAKE_ROTATED")
        }, { before, access, refresh -> state.compareAndSet(before, TokenSnapshot(before.revision, access, refresh)) })
        val result = async { gate.refresh("FAKE_OLD") }
        started.await(); state.set(TokenSnapshot(1, null, null)); finish.complete(Unit)
        assertTrue(result.await() is AppResult.Failure)
        assertNull(state.get().accessToken)
    }
    @Test fun accountSwitchDuringRefreshCannotReplaceNewAccount() = runBlocking {
        val state = AtomicReference(TokenSnapshot(0, "FAKE_A", "FAKE_REFRESH_A"))
        val gate = RefreshGate({ state.get() }, {
            state.set(TokenSnapshot(1, "FAKE_B", "FAKE_REFRESH_B"))
            AppResult.Success("FAKE_A_NEW" to "FAKE_ROTATED")
        }, { before, access, refresh -> state.compareAndSet(before, TokenSnapshot(before.revision, access, refresh)) })
        assertTrue(gate.refresh("FAKE_A") is AppResult.Failure)
        assertEquals("FAKE_B", state.get().accessToken)
    }
    @Test fun expiredRequestFromPreviousAccountDoesNotRetryWithNewAccountsToken() = runBlocking {
        val gate = RefreshGate({ TokenSnapshot(1, "FAKE_B", "FAKE_REFRESH_B") }, {
            error("Must not fetch for an old account request")
        }, { _, _, _ -> error("Must not write") })
        assertTrue(gate.refresh("FAKE_A", expectedRevision = 0) is AppResult.Failure)
    }
    @Test fun concurrentFailuresShareOneAttemptButLaterRetryIsAllowed() = runBlocking {
        val calls = AtomicInteger()
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val gate = RefreshGate({ TokenSnapshot(0, "FAKE_OLD", "FAKE_REFRESH") }, {
            calls.incrementAndGet(); started.complete(Unit); finish.await()
            AppResult.Failure(AppError(AppErrorKind.NETWORK))
        }, { _, _, _ -> error("Must not write") })
        val first = async { gate.refresh("FAKE_OLD") }
        started.await()
        val others = (1..5).map { async(start = CoroutineStart.UNDISPATCHED) { gate.refresh("FAKE_OLD") } }
        finish.complete(Unit)
        assertTrue(first.await() is AppResult.Failure)
        others.awaitAll()
        assertEquals(1, calls.get())
        gate.refresh("FAKE_OLD")
        assertEquals(2, calls.get())
    }
    @Test fun onlyDefinitiveRefreshFailuresEndTheSession() {
        for (code in listOf("A0002", "A0003", "A0009", "U0002")) {
            assertTrue(refreshFailure(403, code).sessionExpired)
            assertFalse(refreshFailure(408, code).sessionExpired)
            assertFalse(refreshFailure(503, code).sessionExpired)
        }
        for (status in listOf(401, 403, 429, 503)) {
            assertFalse(refreshFailure(status, null).sessionExpired)
        }
        val incomplete = refreshFailure(200, null)
        assertFalse(incomplete.sessionExpired)
        assertTrue(incomplete.retryable)
        assertFalse(refreshFailure(403, "U0001").sessionExpired)
    }

    @Test fun refreshRequestTimeoutIsMarked() {
        assertTrue(refreshFailure(408, null).timedOut)
        assertFalse(refreshFailure(503, null).timedOut)
    }

    @Test fun closingWebViewDoesNotLoseRotatedCredentials() = runBlocking {
        var state = TokenSnapshot(0, "FAKE_OLD", "FAKE_REFRESH")
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val gate = RefreshGate({ state }, {
            started.complete(Unit)
            finish.await()
            AppResult.Success("FAKE_NEW" to "FAKE_ROTATED")
        }, { before, access, refresh ->
            state = TokenSnapshot(before.revision, access, refresh)
            true
        })
        val web = launch { gate.refresh("FAKE_OLD") }
        started.await()
        web.cancel()
        finish.complete(Unit)
        web.join()
        assertEquals("FAKE_ROTATED", state.refreshToken)
        assertEquals(AppResult.Success("FAKE_NEW"), gate.refresh("FAKE_OLD"))
    }

    @Test fun networkFailurePreservesDurableSession() = runBlocking {
        var writes = 0
        val gate = RefreshGate({ TokenSnapshot(0, "FAKE_OLD", "FAKE_REFRESH") }, {
            AppResult.Failure(AppError(AppErrorKind.NETWORK, retryable = true))
        }, { _, _, _ -> writes++; true })
        assertTrue(gate.refresh("FAKE_OLD") is AppResult.Failure)
        assertEquals(0, writes)
    }
}
