package kr.bjj_oss.model

/** Application startup configuration returned by the backend. */
data class BootStrapInfo(
    val appVersionInfo: AppVersionInfo?,
)

/**
 * Version policy evaluated during startup.
 *
 * The model intentionally contains no Play Store or Android framework type. Opening an update
 * destination remains a presentation/app responsibility.
 */
data class AppVersionInfo(
    val minVersion: String,
    val nowVersion: String,
    val needForceUpdate: Boolean,
)

enum class UpdateRequirement { Current, Optional, Force }

// 시작·복귀·설정이 공유하는 판정이다. iOS와 동일하게 needForceUpdate는 제외한다.
// 두 기준이 모두 설치 버전보다 높으면 최소 버전을 먼저 적용해 필수로 판정한다.
fun AppVersionInfo.requirement(installed: String): UpdateRequirement {
    fun parts(version: String): List<Long>? {
        return version.split('.').map { part -> part.toLongOrNull()?.takeIf { it >= 0 } ?: return null }
    }
    val local = parts(installed) ?: return UpdateRequirement.Current
    fun newer(version: String): Boolean {
        val remote = parts(version) ?: return false
        // 처음 다른 숫자 마디로 결정한다(1.10 > 1.9). 생략한 끝 마디는 0이므로 1.9와 1.9.0은 같다.
        for (index in 0 until maxOf(remote.size, local.size)) {
            val a = remote.getOrNull(index) ?: 0L
            val b = local.getOrNull(index) ?: 0L
            if (a != b) return a > b
        }
        return false
    }
    return when {
        newer(minVersion) -> UpdateRequirement.Force
        newer(nowVersion) -> UpdateRequirement.Optional
        else -> UpdateRequirement.Current
    }
}
