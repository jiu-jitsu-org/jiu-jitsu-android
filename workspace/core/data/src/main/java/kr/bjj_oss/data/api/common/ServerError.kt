package kr.bjj_oss.data.api.common

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ServerError(val error: String? = null, val code: String? = null, val message: String? = null, val data: Any? = null)
