package kr.bjj_oss.model

/** Read-only snapshot for a community author. Kept outside the signed-in member's cache. */
data class PublicProfile(
    val userId: Int,
    val profile: CommunityProfileInfo,
    val isBlocked: Boolean?,
    val backgroundPattern: String?,
)

sealed interface ProfileChange {
    data class CompetitionSaved(val id: Int) : ProfileChange
    data object Updated : ProfileChange
    data class BlockChanged(val userId: Int, val blocked: Boolean) : ProfileChange
}
