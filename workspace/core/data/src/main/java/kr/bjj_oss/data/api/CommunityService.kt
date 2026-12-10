package kr.bjj_oss.data.api

import kr.bjj_oss.data.model.dto.request.UpdateCommunityProfileRequest
import kr.bjj_oss.data.model.dto.response.CommunityProfileData
import kr.bjj_oss.data.model.dto.response.CommunityProfileResponse
import kr.bjj_oss.data.utils.NetworkConfig
import com.squareup.moshi.JsonClass
import kr.bjj_oss.data.model.dto.response.ApiResponse
import retrofit2.http.Query
import retrofit2.http.Body
import kr.bjj_oss.data.model.dto.response.PublicProfileResponse
import retrofit2.http.DELETE
import retrofit2.http.Path
import retrofit2.http.GET
import retrofit2.http.POST

interface CommunityService {

    @GET("api/competitions/autocomplete")
    suspend fun searchCompetitions(@Query("keyword") keyword: String): CompetitionSuggestionsResponse

    @GET("api/community/profile/{id}")
    suspend fun publicProfile(@Path("id") id: Int): PublicProfileResponse

    @POST("api/reports")
    suspend fun reportMember(@Body report: MemberReportRequest): MemberActionResponse

    @POST("api/user/block/{id}")
    suspend fun blockMember(@Path("id") id: Int): MemberActionResponse

    @DELETE("api/user/block/{id}")
    suspend fun unblockMember(@Path("id") id: Int): MemberActionResponse

    // 내 커뮤니티 프로필 조회
    @GET(NetworkConfig.CommunityProfileController.COMMUNITY_PROFILE)
    suspend fun reqCommunityProfile(): CommunityProfileResponse

    // 내 커뮤니티 프로필 수정
    @POST(NetworkConfig.CommunityProfileController.COMMUNITY_PROFILE)
    suspend fun modifyCommunityProfile(
        @Body body: UpdateCommunityProfileRequest
    ): CommunityProfileResponse

}

@JsonClass(generateAdapter = true)
data class CompetitionSuggestionsResponse(
    override val success: Boolean?, override val code: String?, override val message: String?,
    override val data: List<CompetitionSuggestionDto>?,
) : ApiResponse<List<CompetitionSuggestionDto>>

@JsonClass(generateAdapter = true)
data class CompetitionSuggestionDto(val competitionId: Int, val name: String, val year: Int? = null)

@JsonClass(generateAdapter = true)
data class MemberReportRequest(val targetId: Int, val reason: String, val detail: String?, val reportType: String = "USER")

@JsonClass(generateAdapter = true)
data class MemberActionResponse(
    override val success: Boolean?, override val code: String?, override val message: String?,
    override val data: Boolean? = null,
) : ApiResponse<Boolean>
