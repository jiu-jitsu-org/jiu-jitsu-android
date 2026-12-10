package kr.bjj_oss.data.repository.impl

import kr.bjj_oss.data.api.UserService
import kr.bjj_oss.data.api.common.mapEnvelope
import kr.bjj_oss.data.api.common.safeApiCall
import kr.bjj_oss.data.model.dto.request.SignupRequest
import kr.bjj_oss.data.model.dto.request.UpdateProfileRequest
import kr.bjj_oss.data.model.dto.response.toInfo
import kr.bjj_oss.data.repository.UserRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.LoginInfo
import kr.bjj_oss.model.UserProfileInfo
import kr.bjj_oss.data.repository.ProfileChanges
import kr.bjj_oss.model.ProfileChange
import javax.inject.Inject

internal class UserRepositoryImpl @Inject constructor(
    private val userService: UserService,
    private val loginService: kr.bjj_oss.data.api.LoginService,
    private val session: kr.bjj_oss.data.session.SessionLocalDataSource,
    private val changes: ProfileChanges,
    private val accounts: kr.bjj_oss.data.repository.SessionRepository,
): UserRepository {

    override suspend fun refreshCachedProfile() {
        val revision = session.revision.value
        val result = getUserProfileInfo()
        if (result is AppResult.Success) {
            session.updateCachedProfile(result.data.nickname, result.data.profileImageUrl, revision)
        }
    }

    override suspend fun getUserProfileInfo(): AppResult<UserProfileInfo> {
        val revision = session.revision.value
        return safeApiCall { userService.reqUserProfile() }.mapEnvelope { it.toInfo() }.also {
            if (it is AppResult.Success) accounts.applyProfileAnalytics(revision, it.data)
        }
    }

    override suspend fun updateUserProfileInfo(
        nickname: String,
        profileImageUrl: String,
    ): AppResult<UserProfileInfo> =
        safeApiCall {
            userService.updateUserProfile(
                UpdateProfileRequest(
                    nickname = nickname,
                    profileImageUrl = profileImageUrl,
                )
            )
        }.mapEnvelope { response -> response.toInfo() }

    override suspend fun updateNickname(nickname: String): AppResult<UserProfileInfo> =
        safeApiCall { userService.updateNickname(nickname) }.mapEnvelope { it.toInfo() }.also {
            if (it is AppResult.Success) changes.publish(ProfileChange.Updated)
        }

    override suspend fun signupUser(
        nickname: String,
        isMarketingAgreed: Boolean
    ): AppResult<LoginInfo> {
        val token = session.signupToken ?: return expiredSignup()
        return safeApiCall {
            loginService.signupUser(
                "Bearer $token",
                SignupRequest(
                    nickname = nickname,
                    isMarketingAgreed = isMarketingAgreed,
                )
            )
        }.mapEnvelope { response -> response.toInfo() }

    }

    override suspend fun checkSignupNickname(nickname: String): AppResult<Boolean> {
        val token = session.signupToken ?: return expiredSignup()
        return safeApiCall { loginService.checkSignupNickname("Bearer $token", nickname) }
            .mapEnvelope { it }
    }

    private fun expiredSignup() = AppResult.Failure(
        kr.bjj_oss.model.AppError(kr.bjj_oss.model.AppErrorKind.SERVER, serverCode = "A0003")
    )

    override suspend fun checkNickname(nickname: String): AppResult<Boolean> =
        safeApiCall { userService.checkNickname(nickname) }.mapEnvelope { it }
}
