package kr.bjj_oss.data.repository.impl

import kr.bjj_oss.data.api.BootStrapService
import kr.bjj_oss.data.api.common.mapEnvelope
import kr.bjj_oss.data.api.common.safeApiCall
import kr.bjj_oss.data.model.dto.response.toInfo
import kr.bjj_oss.data.repository.BootStrapRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.BootStrapInfo
import jakarta.inject.Inject
import android.os.SystemClock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class BootStrapInfoRepository @Inject constructor(
    private val bootStrapService: BootStrapService
) : BootStrapRepository {

    private val lock = Mutex()
    @Volatile override var cachedInfo: BootStrapInfo? = null
        private set
    private var fetchedAt = 0L

    override suspend fun getBootStrapInfo(forceRefresh: Boolean): AppResult<BootStrapInfo> = lock.withLock {
        cachedInfo?.let { if (!forceRefresh && SystemClock.elapsedRealtime() - fetchedAt < 6 * 60 * 60_000L) return@withLock AppResult.Success(it) }
        safeApiCall { bootStrapService.reqBootstrapInfo() }
            .mapEnvelope(requireSuccessCode = false) { response -> response.toInfo() }.also { result ->
                if (result is AppResult.Success) {
                    cachedInfo = result.data
                    fetchedAt = SystemClock.elapsedRealtime()
                }
            }
    }
}
