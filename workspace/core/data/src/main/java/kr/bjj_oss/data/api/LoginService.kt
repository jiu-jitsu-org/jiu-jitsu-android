package kr.bjj_oss.data.api

import kr.bjj_oss.data.model.dto.request.SnsLoginRequest
import kr.bjj_oss.data.model.dto.response.SnsLoginResponse
import kr.bjj_oss.data.utils.NetworkConfig
import kr.bjj_oss.data.model.dto.request.SignupRequest
import kr.bjj_oss.data.model.dto.response.BooleanResponse
import retrofit2.http.Body
import retrofit2.http.POST

interface LoginService {

    @POST(NetworkConfig.Authentication.SNS_LOGIN)
    suspend fun reqSnsLogin(
        @Body snsLoginRequest: SnsLoginRequest
    ): SnsLoginResponse
    // SIGN UP
    @POST(NetworkConfig.User.USER)
    suspend fun signupUser(
        @retrofit2.http.Header("Authorization") authorization: String,
        @Body signupRequest: SignupRequest
    ): SnsLoginResponse

    @retrofit2.http.GET(NetworkConfig.User.CHECK_NICKNAME)
    suspend fun checkSignupNickname(
        @retrofit2.http.Header("Authorization") authorization: String,
        @retrofit2.http.Query("nickname") nickname: String,
    ): BooleanResponse
}
