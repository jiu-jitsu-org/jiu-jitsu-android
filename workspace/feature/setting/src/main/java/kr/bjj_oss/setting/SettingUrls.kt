package kr.bjj_oss.setting

import kotlinx.serialization.Serializable

@Serializable
enum class SettingDocument(val path: String) {
    Notices("/notices"), Terms("/policies/terms-of-service"),
    Privacy("/policies/privacy-policy"), Marketing("/policies/marketing-consent")
}

@Serializable data object AnalyticsDestination
@Serializable data object BlockedUsersDestination
@Serializable data object SettingsLoginDestination
@Serializable data class DocumentDestination(val document: SettingDocument)
