package kr.bjj_oss.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kr.bjj_oss.login.screen.LoginScreen
import kr.bjj_oss.nickname.screen.NickNameScreen
import kr.bjj_oss.ui.routes.LoginScreen as LoginDestination
import kr.bjj_oss.ui.routes.NickNameScreen as NicknameDestination

/** App composes the two native features while feature:web retains the requesting document. */
@Composable
internal fun WebLoginFlow(padding: PaddingValues, analyticsEntry: String = "web_modal", onFinished: (Boolean) -> Unit) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = LoginDestination, modifier = Modifier.fillMaxSize().padding(padding)) {
        composable<LoginDestination> {
            BackHandler { onFinished(false) }
            LoginScreen(Modifier.fillMaxSize(), analyticsEntry = analyticsEntry, serviceTermsContent = { type, onClose -> ServiceTermsDialog(type, onClose) }, goHome = { onFinished(true) }, onSkip = { onFinished(false) }, goInputNickName = {
                nav.navigate(NicknameDestination(it))
            })
        }
        composable<NicknameDestination> { entry ->
            NickNameScreen(
                modifier = Modifier.fillMaxSize(), padding = PaddingValues(0.dp),
                analyticsEntry = analyticsEntry,
                isMarketingAgree = entry.toRoute<NicknameDestination>().isMarketingAgreed,
                onBackClick = { nav.popBackStack() },
                goHome = { onFinished(true) },
            )
        }
    }
}
