package kr.bjj_oss.data.repository

import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.BootStrapInfo

/** Source of the configuration required to make the application's startup decision. */
interface BootStrapRepository {
    val cachedInfo: BootStrapInfo?
    suspend fun getBootStrapInfo(): AppResult<BootStrapInfo>

    /** Latest version whose recommended-update prompt the user answered with "later". */
    suspend fun dismissedRecommendedVersion(): String?
    suspend fun dismissRecommendedVersion(version: String)
}
