package kr.bjj_oss.data.session

import kr.bjj_oss.data.BuildConfig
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
    private val invalidSessions = Channel<Expiration>(Channel.UNLIMITED)
    internal data class Expiration(val revision: Long, val keepProvider: Boolean)

    internal fun rejectProfile(revision: Long) {
        invalidSessions.trySend(Expiration(revision, keepProvider = false))
    }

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
        if (result is AppResult.Failure && result.error.serverCode in setOf("A0002", "A0003", "A0009", "U0002")) {
            invalidSessions.trySend(Expiration(expectedRevision, keepProvider = true))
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
                val envelope = response.body?.string()?.let { responseAdapter.fromJson(it) }
                val data = envelope?.data
                if (!response.isSuccessful || envelope?.success != true || data?.accessToken.isNullOrBlank() || data?.refreshToken.isNullOrBlank()) {
                    AppResult.Failure(AppError(AppErrorKind.SERVER, httpCode = response.code, serverCode = envelope?.code))
                } else AppResult.Success(requireNotNull(data?.accessToken) to requireNotNull(data?.refreshToken))
            }
        } catch (_: IOException) {
            AppResult.Failure(AppError(AppErrorKind.NETWORK, retryable = true))
        } catch (_: com.squareup.moshi.JsonDataException) {
            AppResult.Failure(AppError(AppErrorKind.SERIALIZATION))
        }
    }
}
