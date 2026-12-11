package kr.bjj_oss.model

/** Update prompt the installed app should receive under the server's version policy (iOS #326). */
sealed interface AppUpdateRequirement {
    data object UpToDate : AppUpdateRequirement
    data class Recommended(val latestVersion: String) : AppUpdateRequirement
    data object Required : AppUpdateRequirement
}

/** Installed < min is required; min <= installed < now is recommended. `needForceUpdate` is not used (iOS same). */
fun AppVersionInfo.requirement(installedVersion: String): AppUpdateRequirement = when {
    compareAppVersions(installedVersion, minVersion) < 0 -> AppUpdateRequirement.Required
    compareAppVersions(installedVersion, nowVersion) < 0 -> AppUpdateRequirement.Recommended(nowVersion)
    else -> AppUpdateRequirement.UpToDate
}

/**
 * Compares dotted versions part by part (`1.10.0` > `1.9.0`). Missing and non-numeric parts count
 * as 0, so `1.0` equals `1.0.0`. Same rule as iOS `AppVersionNumber`.
 */
fun compareAppVersions(left: String, right: String): Int {
    val a = left.split('.')
    val b = right.split('.')
    for (index in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrNull(index)?.trim()?.toLongOrNull() ?: 0
        val y = b.getOrNull(index)?.trim()?.toLongOrNull() ?: 0
        if (x != y) return x.compareTo(y)
    }
    return 0
}
