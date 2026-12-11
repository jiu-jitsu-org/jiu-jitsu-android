package kr.bjj_oss.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kr.bjj_oss.ui.SplashViewModel.Companion.VERSION_CHECK_WAIT_MILLIS
import kr.bjj_oss.BuildConfig
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.BootStrapRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.AppUpdateRequirement
import kr.bjj_oss.model.requirement

/**
 * Owns the blocking required-update prompt at the app root (iOS `AppFeature`). The splash leaves
 * the back stack after launch, so a restored process can return straight to home; the root
 * re-checks whenever the app becomes visible outside the splash.
 */
@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val bootStrapRepository: BootStrapRepository,
    private val analytics: AnalyticsRepository,
) : ViewModel() {

    private val shownFrom = MutableStateFlow<String?>(null)
    /** Where the prompt was raised (`launch` · `resume`); null while no update is required. */
    val requiredFrom: StateFlow<String?> = shownFrom.asStateFlow()
    private var recheck: Job? = null

    fun requiredOnLaunch() = show("launch")

    /**
     * Called when the app becomes visible outside the splash. The repository answers from its
     * 6-hour cache, so this reaches the server only after 6 hours or after a process restore.
     * Recommended updates and failures show nothing here.
     */
    fun recheckOnResume() {
        if (shownFrom.value != null || recheck?.isActive == true) return
        recheck = viewModelScope.launch {
            // 실패는 캐시되지 않아 복귀마다 다시 묻는다. 느린 망에서 저장소 락을 오래 쥐어 설정의 같은 조회를
            // 붙잡지 않게 스플래시와 같은 3초에서 끊는다.
            val result = withTimeoutOrNull(VERSION_CHECK_WAIT_MILLIS) { bootStrapRepository.getBootStrapInfo() }
            val policy = (result as? AppResult.Success)?.data?.appVersionInfo ?: return@launch
            if (policy.requirement(BuildConfig.VERSION_NAME) == AppUpdateRequirement.Required) show("resume")
        }
    }

    /** The prompt stays; returning from the store without updating shows it again. */
    fun updateTapped() {
        val from = shownFrom.value ?: return
        record("update", from)
    }

    private fun show(from: String) {
        if (shownFrom.value != null) return
        shownFrom.value = from
        record("view", from)
    }

    private fun record(action: String, from: String) = analytics.recordUpdatePrompt(UpdatePromptType.Force, action, from)
}
