package kr.bjj_oss.web

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * WebView가 외부로 위임한 링크를 여는 화면 단위 콜백이다.
 * 외부 웹 페이지의 탐색 기록은 Custom Tab에서 관리한다. 사용자가 탭을 닫으면
 * 원래 WebView가 다시 보이므로 복귀할 URL을 저장하거나 문서를 다시 로드할 필요가 없다.
 */
@Composable
internal fun rememberExternalUrlLauncher(): (String) -> Unit {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // 화면 회전으로 Activity가 재생성되어도 이미 시작한 요청의 결과를 기다린다.
    val inFlight = rememberSaveable { mutableStateOf(false) }
    // 결과 데이터는 사용하지 않는다. 복귀 콜백을 다음 링크를 열 수 있는 시점으로 사용한다.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        inFlight.value = false
    }
    return remember(context, lifecycle, launcher) {
        fun open(url: String) {
            // 첫 탭 직후에는 화면이 아직 RESUMED일 수 있다. inFlight로 그 사이의 두 번째 탭도 막는다.
            if (inFlight.value || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
            val uri = Uri.parse(url)
            val view = Intent(Intent.ACTION_VIEW, uri)
            if (uri.scheme !in setOf("http", "https", "mailto", "tel")) return
            inFlight.value = true
            try {
                // 전화·메일 링크는 ACTION_VIEW로 위임해 기기에 설정된 통화·메일 앱을 사용한다.
                if (uri.scheme == "mailto" || uri.scheme == "tel") {
                    launcher.launch(view)
                    return
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        // Android 11부터는 일반 브라우저 실행을 제외할 수 있다. 이 주소를 맡는
                        // 앱이 열리면 여기서 끝내므로 그 위에 Custom Tab이 추가로 뜨지 않는다.
                        launcher.launch(view.addCategory(Intent.CATEGORY_BROWSABLE)
                            .addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER))
                        return
                    } catch (_: ActivityNotFoundException) {
                        // 브라우저 외에 처리할 앱이 없으면 아래 Custom Tab 경로를 계속 진행한다.
                    }
                }
                // Android 10 이하에서는 위 플래그를 사용할 수 없어 이 경로로 바로 진입한다.
                // Custom Tab의 인텐트도 같은 런처로 실행해 닫기 후 복귀를 감지한다.
                launcher.launch(CustomTabsIntent.Builder().build().intent.setData(uri))
            } catch (_: ActivityNotFoundException) {
                // 실행 자체가 실패하면 복귀 콜백이 오지 않으므로 여기서 잠금을 해제한다.
                inFlight.value = false
                Toast.makeText(context, R.string.web_external_unavailable, Toast.LENGTH_SHORT).show()
            }
        }
        ::open
    }
}
