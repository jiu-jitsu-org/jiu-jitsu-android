package kr.bjj_oss.data.repository.impl

import kr.bjj_oss.data.api.CommunityService
import kr.bjj_oss.data.api.MemberActionResponse
import kr.bjj_oss.data.api.MemberReportRequest
import kr.bjj_oss.data.api.common.*
import kr.bjj_oss.data.model.dto.DtoCommonCode
import kr.bjj_oss.data.model.dto.response.toProfile
import kr.bjj_oss.data.repository.ProfileChanges
import kr.bjj_oss.data.repository.PublicProfileRepository
import kr.bjj_oss.model.*

internal class PublicProfileRepositoryImpl(
    private val service: CommunityService,
    private val changes: ProfileChanges,
) : PublicProfileRepository {
    override suspend fun get(userId: Int) =
        safeApiCall { service.publicProfile(userId) }.mapEnvelope { it.toProfile() }

    override suspend fun report(userId: Int, reason: String, detail: String?) =
        safeApiCall { service.reportMember(MemberReportRequest(userId, reason, detail)).requireSuccess() }.toAppResult { Unit }

    override suspend fun setBlocked(userId: Int, blocked: Boolean): AppResult<Boolean> {
        val result = if (blocked) safeApiCall { service.blockMember(userId) }.mapEnvelope { it }
        else safeApiCall { service.unblockMember(userId).requireSuccess() }.toAppResult { false }
        if (result is AppResult.Success) changes.publish(ProfileChange.BlockChanged(userId, result.data))
        return result
    }

    private fun MemberActionResponse.requireSuccess() {
        if (success != true || code != DtoCommonCode.OK_CODE) throw ServerApiException(code, message)
    }
}
