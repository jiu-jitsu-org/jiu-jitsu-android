package kr.bjj_oss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** AppAnalytics가 정하는 사용자 속성 값이 iOS(develop c85aeba)와 같은지 본다. */
class AppAnalyticsTest {
    @Test fun webBeltUpdateSetsOnlyKnownBeltAndStripes() {
        assertEquals("blue" to "2", webBeltProperties("blue", 2))
        assertEquals("black" to "0", webBeltProperties("BLACK", 0))
        assertNull(webBeltProperties("green", 1))
        assertNull(webBeltProperties("blue", 5))
        assertNull(webBeltProperties("blue", null))
    }
}
