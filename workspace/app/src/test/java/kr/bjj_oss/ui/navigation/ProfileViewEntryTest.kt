package kr.bjj_oss.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 프로필을 연 웹 화면 → profile_view from 사전 값(iOS profileViewEntry). */
class ProfileViewEntryTest {
    @Test fun profileViewEntryMapsTheOpeningScreen() {
        assertEquals("home_feed", profileViewEntry("home_feed"))
        assertEquals("my_activity", profileViewEntry("my_activity"))
        assertEquals("search", profileViewEntry("community_search"))
        assertEquals("notification", profileViewEntry("notification_inbox"))
        assertEquals("blocked_list", profileViewEntry("blocked_users"))
        assertNull(profileViewEntry("user_profile"))
        assertNull(profileViewEntry(null))
    }
}
