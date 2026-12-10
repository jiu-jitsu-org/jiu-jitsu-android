package kr.bjj_oss.data.api.interceptor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileForbiddenTest {
    @Test fun expiredProfileUsesTheSameRefreshPolicyAsOtherRequests() {
        assertTrue(isAccessTokenRejected(401) { error("No body required") })
        assertTrue(isAccessTokenRejected(403) { "A0003" })
        assertFalse(isAccessTokenRejected(403) { "U0001" })
        assertFalse(isAccessTokenRejected(403) { "A0002" })
        assertFalse(isAccessTokenRejected(403) { null })
        assertFalse(isAccessTokenRejected(403) { throw java.io.IOException() })
        assertFalse(isAccessTokenRejected(500) { "A0003" })
    }
}
