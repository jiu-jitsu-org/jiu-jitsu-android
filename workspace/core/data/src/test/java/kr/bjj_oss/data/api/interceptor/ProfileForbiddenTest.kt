package kr.bjj_oss.data.api.interceptor

import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileForbiddenTest {
    @Test fun onlyForbiddenProfileReadsExpireTheSession() {
        val profile = Request.Builder().url("https://example.test/api/user/profile").build()
        assertTrue(isForbiddenProfileRead(profile, 403))
        assertFalse(isForbiddenProfileRead(profile, 401))
        assertFalse(isForbiddenProfileRead(profile.newBuilder().put("{}".toRequestBody()).build(), 403))
        assertFalse(isForbiddenProfileRead(profile.newBuilder().url("https://example.test/api/user/profile/image").build(), 403))
    }
}
