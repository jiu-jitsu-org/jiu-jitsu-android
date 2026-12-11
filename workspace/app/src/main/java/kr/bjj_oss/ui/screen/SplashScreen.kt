package kr.bjj_oss.ui.screen

import kr.bjj_oss.findActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.bjj_oss.ui.SplashDialog
import kr.bjj_oss.ui.SplashEffect
import kr.bjj_oss.ui.SplashViewModel
import kr.bjj_oss.ui.belt.BeltSplash
import kr.bjj_oss.ui.update.ConnectionFailedDialog
import kr.bjj_oss.ui.update.RecommendedUpdateDialog
import kr.bjj_oss.ui.update.openAppStore

@Composable
fun SplashScreen(
    hasPendingPush: Boolean,
    onUnauthenticated: (guestRemembered: Boolean) -> Unit,
    enterHomeScreen: () -> Unit,
    onUpdateRequired: () -> Unit,
) {
    val viewModel = hiltViewModel<SplashViewModel>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val unauthenticated by rememberUpdatedState(onUnauthenticated)
    val enterHome by rememberUpdatedState(enterHomeScreen)
    val updateRequired by rememberUpdatedState(onUpdateRequired)

    LaunchedEffect(hasPendingPush) {
        if (hasPendingPush) viewModel.notePendingPush()
    }
    LaunchedEffect(viewModel) {
        viewModel.start()
        viewModel.effects.collect { effect ->
            when (effect) {
                SplashEffect.EnterHome -> enterHome()
                is SplashEffect.Unauthenticated -> unauthenticated(effect.guestRemembered)
                SplashEffect.UpdateRequired -> updateRequired()
            }
        }
    }

    // 확인을 기다리는 동안과 안내를 띄운 동안에도 로그인 인트로와 같은 시작 구도를 유지한다.
    BeltSplash(Modifier.fillMaxSize())

    // 뒤로 가기는 안내를 남긴 채 앱을 백그라운드로 보낸다(Android 12+ 첫 화면 뒤로 가기와 같게).
    val toBackground = { context.findActivity()?.moveTaskToBack(true); Unit }
    when (val dialog = state.dialog) {
        // 저장된 로그인은 있는데 서버에 닿지 못함. 로그인 화면으로 보내면 로그아웃된 줄 알고
        // 다른 소셜로 새 계정을 만들 수 있어, 로그인을 지킨 채 다시 시도하게 한다(iOS #367).
        SplashDialog.ConnectionFailed -> ConnectionFailedDialog(onRetry = viewModel::retry, onBack = toBackground)
        is SplashDialog.RecommendedUpdate -> RecommendedUpdateDialog(
            onUpdate = {
                context.openAppStore()
                viewModel.recommendedUpdateTapped()
            },
            onLater = viewModel::recommendedLaterTapped,
            onBack = toBackground,
        )
        null -> Unit
    }
}
