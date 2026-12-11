package kr.bjj_oss.ui

import kr.bjj_oss.model.AppUpdateRequirement

/** Outcome of the stored-session check at launch. */
internal enum class StartupLogin {
    /** No stored session. */
    Guest,
    Authenticated,
    /** The server ended the stored session. Tokens were cleared by the session store. */
    SessionEnded,
    /** A stored session exists but the server could not be reached. Tokens are kept. */
    ConnectionFailed,
}

internal sealed interface StartupDecision {
    data object UpdateRequired : StartupDecision
    data object ConnectionFailed : StartupDecision
    data class RecommendedUpdate(val version: String) : StartupDecision
    data class Proceed(val login: StartupLogin) : StartupDecision
}

/**
 * Decides once after both checks finish: required update, then connection failure, then
 * recommended update, then proceed (iOS `SplashFeature.finishIfReady`). A connection failure wins
 * over a recommended update because the version answer is not trustworthy without a connection.
 */
internal fun decideStartup(
    requirement: AppUpdateRequirement,
    login: StartupLogin,
    hasPendingPush: Boolean,
    dismissedRecommendedVersion: String?,
): StartupDecision = when {
    requirement == AppUpdateRequirement.Required -> StartupDecision.UpdateRequired
    login == StartupLogin.ConnectionFailed -> StartupDecision.ConnectionFailed
    requirement is AppUpdateRequirement.Recommended && !hasPendingPush &&
        requirement.latestVersion != dismissedRecommendedVersion -> StartupDecision.RecommendedUpdate(requirement.latestVersion)
    else -> StartupDecision.Proceed(login)
}
