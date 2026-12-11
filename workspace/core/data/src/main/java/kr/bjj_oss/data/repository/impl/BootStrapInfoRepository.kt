package kr.bjj_oss.data.repository.impl

import android.content.Context
import kr.bjj_oss.data.api.BootStrapService
import kr.bjj_oss.data.api.common.mapEnvelope
import kr.bjj_oss.data.api.common.safeApiCall
import kr.bjj_oss.data.model.dto.response.toInfo
import kr.bjj_oss.data.repository.BootStrapRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.BootStrapInfo
import jakarta.inject.Inject
import android.os.SystemClock
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// 로그아웃과 무관한 기기 값이라 세션 저장소와 분리한다. iOS 키 jj.appVersion.dismissed_recommended와 같은 뜻.
private val Context.appUpdate by preferencesDataStore(name = "app_update")
private val dismissedRecommended = stringPreferencesKey("dismissed_recommended")

internal class BootStrapInfoRepository @Inject constructor(
    private val bootStrapService: BootStrapService,
    context: Context,
) : BootStrapRepository {

    private val lock = Mutex()
    private val preferences = context.appUpdate
    @Volatile override var cachedInfo: BootStrapInfo? = null
        private set
    private var fetchedAt = 0L

    override suspend fun getBootStrapInfo(): AppResult<BootStrapInfo> = lock.withLock {
        cachedInfo?.let { if (SystemClock.elapsedRealtime() - fetchedAt < 6 * 60 * 60_000L) return@withLock AppResult.Success(it) }
        safeApiCall { bootStrapService.reqBootstrapInfo() }
            .mapEnvelope(requireSuccessCode = false) { response -> response.toInfo() }.also { result ->
                if (result is AppResult.Success) {
                    cachedInfo = result.data
                    fetchedAt = SystemClock.elapsedRealtime()
                }
            }
    }

    // 읽지 못하면 다시 안내하는 쪽이 안전하다(안내는 [나중에]로 바로 닫힌다).
    override suspend fun dismissedRecommendedVersion(): String? = try {
        preferences.data.first()[dismissedRecommended]
    } catch (_: IOException) { null }

    override suspend fun dismissRecommendedVersion(version: String) {
        try {
            preferences.edit { it[dismissedRecommended] = version }
        } catch (_: IOException) {
            // 저장하지 못해도 이번 실행은 진행한다. 다음 실행에 한 번 더 안내될 뿐이다.
        }
    }
}
