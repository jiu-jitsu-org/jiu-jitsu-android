package kr.bjj_oss.model

data class NoticeUnreadCountInfo(
    val cnt: Int?
)

data class NoticeSettingInfo(
    val securityEnabled: Boolean,
    val serviceEnabled: Boolean,
    val communityEnabled: Boolean,
    val marketingEnabled: Boolean,
    val competitionEnabled: Boolean = false,
    /** 밸런스 게임 결과 알림. 커뮤니티 활동 알림과 따로 켜고 끈다(서버 기본 켜짐). */
    val balanceResultEnabled: Boolean = true,
)