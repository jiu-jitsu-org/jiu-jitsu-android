package kr.bjj_oss.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 알림을 열어 든 기록(push_open notice_type)의 사전 값이 iOS(develop c85aeba)와 같은지 본다. */
class PushNoticeTypeTest {
    @Test fun noticeTypesAreLowercaseServerValuesFromTheDictionary() {
        assertEquals("new_comments", noticeType("NEW_COMMENTS"))
        assertEquals("balance_result", noticeType("BALANCE_RESULT"))
        assertEquals("competition_early_bird_deadline", noticeType("competition_early_bird_deadline"))
        assertNull(noticeType("NEW_FEATURE"))
        assertNull(noticeType(null))
    }
}
