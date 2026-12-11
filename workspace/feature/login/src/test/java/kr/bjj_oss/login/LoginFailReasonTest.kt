package kr.bjj_oss.login

import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** login_fail reason은 iOS loginFailReason과 같은 사전 값을 쓴다. */
class LoginFailReasonTest {
    @Test fun withdrawnAccountsAreAccountProblems() {
        assertEquals("account_problem", serverLoginFailReason(AppError(AppErrorKind.HTTP, httpCode = 400, serverCode = "U0004")))
        assertEquals("account_problem", serverLoginFailReason(AppError(AppErrorKind.HTTP, httpCode = 400, serverCode = "U0005")))
    }

    @Test fun otherServerStageFailuresAreServerErrors() {
        assertEquals("server_error", serverLoginFailReason(AppError(AppErrorKind.NETWORK)))
        assertEquals("server_error", serverLoginFailReason(AppError(AppErrorKind.HTTP, httpCode = 500)))
    }

    @Test fun unknownSnsFailuresAreSnsErrors() {
        assertEquals("sns_error", kakaoFailure(IllegalStateException()).analyticsReason)
        assertEquals("sns_error", kakaoFailure(null).analyticsReason)
    }
}
