package kr.bjj_oss.data.model.dto.response

import kr.bjj_oss.model.AppVersionInfo
import kr.bjj_oss.model.BootStrapInfo
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class BootStrapResponse(
    override val success: Boolean?,
    override val code: String?,
    override val message: String?,
    override val data: BootStrapResponseData?,
) : ApiResponse<BootStrapResponseData>

@JsonClass(generateAdapter = true)
data class BootStrapResponseData(
    val appVersionInfo: AppVersionInfoResponse,
)

/** Wire representation kept separate so backend JSON changes do not redefine the app model. */
@JsonClass(generateAdapter = true)
data class AppVersionInfoResponse(
    val minVersion: String,
    val nowVersion: String,
    val needForceUpdate: Boolean = false,
)

internal fun BootStrapResponseData.toInfo(): BootStrapInfo =
    BootStrapInfo(
        appVersionInfo = AppVersionInfo(
            minVersion = appVersionInfo.minVersion,
            nowVersion = appVersionInfo.nowVersion,
            needForceUpdate = appVersionInfo.needForceUpdate,
        ),
    )
