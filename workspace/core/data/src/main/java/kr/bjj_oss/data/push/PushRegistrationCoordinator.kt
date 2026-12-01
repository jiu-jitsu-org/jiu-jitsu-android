package kr.bjj_oss.data.push

import android.os.Build
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kr.bjj_oss.data.BuildConfig
import kr.bjj_oss.data.model.dto.request.AppInfoRequest
import kr.bjj_oss.data.repository.PushRegistrationRepository
import kr.bjj_oss.data.repository.PushTokenClient
import kr.bjj_oss.data.session.SessionLocalDataSource
import kr.bjj_oss.data.session.TokenSnapshot
import kr.bjj_oss.data.session.TokenRefreshCoordinator
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.model.AppResult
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

@JsonClass(generateAdapter = true)
internal data class PushRegistrationResponse(val success: Boolean?, val data: Boolean?, val code: String?)

@JsonClass(generateAdapter = true)
internal data class PushLogoutRequest(val accessToken: String, val refreshToken: String, val fcmToken: String?)

@JsonClass(generateAdapter = true)
internal data class LogoutEnvelope(val success: Boolean?, val data: LogoutData?)

@JsonClass(generateAdapter = true)
internal data class LogoutData(val success: Boolean, val message: String)

/** 토큰 HTTP는 refresh/Web 세션처럼 자격정보 전용 클라이언트를 사용한다. */
@Singleton
internal class PushRegistrationRemote @Inject constructor(moshi: Moshi) {
    // 인터셉터가 현재 계정의 토큰을 붙이거나, profiler가 본문을 기록하는 일을 방지한다.
    // 리다이렉트/자동 재시도도 금지하며 재시도 시점은 WorkManager가 관리한다.
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(8, TimeUnit.SECONDS).build()
    private val appInfoAdapter = moshi.adapter(AppInfoRequest::class.java)
    private val logoutAdapter = moshi.adapter(PushLogoutRequest::class.java)
    private val logoutResponseAdapter = moshi.adapter(LogoutEnvelope::class.java)
    private val responseAdapter = moshi.adapter(PushRegistrationResponse::class.java)

    suspend fun register(session: TokenSnapshot, token: String, deviceId: String): AppResult<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val response = client.newCall(request("api/user/appInfo", session,
                    appInfoAdapter.toJson(AppInfoRequest(token, deviceId, osVersion = Build.VERSION.RELEASE)))).execute()
                response.use {
                    val envelope = it.body?.string()?.let(responseAdapter::fromJson)
                    // HTTP 200 또는 success만으로 등록 완료로 간주하지 않는다. data:false도 실패다.
                    if (it.isSuccessful && envelope?.success == true && envelope.data == true) AppResult.Success(Unit)
                    else AppResult.Failure(AppError(AppErrorKind.SERVER, httpCode = it.code, serverCode = envelope?.code,
                        retryable = it.code in 500..599 || it.code == 429 || (it.isSuccessful && envelope?.data == false)))
                }
            } catch (_: IOException) {
                AppResult.Failure(AppError(AppErrorKind.NETWORK, retryable = true))
            } catch (_: com.squareup.moshi.JsonDataException) {
                AppResult.Failure(AppError(AppErrorKind.SERIALIZATION))
            }
        }

    suspend fun logout(session: TokenSnapshot, token: String?) = withContext(Dispatchers.IO) {
        val access = session.accessToken
        val refresh = session.refreshToken
        if (!access.isNullOrBlank() && !refresh.isNullOrBlank()) {
            // Moshi 기본 설정은 null fcmToken을 생략한다. 실패 시에도 SDK 토큰 폐기는 계속한다.
            client.newCall(request("api/auth/logout", session,
                logoutAdapter.toJson(PushLogoutRequest(access, refresh, token?.takeIf(String::isNotBlank))))).apply {
                timeout().timeout(5, TimeUnit.SECONDS)
            }.execute().use { response ->
                val envelope = response.body?.string()?.let(logoutResponseAdapter::fromJson)
                if (!response.isSuccessful || envelope?.success != true || envelope.data?.success != true)
                    throw IOException("Server logout was not confirmed")
            }
        }
    }

    private fun request(path: String, session: TokenSnapshot, json: String) = Request.Builder()
        .url(BuildConfig.OSS_BASE_URL.toHttpUrl().newBuilder().addPathSegments(path).build())
        .header("Authorization", "Bearer ${requireNotNull(session.accessToken)}")
        .post(json.toRequestBody("application/json".toMediaType())).build()
}

/** 세션 repository와 Worker가 반드시 같은 manager/잠금을 공유하도록 Singleton으로 주입한다. */
@Singleton
internal class PushRegistrationCoordinator @Inject constructor(
    store: PushRegistrationStore,
    client: PushTokenClient,
    private val sessions: SessionLocalDataSource,
    private val remote: PushRegistrationRemote,
    private val refresh: TokenRefreshCoordinator,
) : PushRegistrationRepository {
    private val manager = PushRegistrationManager(store, client, sessions::tokenSnapshot, ::register, remote::logout)
    override suspend fun synchronize() = manager.synchronize()
    suspend fun changeSession(discard: suspend () -> Boolean, logoutOnServer: Boolean = true, change: suspend () -> Unit) =
        manager.changeSession(discard, logoutOnServer, change)

    private suspend fun register(before: TokenSnapshot, token: String, deviceId: String): AppResult<Unit> {
        val result = remote.register(before, token, deviceId)
        if (result !is AppResult.Failure || (result.error.httpCode != 401 && result.error.serverCode != "A0003")) return result
        // 앱 시작 때 auto-login 검증과 등록이 겹칠 수 있다. 공통 refresh gate에서 최대 한 번
        // 갱신하고 같은 세션 세대인 경우에만 재전송한다. 새 계정 토큰을 빌려 재시도하지 않는다.
        val refreshed = refresh.refresh(before.accessToken, before.revision)
        if (refreshed is AppResult.Failure) return refreshed
        val current = sessions.tokenSnapshot()
        if (current.revision != before.revision) return AppResult.Failure(AppError(AppErrorKind.SERVER))
        return remote.register(current, token, deviceId)
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal object PushRegistrationModule {
    @Provides
    fun repository(coordinator: PushRegistrationCoordinator): PushRegistrationRepository = coordinator
}
