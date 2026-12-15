package kr.bjj_oss.ui.screen

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import kr.bjj_oss.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import kr.bjj_oss.ui.RestoredSession
import kr.bjj_oss.ui.SplashViewModel
import kr.bjj_oss.ui.state.UiState
import kr.bjj_oss.ui.belt.BeltSplash

@Composable
fun SplashScreen(
    onUnauthenticated: (guestRemembered: Boolean, expired: Boolean) -> Unit,
    versionReady: Boolean,
    enterHomeScreen: () -> Unit,
) {
    val viewModel = hiltViewModel<SplashViewModel>()

    // 앱 루트가 버전을 조회하는 동안 세션 복원을 시작한다. 두 결과는 화면 전환 시점에 합친다.
    LaunchedEffect(Unit) {
        if (viewModel.autoLoginState is UiState.Idle || viewModel.autoLoginState is UiState.Loading) {
            viewModel.tryAutoLogin()
        }
    }

    val authentication = viewModel.autoLoginState
    // versionReady는 조회가 끝나고 표시할 안내가 없을 때 참이다. 인증이 먼저 끝나도 결과를 유지하므로
    // 권장 안내에서 ‘나중에’를 누르면 인증을 반복하지 않고 목적지로 이동한다.
    LaunchedEffect(authentication, versionReady) {
        if (versionReady && authentication is UiState.Success) {
            when (authentication.result) {
                RestoredSession.Authenticated -> enterHomeScreen()
                RestoredSession.Guest -> onUnauthenticated(viewModel.isGuestBrowseRemembered(), false)
                // 만료 직후에는 이전 둘러보기 선택을 적용하지 않는다. 푸시 진입 예외는 내비게이션이 판단한다.
                RestoredSession.Expired -> onUnauthenticated(false, true)
            }
        }
    }

    // 일시적인 통신 실패는 로그인 화면으로 보내지 않고 같은 세션에서 다시 시도한다.
    val scope = rememberCoroutineScope()
    val failure = (authentication as? UiState.Error)
    if (versionReady && failure != null) {
        AlertDialog(
            onDismissRequest = {},
            text = { Text(failure.message) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        viewModel.tryAutoLogin()
                    }
                }) { Text(stringResource(R.string.splash_retry)) }
            },
        )
    }

    // 부트스트랩과 자동 인증을 기다리는 동안에는 로그인 인트로와 같은 시작 구도를 유지한다.
    BeltSplash(Modifier.fillMaxSize())
}
