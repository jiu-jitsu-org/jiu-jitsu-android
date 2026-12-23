package kr.bjj_oss.data.model.dto.response

import com.squareup.moshi.FromJson
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException

/** Older deployments can return snake_case. A missing required switch must fail the entire GET. */
internal class SettingsResponseAdapters {
    @FromJson fun notice(wire: NoticeFields) = FetchNoticeSettingData(
        securityEnabled = wire.securityEnabled ?: wire.security ?: missing("securityEnabled"),
        serviceEnabled = wire.serviceEnabled ?: wire.service ?: missing("serviceEnabled"),
        communityEnabled = wire.communityEnabled ?: wire.community ?: missing("communityEnabled"),
        marketingEnabled = wire.marketingEnabled ?: wire.marketing ?: missing("marketingEnabled"),
        competitionEnabled = wire.competitionEnabled ?: wire.competition,
        balanceResultEnabled = wire.balanceResultEnabled ?: wire.balanceResult,
        marketingAgreedAt = null,
    )

    @FromJson fun bootstrap(wire: BootstrapFields) = BootStrapResponseData(
        wire.appVersionInfo ?: wire.version ?: missing("appVersionInfo"),
    )

    @FromJson fun version(wire: VersionFields) = AppVersionInfoResponse(
        wire.minVersion ?: wire.minimum ?: missing("minVersion"),
        wire.nowVersion ?: wire.latest ?: missing("nowVersion"),
        wire.needForceUpdate ?: wire.force ?: false,
    )

    private fun missing(name: String): Nothing = throw JsonDataException("Missing required field $name")

    @JsonClass(generateAdapter = false)
    data class NoticeFields(
        val securityEnabled: Boolean?, @Json(name = "security_enabled") val security: Boolean?,
        val serviceEnabled: Boolean?, @Json(name = "service_enabled") val service: Boolean?,
        val communityEnabled: Boolean?, @Json(name = "community_enabled") val community: Boolean?,
        val marketingEnabled: Boolean?, @Json(name = "marketing_enabled") val marketing: Boolean?,
        val competitionEnabled: Boolean?, @Json(name = "competition_enabled") val competition: Boolean?,
        val balanceResultEnabled: Boolean?, @Json(name = "balance_result_enabled") val balanceResult: Boolean?,
    )
    @JsonClass(generateAdapter = false)
    data class BootstrapFields(
        val appVersionInfo: AppVersionInfoResponse?, @Json(name = "app_version_info") val version: AppVersionInfoResponse?,
    )
    @JsonClass(generateAdapter = false)
    data class VersionFields(
        val minVersion: String?, @Json(name = "min_version") val minimum: String?,
        val nowVersion: String?, @Json(name = "now_version") val latest: String?,
        val needForceUpdate: Boolean?, @Json(name = "need_force_update") val force: Boolean?,
    )
}
