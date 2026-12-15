package kr.bjj_oss.login

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialSessionCleanerTest {
    @Test
    fun kakaoLogoutStillRunsWhenGoogleFailsAndNeitherFailureEscapes() = runBlocking {
        var kakaoAttempted = false
        clearSocialSessions(
            clearGoogle = { error("Provider unavailable") },
            logoutKakao = {
                kakaoAttempted = true
                error("SDK unavailable")
            },
        )
        assertTrue(kakaoAttempted)
    }
}
