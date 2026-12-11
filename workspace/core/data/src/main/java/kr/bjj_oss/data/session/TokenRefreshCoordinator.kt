package kr.bjj_oss.data.session

import kr.bjj_oss.data.BuildConfig
import kr.bjj_oss.data.api.common.HTTP_REQUEST_TIMEOUT
import kr.bjj_oss.data.model.dto.request.RefreshTokenRequest
import kr.bjj_oss.data.model.dto.response.SnsLoginResponse
import kr.bjj_oss.data.utils.NetworkConfig
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.AppResult
import com.squareup.moshi.Moshi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenRefreshCoordinator @Inject constructor(private val store: SessionLocalDataSource, moshi: Moshi) {
    // Credential-only client deliberately has no profiler, auth interceptor, retry or redirect.
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(8, TimeUnit.SECONDS).build()
    private val requestAdapter = moshi.adapter(RefreshTokenRequest::class.java)
    private val responseAdapter = moshi.adapter(SnsLoginResponse::class.java)
    private val url = BuildConfig.OSS_BASE_URL.toHttpUrl().newBuilder()
        .addPathSegments(NetworkConfig.Authentication.REFRESH).build()
    private val invalidSessions = Channel<Long>(Channel.UNLIMITED)

    internal val expirations = invalidSessions.receiveAsFlow()
    private val rotations = MutableSharedFlow<Long>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    internal val tokenRotations = rotations.asSharedFlow()
    private val jwtAdapter = moshi.adapter(Map::class.java)
    private val gate = RefreshGate(store::tokenSnapshot, ::fetch, { before, access, refresh ->
        store.updateTokensIfCurrent(before, access, refresh).also { updated ->
            if (updated) rotations.tryEmit(before.revision)
        }
    }, android.os.SystemClock::elapsedRealtime)

    val revision get() = store.revision.value
    suspend fun refresh(expiredAccessToken: String?, expectedRevision: Long = revision, webDelegated: Boolean = false): AppResult<String> {
        val result = gate.refresh(expiredAccessToken, expectedRevision, if (webDelegated) ::isUnexpired else null)
        if (result is AppResult.Failure && result.error.sessionExpired) {
            // 만료 이벤트는 요청 당시 계정만 가리킨다. 최근 로그인 수단의 보존 정책은 저장소가 맡는다.
            invalidSessions.trySend(expectedRevision)
        }
        return result
    }

    private fun isUnexpired(token: String): Boolean {
        val expiry = jwtExpirySeconds(token, jwtAdapter) ?: return false
        return expiry > System.currentTimeMillis() / 1000
    }

    private suspend fun fetch(refreshToken: String): AppResult<Pair<String, String>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url).post(
                requestAdapter.toJson(RefreshTokenRequest(refreshToken)).toRequestBody("application/json".toMediaType()),
            ).build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                val envelope = try {
                    body?.let { responseAdapter.fromJson(it) }
                } catch (_: IOException) {
                    null
                } catch (_: com.squareup.moshi.JsonDataException) {
                    null
                }
                val data = envelope?.data
                if (!response.isSuccessful || envelope?.success != true || data?.accessToken.isNullOrBlank() || data?.refreshToken.isNullOrBlank()) {
                    AppResult.Failure(refreshFailure(response.code, envelope?.code))
                } else AppResult.Success(requireNotNull(data?.accessToken) to requireNotNull(data?.refreshToken))
            }
        } catch (e: IOException) {
            AppResult.Failure(AppError(AppErrorKind.NETWORK, retryable = true, timedOut = e is InterruptedIOException))
        }
    }
}

// HTTP 상태만으로는 갱신 토큰의 폐기를 확정할 수 없다. 2xx라도 토큰 쌍이 누락되거나
// 파싱에 실패하면 기존 값을 유지한다. 재시도에서 서버가 만료를 명시할 때만 세션을 종료한다.
internal fun refreshFailure(status: Int, code: String?): AppError {
    // U0018(영구 정지)도 다시 로그인해야만 끝난다. 연결 실패로 두면 앱 시작이 다시 시도에서 빠져나오지 못한다.
    val expired = code in setOf("A0002", "A0003", "A0009", "U0002", "U0018")
    return AppError(AppErrorKind.SERVER, httpCode = status, serverCode = code,
        retryable = !expired, sessionExpired = expired, timedOut = status == HTTP_REQUEST_TIMEOUT)
}
