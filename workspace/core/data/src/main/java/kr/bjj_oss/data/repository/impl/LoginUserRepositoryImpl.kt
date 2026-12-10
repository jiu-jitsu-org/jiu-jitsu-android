package kr.bjj_oss.data.repository.impl

import kr.bjj_oss.data.api.LoginService
import kr.bjj_oss.data.api.common.mapEnvelope
import kr.bjj_oss.data.api.common.safeApiCall
import kr.bjj_oss.data.model.dto.request.SnsLoginRequest
import kr.bjj_oss.data.model.dto.response.toInfo
import kr.bjj_oss.data.repository.SnsLoginRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.data.repository.SnsLoginRepository.Outcome
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.SessionUpdate
import kotlin.coroutines.cancellation.CancellationException
import javax.inject.Inject

internal class LoginUserRepositoryImpl @Inject constructor(
    private val loginService: LoginService,
    private val session: SessionRepository,
) : SnsLoginRepository {

    override suspend fun login(
        snsProvider: String,
        token: String
    ): AppResult<Outcome> {
        if (token.isBlank()) return invalidCredentials()
        val result = safeApiCall {
            loginService.reqSnsLogin(
                SnsLoginRequest(
                    snsProvider = snsProvider,
                    accessToken = token,
                )
            )
        }.mapEnvelope(requireSuccessCode = false) { it.toInfo() }
        val info = when (result) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }
        if (info.isNewUser) {
            if (info.tempToken.isBlank()) return invalidCredentials()
            session.setTransientAccessToken(info.tempToken)
            return AppResult.Success(Outcome.SignupRequired)
        }

        if (info.accessToken.isBlank() || info.refreshToken.isBlank()) return invalidCredentials()
        val user = info.userInfo
        return try {
            session.updateSession(
                SessionUpdate(
                    accessToken = info.accessToken,
                    refreshToken = info.refreshToken,
                    nickname = user?.nickname,
                    profileImageUrl = user?.profileImageUrl,
                    userId = user?.userId,
                    analyticsId = user?.analyticsId,
                    accountType = user?.accountType,
                    provider = snsProvider,
                ),
            )
            AppResult.Success(Outcome.SignedIn(restored = info.deactivatedWithinGrace))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            AppResult.Failure(AppError(AppErrorKind.UNKNOWN, retryable = true))
        }
    }

    private fun invalidCredentials() =
        AppResult.Failure(AppError(AppErrorKind.SERIALIZATION, retryable = true))
}
