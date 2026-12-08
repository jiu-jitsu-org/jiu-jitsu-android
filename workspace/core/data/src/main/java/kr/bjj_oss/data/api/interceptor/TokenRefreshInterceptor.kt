package kr.bjj_oss.data.api.interceptor

import kr.bjj_oss.data.session.TokenRefreshCoordinator
import kr.bjj_oss.data.session.SessionRequestRevision
import kr.bjj_oss.data.utils.NetworkConfig
import kr.bjj_oss.model.AppResult
import com.squareup.moshi.Moshi
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Request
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
        if (isForbiddenProfileRead(request, response.code)) {
            coordinator.rejectProfile(revision)
            return response
        }
        val expired = response.code == 401 || (response.code == 403 && runCatching {
            errorAdapter.fromJson(response.peekBody(1024L * 1024L).string())?.code == "A0003"
        }.getOrDefault(false))
        if (!expired) return response
        val token = request.header("Authorization")?.removePrefix("Bearer ")
        val result = runBlocking { coordinator.refresh(token, revision) }
        if (result !is AppResult.Success) return response
        response.close()
        // Calling proceed here continues down the chain; it cannot re-enter this interceptor.
        val retry = request.newBuilder().header("Authorization", "Bearer ${result.data}").build()
        return chain.proceed(retry).also {
            if (isForbiddenProfileRead(retry, it.code)) coordinator.rejectProfile(revision)
        }
    }
    private data class TokenErrorResponse(val code: String?)
}

internal fun isForbiddenProfileRead(request: Request, status: Int): Boolean =
    status == 403 && request.method == "GET" &&
        request.url.encodedPath == "/${NetworkConfig.UserController.USER_PROFILE}"
