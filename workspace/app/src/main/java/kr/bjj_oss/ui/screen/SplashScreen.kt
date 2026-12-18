package kr.bjj_oss.ui.screen

import android.net.ConnectivityManager
import android.net.Network
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kr.bjj_oss.AppUpdateDialog
import kr.bjj_oss.AppUpdateViewModel
import kr.bjj_oss.R
import kr.bjj_oss.ui.RestoredSession
import kr.bjj_oss.ui.SplashViewModel
import kr.bjj_oss.ui.belt.BeltSplash
import kr.bjj_oss.ui.state.UiState

internal enum class SplashAction { Wait, Update, RetryConnection, Continue }

internal fun splashAction(
    versionChecked: Boolean,
    forcedUpdate: Boolean?,
    session: UiState<RestoredSession>,
): SplashAction = when {
    !versionChecked || session == UiState.Idle || session == UiState.Loading -> SplashAction.Wait
    forcedUpdate == true -> SplashAction.Update
    session is UiState.Error -> SplashAction.RetryConnection
    forcedUpdate == false -> SplashAction.Update
    else -> SplashAction.Continue
}

@Composable
fun SplashScreen(
    onUnauthenticated: (guestRemembered: Boolean, expired: Boolean) -> Unit,
    enterHomeScreen: () -> Unit,
) {
    val viewModel = hiltViewModel<SplashViewModel>()

    val activity = LocalActivity.current as ComponentActivity
    val updates = hiltViewModel<AppUpdateViewModel>(activity)

    // 앱 루트가 버전을 조회하는 동안 세션 복원을 시작한다. 두 결과는 화면 전환 시점에 합친다.
    LaunchedEffect(Unit) {
        updates.check(splash = true)
        if (viewModel.autoLoginState is UiState.Idle) {
            viewModel.tryAutoLogin()
        }
    }

    val authentication = viewModel.autoLoginState
    // 인증이 먼저 끝나도 결과를 유지하므로
    // 권장 안내에서 ‘나중에’를 누르면 인증을 반복하지 않고 목적지로 이동한다.
    val action = splashAction(updates.ready, updates.prompt?.forced, authentication)
    LaunchedEffect(authentication, action) {
        if (action == SplashAction.Continue && authentication is UiState.Success) {
            when (authentication.result) {
                RestoredSession.Authenticated -> enterHomeScreen()
                RestoredSession.Guest -> onUnauthenticated(viewModel.isGuestBrowseRemembered(), false)
                // 만료 직후에는 이전 둘러보기 선택을 적용하지 않는다. 푸시 진입 예외는 내비게이션이 판단한다.
                RestoredSession.Expired -> onUnauthenticated(false, true)
            }
        }
    }

    // 두 조회가 끝난 뒤 필수 업데이트 → 연결 실패 → 권장 업데이트 순으로 하나만 표시한다.
    if (action == SplashAction.RetryConnection) {
        val retry = {
            // 버튼과 네트워크 콜백이 한 프레임에 겹쳐도 한 번만 시작한다.
            if (viewModel.autoLoginState is UiState.Error) {
                updates.check(splash = true, retry = true)
                viewModel.tryAutoLogin()
            }
        }
        LaunchedEffect(Unit) {
            val manager = activity.getSystemService(ConnectivityManager::class.java)
            var sawDisconnect = manager.activeNetwork == null
            callbackFlow {
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onLost(network: Network) { trySend(false) }
                    override fun onAvailable(network: Network) { trySend(true) }
                }
                manager.registerDefaultNetworkCallback(callback)
                if (manager.activeNetwork == null) trySend(false)
                awaitClose { manager.unregisterNetworkCallback(callback) }
            }.distinctUntilChanged().collectLatest { connected ->
                // 이미 온라인인 서버 장애에서 최초 onAvailable은 무시한다.
                // 1초 안에 다시 끊기면 collectLatest가 예약한 재시도를 취소한다.
                if (!connected) sawDisconnect = true
                else if (sawDisconnect) {
                    delay(1_000)
                    retry()
                }
            }
        }
        AlertDialog(
            properties = DialogProperties(dismissOnClickOutside = false),
            onDismissRequest = { activity.moveTaskToBack(true) },
            title = { Text(stringResource(R.string.splash_connection_title)) },
            text = { Text(stringResource(R.string.splash_connection_body)) },
            confirmButton = {
                TextButton(onClick = retry) { Text(stringResource(R.string.splash_retry)) }
            },
        )
    } else if (action == SplashAction.Update) {
        AppUpdateDialog(updates, activity)
    }

    // 부트스트랩과 자동 인증을 기다리는 동안에는 로그인 인트로와 같은 시작 구도를 유지한다.
    BeltSplash(Modifier.fillMaxSize())
}
