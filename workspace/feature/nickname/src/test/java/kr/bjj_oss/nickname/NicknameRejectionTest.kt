package kr.bjj_oss.nickname

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NicknameRejectionTest {
    @Test
    fun serverRejectionCodesMapToTheirGuidance() {
        assertEquals(NicknameRejection.Duplicate, nicknameRejection("R0003"))
        assertEquals(NicknameRejection.Invalid, nicknameRejection("R0004"))
        assertEquals(NicknameRejection.Forbidden, nicknameRejection("C0016"))
    }

    @Test
    fun forbiddenWordIsNotReportedAsDuplicate() {
        assertEquals(R.string.nickname_title_forbidden_error, nicknameRejection("C0016")?.messageRes)
    }

    @Test
    fun otherOrMissingCodesAreNotRejections() {
        assertNull(nicknameRejection(null))
        assertNull(nicknameRejection("A0003"))
        assertNull(nicknameRejection("U0017"))
        assertNull(nicknameRejection("r0003"))
        assertNull(nicknameRejection(""))
    }
}
