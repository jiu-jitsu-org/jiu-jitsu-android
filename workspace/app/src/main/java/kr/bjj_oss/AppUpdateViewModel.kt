package kr.bjj_oss

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kr.bjj_oss.data.repository.AnalyticsRepository
import kr.bjj_oss.data.repository.BootStrapRepository
import kr.bjj_oss.model.*

internal data class UpdatePrompt(val forced: Boolean, val version: String, val from: String)

@HiltViewModel
internal class AppUpdateViewModel @Inject constructor(
    private val repository: BootStrapRepository,
    private val analytics: AnalyticsRepository,
    private val saved: SavedStateHandle,
    @ApplicationContext context: Context,
) : ViewModel() {
    private val prefs = context.getSharedPreferences("app_version", Context.MODE_PRIVATE)
    private val dismissedKey = "jj.appVersion.dismissed_recommended"
    // 경과 시간은 프로세스 복원 시 초기화한다. 복원된 홈에서도 서버의 최소 버전을 다시 확인해야 한다.
    private var lastCheck: Long? = null
    var ready by mutableStateOf(false)
        private set
    var prompt by mutableStateOf<UpdatePrompt?>(null)
        private set

    // 목적지가 없는 푸시도 외부 진입에 포함한다. 안내 도중 새 Intent가 들어오면 권장 안내만 닫는다.
    fun externalEntry() {
        saved["external_entry"] = true
        if (prompt?.forced == false) prompt = null
    }

    private var checkJob: Job? = null

    fun check(splash: Boolean, retry: Boolean = false) {
        if (checkJob?.isActive == true) return
        if (retry) {
            // 연결 안내의 재시도는 새 시작 시도다. 직전 버전 판정과 6시간 캐시를 모두 건너뛴다.
            ready = false
            prompt = null
            lastCheck = null
        }
        checkJob = viewModelScope.launch { load(splash, retry) }
    }

    private suspend fun load(splash: Boolean, retry: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (lastCheck?.let { now - it < 6 * 60 * 60_000L } == true) return
        val launch = splash && !ready
        // 3초 제한은 버전 조회에만 적용한다. 시간 초과와 ANDROID 정책 미등록(400 V0001)을 포함한
        // 조회 실패에서는 안내를 생략하고, 자동 로그인은 자체 결과에 따라 진행한다.
        val result = withTimeoutOrNull(3_000) { repository.getBootStrapInfo(forceRefresh = retry) }
        val info = (result as? AppResult.Success)?.data?.appVersionInfo
        // 실패한 시도에도 6시간 간격을 적용해 잠깐 다른 앱에 다녀올 때마다 요청이 반복되는 것을 막는다.
        lastCheck = now
        ready = true
        val previous = prompt
        if (previous == null) viewed = null
        prompt = when (info?.requirement(BuildConfig.VERSION_NAME)) {
            UpdateRequirement.Force -> if (previous?.forced == true) previous else
                UpdatePrompt(true, info.minVersion, if (launch) "launch" else "resume")
            // 복귀 시에는 권장 안내를 새로 띄우지 않는다. 일반 실행에서만 마지막으로 미룬 버전과 비교한다.
            UpdateRequirement.Optional -> if (launch && saved.get<Boolean>("external_entry") != true &&
                prefs.getString(dismissedKey, null) != info.nowVersion
            ) UpdatePrompt(false, info.nowVersion, "launch") else previous?.takeUnless { it.forced }
            else -> null
        }
    }

    // 회전으로 다이얼로그가 다시 구성돼도 같은 안내의 view 이벤트는 한 번만 기록한다.
    private var viewed: UpdatePrompt? = null

    fun view(item: UpdatePrompt) {
        if (viewed != item) record(item, "view")
        viewed = item
    }

    fun action(item: UpdatePrompt, action: String) {
        record(item, action)
        // 스토어를 연 것만으로 설치 여부를 알 수 없다. 권장은 ‘나중에’만 다음 실행까지 기억하고,
        // 필수는 스토어에서 업데이트 없이 돌아와도 기존 화면을 계속 가린다.
        if (action == "later") prefs.edit().putString(dismissedKey, item.version).apply()
        if (!item.forced) prompt = null
    }

    private fun record(item: UpdatePrompt, action: String) {
        analytics.record("app_update_prompt", mapOf("update_type" to if (item.forced) "force" else "optional",
            "action" to action, "from" to item.from))
    }
}

@Composable
internal fun AppUpdateDialog(updates: AppUpdateViewModel, activity: Activity) {
    val item = updates.prompt ?: return
    LaunchedEffect(item) { updates.view(item) }
    AlertDialog(
        // 필수 안내에서 뒤로 가기를 허용해야 아래 콜백이 태스크를 종료한다.
        // 바깥 터치는 무시하고, 권장 안내는 버튼으로만 응답을 받는다.
        properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = item.forced),
        onDismissRequest = { if (item.forced) activity.finishAndRemoveTask() },
        title = { Text(stringResource(if (item.forced) R.string.update_required_title else R.string.update_optional_title)) },
        text = { Text(stringResource(if (item.forced) R.string.update_required_body else R.string.update_optional_body)) },
        confirmButton = {
            TextButton(onClick = {
                updates.action(item, "update")
                activity.openSettingsStore()
            }) { Text(stringResource(R.string.update_store)) }
        },
        dismissButton = {
            if (!item.forced) TextButton(onClick = { updates.action(item, "later") }) {
                Text(stringResource(R.string.update_later))
            }
        },
    )
}

internal fun Context.openSettingsStore() {
    val url = BuildConfig.SETTINGS_STORE_URL
    if (url.isBlank()) return
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        // A device without a store or browser can still exit the required prompt using Back.
    }
}
