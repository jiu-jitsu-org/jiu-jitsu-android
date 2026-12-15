package kr.bjj_oss.nickname

import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.nickname.model.NicknameRejection
import kr.bjj_oss.nickname.model.nicknameRejection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NicknameRejectionTest {
    private val error = AppError(AppErrorKind.HTTP, message = "이미 사용", httpCode = 400)

    @Test
    fun mapsEachRejectionToItsOwnReason() {
        assertEquals(NicknameRejection.Forbidden, error.copy(serverCode = "C0016").nicknameRejection())
        assertEquals(NicknameRejection.InvalidFormat, error.copy(serverCode = "R0004").nicknameRejection())
        assertEquals(NicknameRejection.Duplicate, error.copy(serverCode = "R0003").nicknameRejection())
    }

    @Test
    fun unrelatedFailuresStayRetryableEvenWithDuplicateWording() {
        assertNull(error.nicknameRejection())
        assertNull(error.copy(serverCode = "UNKNOWN").nicknameRejection())
        assertNull(error.copy(httpCode = 409).nicknameRejection())
        assertNull(error.copy(httpCode = 500, serverCode = "R0003").nicknameRejection())
    }
}
