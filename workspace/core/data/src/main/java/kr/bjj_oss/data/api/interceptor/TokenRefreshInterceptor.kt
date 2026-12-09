package kr.bjj_oss.data.api.interceptor

import kr.bjj_oss.data.session.TokenRefreshCoordinator
import kr.bjj_oss.data.session.SessionRequestRevision
import kr.bjj_oss.model.AppResult
import com.squareup.moshi.Moshi
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response

/** Preserves the REST A0003/one-retry contract while sharing rotation with all WebViews. */
class TokenRefreshInterceptor(
    private val coordinator: TokenRefreshCoordinator,
    moshi: Moshi,
) : Interceptor {
    private val errorAdapter = moshi.adapter(TokenErrorResponse::class.java)
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val revision = request.tag(SessionRequestRevision::class.java)?.value ?: coordinator.revision
        val response = chain.proceed(request)
        // 프로필도 같은 규칙을 따른다. 권한 거절이나 프록시의 403은 세션 만료 근거가 아니다.
        val token = request.header("Authorization")?.takeIf { it.startsWith("Bearer ") }
            ?.removePrefix("Bearer ")?.takeIf { it.isNotBlank() } ?: return response
        val rejected = isAccessTokenRejected(response.code) {
            errorAdapter.fromJson(response.peekBody(1024L * 1024L).string())?.code
        }
        if (!rejected) return response
        val result = runBlocking { coordinator.refresh(token, revision) }
        if (result !is AppResult.Success) return response
        response.close()
        // Calling proceed here continues down the chain; it cannot re-enter this interceptor.
        val retry = request.newBuilder().header("Authorization", "Bearer ${result.data}").build()
        return chain.proceed(retry)
    }
    private data class TokenErrorResponse(val code: String?)
}

internal fun isAccessTokenRejected(status: Int, readCode: () -> String?): Boolean =
    status == 401 || (status == 403 && runCatching(readCode).getOrNull() == "A0003")
