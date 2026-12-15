package kr.bjj_oss.web

import org.junit.Assert.assertEquals
import org.junit.Test

class LoginPromptTitleTest {
    @Test
    fun mapsEachActionToItsTitle() {
        val titles = mapOf(
            "like" to R.string.web_login_prompt_title_like,
            "save" to R.string.web_login_prompt_title_save,
            "write" to R.string.web_login_prompt_title_write,
            "comment" to R.string.web_login_prompt_title_comment,
            "reply" to R.string.web_login_prompt_title_reply,
            "vote" to R.string.web_login_prompt_title_vote,
            "interest" to R.string.web_login_prompt_title_interest,
            "interest_filter" to R.string.web_login_prompt_title_interest_filter,
            "alert" to R.string.web_login_prompt_title_alert,
            "info_report" to R.string.web_login_prompt_title_info_report,
            "record" to R.string.web_login_prompt_title_record,
            "report" to R.string.web_login_prompt_title_report,
            "block" to R.string.web_login_prompt_title_block,
            "profile" to R.string.web_login_prompt_title_profile,
        )
        for ((reason, title) in titles) {
            assertEquals(reason, title, loginPromptTitleRes(reason))
        }
    }

    @Test
    fun usesDefaultTitleForMissingOrUnmappedReasons() {
        for (reason in listOf(null, "", "session_expired", "my_tab", "unknown")) {
            assertEquals(reason, R.string.web_login_prompt_title_default, loginPromptTitleRes(reason))
        }
    }
}
