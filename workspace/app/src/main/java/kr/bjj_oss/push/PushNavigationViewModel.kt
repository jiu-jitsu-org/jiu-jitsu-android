package kr.bjj_oss.push

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kr.bjj_oss.BuildConfig
import java.util.UUID
import javax.inject.Inject

/** 화면 준비 전 마지막 클릭 하나를 보류한다. SavedStateHandle로 회전/프로세스 복원에도 유지한다. */
@HiltViewModel
class PushNavigationViewModel @Inject constructor(private val state: SavedStateHandle) : ViewModel() {
    val pending = state.getStateFlow<String?>("push_pending", null)
    private val parser = PushActionParser(BuildConfig.OSS_WEB_ORIGIN, BuildConfig.DEBUG)

    fun accept(intent: Intent): String? {
        // FCM 자동 표시 알림과 앱 직접 표시 알림 모두 같은 문자열 extras 계약을 사용한다.
        val path = parser.path(intent.extras?.get("type") as? String, intent.extras?.get("data") as? String)
        intent.removeExtra("type")
        intent.removeExtra("data")
        if (path != null) state["push_pending"] = "${UUID.randomUUID()}|$path"
        return path
    }

    fun consume(request: String) {
        // 늦게 완료된 이전 클릭이 그 사이 들어온 최신 클릭까지 지우지 않게 비교 후 소비한다.
        if (pending.value == request) state["push_pending"] = null
    }
}
