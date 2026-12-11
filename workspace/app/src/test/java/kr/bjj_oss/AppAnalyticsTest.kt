package kr.bjj_oss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AppAnalytics가 정하는 사용자 속성 값 · 기록 전 검사가 iOS(develop c85aeba)와 같은지 본다. */
class AppAnalyticsTest {
    @Test fun recordsKnownEventsWithAnyValidParameter() {
        // 웹이 이미 있는 이벤트에 더한 꼬리표도 기록한다(#62). 이름은 사전 하나로 거른다.
        assertTrue(isRecordable("share", mapOf("content_type" to "post", "content_id" to "3", "method" to "copy", "from" to "post_detail")))
        assertTrue(isRecordable("notification_read_all", emptyMap()))
        assertTrue(isRecordable("share", (1..24).associate { "k$it" to "v" }))
        assertTrue(isRecordable("share", mapOf("from" to "x".repeat(100))))
    }

    @Test fun dropsUnknownNamesAndInvalidParameters() {
        assertFalse(isRecordable("zz_test", emptyMap()))
        assertFalse(isRecordable("future_event", mapOf("from" to "home")))
        for (key in listOf("surface", "search_term", "user_id", "analytics_id", "firebase_x", "google_x", "ga_x", "1key", "bad-key", "k".repeat(41))) {
            assertFalse(key, isRecordable("share", mapOf(key to "v")))
        }
        assertFalse(isRecordable("share", (1..25).associate { "k$it" to "v" }))
        assertFalse(isRecordable("share", mapOf("from" to "x".repeat(101))))
    }

    @Test fun webBeltUpdateSetsOnlyKnownBeltAndStripes() {
        assertEquals("blue" to "2", webBeltProperties("blue", 2))
        assertEquals("black" to "0", webBeltProperties("BLACK", 0))
        assertNull(webBeltProperties("green", 1))
        assertNull(webBeltProperties("blue", 5))
        assertNull(webBeltProperties("blue", null))
    }
}
