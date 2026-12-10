package kr.bjj_oss

import kr.bjj_oss.push.noticeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 앱이 정하는 사전 값이 iOS(develop c85aeba)와 같은지 본다. */
class AnalyticsValuesTest {
    @Test fun noticeTypesAreLowercaseServerValuesFromTheDictionary() {
        assertEquals("new_comments", noticeType("NEW_COMMENTS"))
        assertEquals("balance_result", noticeType("BALANCE_RESULT"))
        assertEquals("competition_early_bird_deadline", noticeType("competition_early_bird_deadline"))
        assertNull(noticeType("NEW_FEATURE"))
        assertNull(noticeType(null))
    }

    @Test fun profileViewEntryMapsTheScreenBelow() {
        assertEquals("home_feed", profileViewEntry("home_feed"))
        assertEquals("my_activity", profileViewEntry("my_activity"))
        assertEquals("search", profileViewEntry("community_search"))
        assertEquals("notification", profileViewEntry("notification_inbox"))
        assertEquals("blocked_list", profileViewEntry("blocked_users"))
        assertNull(profileViewEntry("user_profile"))
        assertNull(profileViewEntry(null))
    }

    @Test fun webBeltUpdateSetsOnlyKnownBeltAndStripes() {
        assertEquals("blue" to "2", webBeltProperties("blue", 2))
        assertEquals("black" to "0", webBeltProperties("BLACK", 0))
        assertNull(webBeltProperties("green", 1))
        assertNull(webBeltProperties("blue", 5))
        assertNull(webBeltProperties("blue", null))
    }
}
