package kr.bjj_oss.data.analytics

import kr.bjj_oss.data.api.common.ApiError
import kr.bjj_oss.data.api.common.toAppError
import kr.bjj_oss.data.repository.beltChange
import kr.bjj_oss.data.repository.beltValue
import kr.bjj_oss.data.repository.errorShownParameters
import kr.bjj_oss.data.repository.stripeCount
import kr.bjj_oss.model.AccountSuspension
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.model.BELT_STRIPE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test fun transportTimeoutsAreMarked() {
        assertTrue(ApiError.Network(java.net.SocketTimeoutException()).toAppError().timedOut)
        assertTrue(ApiError.Network(java.io.InterruptedIOException("timeout")).toAppError().timedOut)
        assertFalse(ApiError.Network(java.net.UnknownHostException()).toAppError().timedOut)
    }

    @Test fun beltChangeFollowsPromotionRules() {
        assertEquals("first_set", beltChange(null, null, BELT_RANK.WHITE(), BELT_STRIPE.STRIPE_0()))
        assertEquals("promotion", beltChange(BELT_RANK.WHITE(), BELT_STRIPE.STRIPE_4(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_0()))
        assertEquals("stripe_up", beltChange(BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_1(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_2()))
        assertEquals("stripe_up", beltChange(BELT_RANK.BLUE(), null, BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_1()))
        assertEquals("correction", beltChange(BELT_RANK.PURPLE(), BELT_STRIPE.STRIPE_0(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_4()))
        assertEquals("correction", beltChange(BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_2(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_1()))
        assertEquals("correction", beltChange(BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_2(), BELT_RANK.BLUE(), BELT_STRIPE.STRIPE_2()))
    }

    @Test fun beltValuesMatchUserProperties() {
        assertEquals("brown", beltValue(BELT_RANK.BROWN()))
        assertNull(beltValue(null))
        assertEquals(0, stripeCount(null))
        assertEquals(3, stripeCount(BELT_STRIPE.STRIPE_3()))
    }
}
