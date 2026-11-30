package kr.bjj_oss.data.model.dto.response

import com.squareup.moshi.JsonClass
import kr.bjj_oss.model.*

@JsonClass(generateAdapter = true)
data class PublicProfileResponse(
    override val success: Boolean?, override val code: String?, override val message: String?,
    override val data: PublicProfileData?,
) : ApiResponse<PublicProfileData>

@JsonClass(generateAdapter = true)
data class PublicProfileData(
    val userId: Int, val nickname: String,
    val profileImage: CommunityProfileImage? = null, val academyName: String? = null,
    val beltRank: String? = null, val beltStripe: String? = null,
    val isOwner: Boolean? = null, val isBlocked: Boolean? = null, val backgroundPattern: String? = null,
    val favoritePosition: String? = null, val favoriteTechnique: String? = null, val favoriteSubmission: String? = null,
    val competitions: List<CompetitionGroupDto>? = null,
)

internal fun PublicProfileData.toProfile(): PublicProfile {
    val entries = competitions.orEmpty().filterNot { it.competitionName.isNullOrBlank() }.flatMap { it.toEntries() }
    val info = CommunityProfileInfo(
        nickname = nickname, profileImageUrl = profileImage?.imageUrl, academyName = academyName.orEmpty().trim(),
        beltRank = beltRank.toBeltRank(), beltStripe = beltStripe.toBeltStripe(), isOwner = isOwner == true,
        favoritePosition = favoritePosition.toPosition(), favoriteTechnique = favoriteTechnique.toTechnique(),
        favoriteSubmission = favoriteSubmission.toSubmission(), competitions = entries,
        medalCount = MedalCount(entries.count { it.competitionRank is COMPETITION_RANK.GOLD },
            entries.count { it.competitionRank is COMPETITION_RANK.SILVER },
            entries.count { it.competitionRank is COMPETITION_RANK.BRONZE }),
    )
    return PublicProfile(userId, info, isBlocked, backgroundPattern)
}
