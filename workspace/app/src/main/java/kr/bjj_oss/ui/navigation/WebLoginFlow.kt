package kr.bjj_oss.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kr.bjj_oss.login.screen.LoginScreen
import kr.bjj_oss.nickname.screen.NickNameScreen
import kr.bjj_oss.ui.routes.LoginScreen as LoginDestination
import kr.bjj_oss.ui.routes.NickNameScreen as NicknameDestination

internal val LocalWebBeltLoginEntry = staticCompositionLocalOf<MutableState<NavBackStackEntry?>> {
    error("Web login chrome requires an app host")
}

/**
 * 앱 안에서 연 로그인 창의 종료 결과. 설정은 기존 회원과 신규 회원의 도착 탭이 달라 두 성공 결과를 구분한다.
 * 웹은 [authenticated]만 받는다. 로그인·가입 성공 시 요청한 문서에 인증 정보를 전달하고,
 * 둘러보기·뒤로·가입 그만두기 시에는 취소를 전달해 문서가 기다리던 좋아요 등의 동작을 해제한다.
 */
internal enum class LoginFlowResult(val authenticated: Boolean) {
    LoggedIn(true), SignedUp(true), Dismissed(false),
}

/** App composes the two native features while feature:web retains the requesting document. */
@Composable
internal fun WebLoginFlow(
    padding: PaddingValues,
    // 웹 화면이 연 모달은 웹 컨테이너가 알려 준 입구 · 이유를 쓴다(안내 창 · 기록 요청 · 웹이 바로 연 모달).
    analyticsEntry: String = kr.bjj_oss.web.LocalWebLoginEntry.current.from,
    analyticsReason: String? = kr.bjj_oss.web.LocalWebLoginEntry.current.reason,
    showBeltCrowd: Boolean = true,
    onFinished: (LoginFlowResult) -> Unit,
) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = LoginDestination, modifier = Modifier.fillMaxSize()) {
        composable<LoginDestination> { entry ->
            if (showBeltCrowd) {
                val visibleEntry = LocalWebBeltLoginEntry.current
                DisposableEffect(entry, visibleEntry) {
                    visibleEntry.value = entry
                    onDispose { if (visibleEntry.value === entry) visibleEntry.value = null }
                }
            }
            BackHandler { onFinished(LoginFlowResult.Dismissed) }
            LoginScreen(Modifier.fillMaxSize(), showBeltCrowd = showBeltCrowd, analyticsEntry = analyticsEntry, analyticsReason = analyticsReason, serviceTermsContent = { type, onClose -> ServiceTermsDialog(type, onClose) }, goHome = { onFinished(LoginFlowResult.LoggedIn) }, onSkip = { onFinished(LoginFlowResult.Dismissed) }, goInputNickName = {
                nav.navigate(NicknameDestination(it))
            })
        }
        composable<NicknameDestination> { entry ->
            NickNameScreen(
                modifier = Modifier.fillMaxSize(), padding = padding,
                analyticsEntry = analyticsEntry,
                isMarketingAgree = entry.toRoute<NicknameDestination>().isMarketingAgreed,
                onBackClick = { nav.popBackStack() },
                onAbandon = { onFinished(LoginFlowResult.Dismissed) },
                goHome = { onFinished(LoginFlowResult.SignedUp) },
            )
        }
    }
}
