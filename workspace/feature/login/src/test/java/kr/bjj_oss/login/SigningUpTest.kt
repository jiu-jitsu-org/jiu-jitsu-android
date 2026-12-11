package kr.bjj_oss.login

import kr.bjj_oss.login.model.SnsLoginSucceedType
import kr.bjj_oss.ui.state.UiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 로그인 화면에서 받은 링크 · 푸시를 보류할지(가입 중) 게스트로 열지 가르는 기준(#26, iOS isSigningUp). */
class SigningUpTest {
    @Test fun idleOrFailedLoginOpensAsGuest() {
        assertFalse(signingUp(false, UiState.Idle))
        assertFalse(signingUp(false, UiState.Error(message = "", retryable = true)))
    }

    @Test fun serverLoginOrSignupSheetHoldsTheLink() {
        assertTrue(signingUp(false, UiState.Loading))
        assertTrue(signingUp(false, UiState.Success(SnsLoginSucceedType.SIGN_IN)))
        assertTrue(signingUp(true, UiState.Idle))
    }
}
