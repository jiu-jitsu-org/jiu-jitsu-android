package kr.bjj_oss.ui.state

import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.ui.R
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthFailureNoticeTest {
    @Test fun onlyWithdrawalCodesExposeBackendText() {
        val error = AppError(AppErrorKind.HTTP, message = "server text", httpCode = 400)
        for (code in listOf("U0004", "U0005")) {
            assertEquals(AuthFailureNotice(serverMessage = "server text", code = code),
                error.copy(serverCode = code).authFailureNotice())
            assertEquals(AuthFailureNotice(code = code),
                error.copy(message = " ", serverCode = code).authFailureNotice())
        }
        assertEquals(AuthFailureNotice(code = "400"), error.authFailureNotice())
        assertEquals(AuthFailureNotice(code = "A0011"), error.copy(serverCode = "A0011").authFailureNotice())
        assertEquals(AuthFailureNotice(R.string.auth_verification_failed, code = "A0010"),
            error.copy(serverCode = "A0010").authFailureNotice())
        assertEquals(AuthFailureNotice(R.string.auth_suspended, code = "U0017"),
            error.copy(serverCode = "U0017").authFailureNotice())
    }

    @Test fun transportFailuresUseTypedTimeoutAndPreserveHttpStatus() {
        val offline = AppError(AppErrorKind.NETWORK, message = "timeout")
        assertEquals(AuthFailureNotice(R.string.auth_network), offline.authFailureNotice())
        assertEquals(AuthFailureNotice(R.string.auth_timeout), offline.copy(timedOut = true).authFailureNotice())
        assertEquals(AuthFailureNotice(R.string.auth_timeout, code = "408"),
            AppError(AppErrorKind.HTTP, httpCode = 408, timedOut = true).authFailureNotice())
    }
}
