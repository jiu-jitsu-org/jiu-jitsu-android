package kr.bjj_oss.setting

import kotlinx.serialization.Serializable

@Serializable
enum class SettingDocument {
    Notices, Terms, Privacy, Marketing, CommunityGuidelines
}

@Serializable data object AnalyticsDestination
@Serializable data object BlockedUsersDestination
@Serializable data object SettingsLoginDestination
@Serializable data class DocumentDestination(val document: SettingDocument)
