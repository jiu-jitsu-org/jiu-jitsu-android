package kr.bjj_oss.data.repository

import kr.bjj_oss.model.AccountSuspension
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.model.BeltChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** iOS AnalyticsEvent(develop c85aeba)와 같은 사전 값을 내는지 본다. */
class AnalyticsEventsTest {
    @Test fun networkFailuresSplitTimeoutFromNetwork() {
        assertEquals(mapOf("error_type" to "network"), errorShownParameters(AppError(AppErrorKind.NETWORK)))
        assertEquals(mapOf("error_type" to "timeout"), errorShownParameters(AppError(AppErrorKind.NETWORK, timedOut = true)))
    }

    @Test fun httpFailuresUseStatusTypeAndServerCodeFirst() {
        assertEquals(mapOf("error_type" to "not_found", "error_code" to "404"),
            errorShownParameters(AppError(AppErrorKind.HTTP, httpCode = 404)))
        assertEquals(mapOf("error_type" to "forbidden", "error_code" to "U0001"),
            errorShownParameters(AppError(AppErrorKind.HTTP, httpCode = 403, serverCode = "U0001")))
        assertEquals(mapOf("error_type" to "forbidden", "error_code" to "U0017"),
            errorShownParameters(AppError(AppErrorKind.HTTP, httpCode = 400, serverCode = "U0017", accountSuspension = AccountSuspension(null))))
        assertEquals(mapOf("error_type" to "server", "error_code" to "R0003"),
            errorShownParameters(AppError(AppErrorKind.HTTP, httpCode = 409, serverCode = "R0003")))
        // 앱이 아는 코드는 403 · 404여도 server(iOS apiError). 모르는 코드만 HTTP 상태로 가른다.
        assertEquals(mapOf("error_type" to "server", "error_code" to "A0011"),
            errorShownParameters(AppError(AppErrorKind.HTTP, httpCode = 403, serverCode = "A0011")))
        assertEquals(mapOf("error_type" to "server", "error_code" to "U0011"),
            errorShownParameters(AppError(AppErrorKind.HTTP, httpCode = 404, serverCode = "U0011")))
        assertEquals(mapOf("error_type" to "server", "error_code" to "C0001"),
            errorShownParameters(AppError(AppErrorKind.SERVER, serverCode = "C0001")))
    }

    @Test fun unknownFailuresCarryNoCodeAndOverridesKeepTheCode() {
        assertEquals(mapOf("error_type" to "unknown"), errorShownParameters(AppError(AppErrorKind.SERIALIZATION)))
        assertEquals(mapOf("error_type" to "upload", "error_code" to "500"),
            errorShownParameters(AppError(AppErrorKind.HTTP, httpCode = 500), type = "upload"))
        assertEquals(mapOf("error_type" to "validation", "field" to "nickname"),
            errorShownParameters(AppError(AppErrorKind.UNKNOWN), type = "validation", field = "nickname"))
    }

    @Test fun httpTimeoutKeepsServerType() {
        // 408은 timedOut이지만 error_shown 종류는 지금처럼 server(iOS와 같음).
        assertEquals(mapOf("error_type" to "server", "error_code" to "408"),
            errorShownParameters(AppError(AppErrorKind.HTTP, httpCode = 408, timedOut = true)))
    }

    @Test fun beltChangeValuesMatchDictionary() {
        assertEquals("first_set", beltChangeValue(BeltChange.FIRST_SET))
        assertEquals("promotion", beltChangeValue(BeltChange.PROMOTION))
        assertEquals("stripe_up", beltChangeValue(BeltChange.STRIPE_UP))
        assertEquals("correction", beltChangeValue(BeltChange.CORRECTION))
    }

    @Test fun beltValuesMatchUserProperties() {
        assertEquals("brown", beltValue(BELT_RANK.BROWN()))
        assertNull(beltValue(null))
    }
}
