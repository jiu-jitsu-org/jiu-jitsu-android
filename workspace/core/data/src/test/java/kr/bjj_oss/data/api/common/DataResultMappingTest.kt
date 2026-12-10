package kr.bjj_oss.data.api.common

import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 시간 초과(timedOut)는 core:data가 한 곳에서 정한다 — 위 계층은 HTTP 코드를 따로 보지 않는다. */
class DataResultMappingTest {
    @Test fun transportTimeoutsAreMarked() {
        assertTrue(ApiError.Network(SocketTimeoutException()).toAppError().timedOut)
        assertTrue(ApiError.Network(InterruptedIOException("timeout")).toAppError().timedOut)
        assertFalse(ApiError.Network(UnknownHostException()).toAppError().timedOut)
    }

    @Test fun httpRequestTimeoutIsMarked() {
        assertTrue(ApiError.Http(408, "Request Timeout", null).toAppError().timedOut)
        assertFalse(ApiError.Http(504, "Gateway Timeout", null).toAppError().timedOut)
    }
}
