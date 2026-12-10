package kr.bjj_oss.setting.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kr.bjj_oss.data.repository.recordErrorShown
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kr.bjj_oss.data.repository.*
import kr.bjj_oss.model.*
import kr.bjj_oss.setting.R
import kr.bjj_oss.setting.model.SettingUiState

internal sealed interface AccountEffect {
    data class Message(val text: Int) : AccountEffect
    data class GuestHome(val withdrawn: Boolean) : AccountEffect
}

@HiltViewModel
class SettingViewModel @Inject constructor(
    private val sessions: SessionRepository,
    private val versions: BootStrapRepository,
    internal val analytics: AnalyticsRepository,
    private val webSession: WebSessionRepository,
) : ViewModel() {
    private val state = MutableStateFlow(SettingUiState())
    internal val uiState = state.asStateFlow()
    private val events = Channel<AccountEffect>(Channel.UNLIMITED)
    internal val effects = events.receiveAsFlow()

    init {
        viewModelScope.launch {
            combine(sessions.accessToken, sessions.provider, sessions.userId) { token, provider, id ->
                Triple(!token.isNullOrBlank(), provider, id)
            }.collect { (member, provider, id) ->
                state.update { it.copy(isLoggedIn = member, provider = provider, userId = id) }
            }
        }
    }

    internal fun entered(version: String) {
        fun applyPolicy(info: BootStrapInfo?) {
            val policy = info?.appVersionInfo ?: return
            val newer = listOf(policy.minVersion, policy.nowVersion).any { isNewerVersion(it, version) }
            state.update { it.copy(updateAvailable = newer) }
        }
        applyPolicy(versions.cachedInfo)
        viewModelScope.launch {
            val result = versions.getBootStrapInfo()
            if (result is AppResult.Success) applyPolicy(result.data)
        }
    }

    internal fun notify(text: Int) { events.trySend(AccountEffect.Message(text)) }

    internal fun logout() = endSession(withdraw = false)
    internal fun withdraw() = endSession(withdraw = true)

    private fun endSession(withdraw: Boolean) {
        val current = state.value
        if (current.isLoggedIn != true || current.isLoggingOut || current.isWithdrawing) return
        if (withdraw && current.provider.equals("APPLE", true)) {
            events.trySend(AccountEffect.Message(R.string.settings_apple_unavailable))
            return
        }
        state.update { it.copy(isLoggingOut = !withdraw, isWithdrawing = withdraw, logoutFailed = false) }
        viewModelScope.launch {
            try {
                if (withdraw) {
                    when (val result = sessions.withdraw()) {
                        is AppResult.Failure -> {
                            val error = result.error
                            analytics.recordErrorShown(error)
                            val code = error.serverCode ?: error.httpCode?.toString()
                            if (code != null) state.update { it.copy(lastError = code to System.currentTimeMillis()) }
                            val message = when {
                                error.message?.contains("timeout", true) == true -> R.string.settings_timeout
                                error.kind == AppErrorKind.NETWORK -> R.string.settings_network_error
                                else -> R.string.settings_generic_error
                            }
                            events.send(AccountEffect.Message(message))
                            return@launch
                        }
                        is AppResult.Success -> if (!result.data) {
                            analytics.recordErrorShown(ErrorShownType.SERVER)
                            events.send(AccountEffect.Message(R.string.settings_generic_error))
                            return@launch
                        }
                    }
                } else sessions.clearSession()
                if (!sessions.isLoggedIn()) {
                    webSession.prepare()
                    if (!sessions.isLoggedIn()) events.send(AccountEffect.GuestHome(withdraw))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state.update { it.copy(logoutFailed = !withdraw) }
                analytics.recordErrorShown(ErrorShownType.UNKNOWN)
                events.send(AccountEffect.Message(R.string.settings_generic_error))
            } finally {
                state.update { it.copy(isLoggingOut = false, isWithdrawing = false) }
            }
        }
    }
}

private fun isNewerVersion(candidate: String, installed: String): Boolean {
    val left = candidate.split('.')
    val right = installed.split('.')
    for (index in 0 until maxOf(left.size, right.size)) {
        val a = left.getOrNull(index)?.toLongOrNull() ?: 0
        val b = right.getOrNull(index)?.toLongOrNull() ?: 0
        if (a != b) return a > b
    }
    return false
}
