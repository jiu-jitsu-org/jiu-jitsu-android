package kr.bjj_oss.data.model.dto.request

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class UpdateNoticeSettingRequest(
    val securityEnabled: Boolean,
    val serviceEnabled: Boolean,
    val communityEnabled: Boolean,
    val marketingEnabled: Boolean,
    val competitionEnabled: Boolean? = null,
    /** null이면 키를 빼서 서버 값을 그대로 둔다. */
    val balanceResultEnabled: Boolean? = null,
)
