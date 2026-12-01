package kr.bjj_oss.setting.model

internal data class SettingUiState(
    val isLoggedIn: Boolean? = null,
    val provider: String? = null,
    val userId: String? = null,
    val isLoggingOut: Boolean = false,
    val isWithdrawing: Boolean = false,
    val logoutFailed: Boolean = false,
    val updateAvailable: Boolean = false,
    val lastError: Pair<String, Long>? = null,
)
