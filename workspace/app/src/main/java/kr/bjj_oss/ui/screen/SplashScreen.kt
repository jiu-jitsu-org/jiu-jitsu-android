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
    enterHomeScreen: () -> Unit,
) {
    val viewModel = hiltViewModel<SplashViewModel>()

    LaunchedEffect(Unit) {
        // 재생성 시 ViewModel에 남은 부트스트랩 결과를 재사용한다. 이전 컴포지션과 함께
        // 취소된 요청은 Loading일 수 있으므로 Idle과 함께 재시작 대상으로 둔다.
        if (viewModel.splashUiState is UiState.Idle || viewModel.splashUiState is UiState.Loading) {
            viewModel.startFirstLogic()
        }
    }

    LaunchedEffect(viewModel.splashUiState) {
        val uiState = viewModel.splashUiState
        when (uiState) {
            is UiState.Success -> {
                val (bootStrapInfo, autoLogin) = uiState.result

                bootStrapInfo?.let { info ->
                    info.appVersionInfo?.let { appVersion ->
                        // TODO Check AppVersion
                    }

                    if (autoLogin) {
                        // 인증이 이미 끝났다면 그 결과를 아래 전환 효과에서 처리한다.
                        if (viewModel.autoLoginState is UiState.Idle || viewModel.autoLoginState is UiState.Loading) {
                            viewModel.tryAutoLogin()
                        }
                    } else {
                        onUnauthenticated(viewModel.isGuestBrowseRemembered(), false)
                    }
                }
            }

            is UiState.Loading -> Unit
            else -> {}
        }
    }

    val authentication = viewModel.autoLoginState
    LaunchedEffect(authentication) {
        if (authentication is UiState.Success) {
            when (authentication.result) {
                RestoredSession.Authenticated -> enterHomeScreen()
                RestoredSession.Guest -> onUnauthenticated(false, false)
                // 만료 직후에는 이전 둘러보기 선택을 적용하지 않는다. 푸시 진입 예외는 내비게이션이 판단한다.
                RestoredSession.Expired -> onUnauthenticated(false, true)
            }
        }
    }

    // 일시적인 통신 실패는 로그인 화면으로 보내지 않고 같은 세션에서 다시 시도한다.
    val scope = rememberCoroutineScope()
    val failure = (viewModel.splashUiState as? UiState.Error) ?: (authentication as? UiState.Error)
    if (failure != null) {
        AlertDialog(
            onDismissRequest = {},
            text = { Text(failure.message) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (viewModel.splashUiState is UiState.Error) viewModel.startFirstLogic()
                        else viewModel.tryAutoLogin()
                    }
                }) { Text(stringResource(R.string.splash_retry)) }
            },
        )
    }

    // 부트스트랩과 자동 인증을 기다리는 동안에는 로그인 인트로와 같은 시작 구도를 유지한다.
    BeltSplash(Modifier.fillMaxSize())
}
