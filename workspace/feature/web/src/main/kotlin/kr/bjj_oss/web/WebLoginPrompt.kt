package kr.bjj_oss.web

import androidx.annotation.StringRes

/**
 * 로그인 안내 알럿 제목. 무엇을 하려다 막혔는지 알려 로그인할 이유를 분명히 한다(iOS #392).
 * 본문 · 버튼은 이유와 관계없이 같다. 만료 · MY 탭 · 이유 없음 · 모르는 값은 기본 문구.
 */
@StringRes
internal fun loginPromptTitle(reason: String?): Int = when (reason) {
    "like" -> R.string.web_login_title_like
    "save" -> R.string.web_login_title_save
    "write" -> R.string.web_login_title_write
    "comment" -> R.string.web_login_title_comment
    "reply" -> R.string.web_login_title_reply
    "vote" -> R.string.web_login_title_vote
    "interest" -> R.string.web_login_title_interest
    "alert" -> R.string.web_login_title_alert
    "interest_filter" -> R.string.web_login_title_interest_filter
    "info_report" -> R.string.web_login_title_info_report
    "record" -> R.string.web_login_title_record
    "report" -> R.string.web_login_title_report
    "block" -> R.string.web_login_title_block
    "profile" -> R.string.web_login_title_profile
    else -> R.string.web_login_title_default
}
