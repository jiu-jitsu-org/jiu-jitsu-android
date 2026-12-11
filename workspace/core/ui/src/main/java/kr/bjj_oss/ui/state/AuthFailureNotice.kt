package kr.bjj_oss.ui.state

import android.content.Context
import androidx.annotation.StringRes
import kr.bjj_oss.model.AppError
import kr.bjj_oss.model.AppErrorKind
import kr.bjj_oss.ui.R

data class AuthFailureNotice(
    @StringRes val messageRes: Int = R.string.auth_retry,
    val serverMessage: String? = null,
    val code: String? = null,
) {
    fun message(context: Context): String = serverMessage ?: context.getString(messageRes)
}

fun AppError.authFailureNotice(): AuthFailureNotice {
    val code = serverCode?.takeIf(String::isNotBlank) ?: httpCode?.toString()
    val messageRes = when {
        serverCode == "A0010" -> R.string.auth_verification_failed
        serverCode == "U0017" -> R.string.auth_suspended
        timedOut -> R.string.auth_timeout
        kind == AppErrorKind.NETWORK -> R.string.auth_network
        else -> R.string.auth_retry
    }
    val serverMessage = if (serverCode in setOf("U0004", "U0005")) message?.takeIf(String::isNotBlank) else null
    return AuthFailureNotice(messageRes, serverMessage, code)
}
