package kr.bjj_oss.login.screen

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import kr.bjj_oss.login.LoginViewModel
import kr.bjj_oss.login.R
import kr.bjj_oss.model.AgreementPolicyType
import kr.bjj_oss.login.components.SignUpBottomSheet
import kr.bjj_oss.login.components.SignUpAgreeType
import kr.bjj_oss.login.model.LoginType
import kr.bjj_oss.login.model.SnsLoginSucceedType
import kr.bjj_oss.ui.belt.BeltLogin
import kr.bjj_oss.ui.components.button.PressableButton
import kr.bjj_oss.ui.components.button.PressableTextButton
import kr.bjj_oss.ui.state.UiState
import kr.bjj_oss.ui.theme.AppleBg
import kr.bjj_oss.ui.theme.Color1F1F1F
import kr.bjj_oss.ui.theme.ColorComponents
import kr.bjj_oss.ui.theme.CoolGray75
import kr.bjj_oss.ui.theme.KakaoBg
import kr.bjj_oss.ui.theme.White

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    modifier: Modifier,
    goHome: () -> Unit,
    goInputNickName: (isMarketingAgreed: Boolean) -> Unit,
    serviceTermsContent: @Composable (type: AgreementPolicyType, onClose: () -> Unit) -> Unit,
    onSkip: () -> Unit = goHome,
    showBeltCrowd: Boolean = false,
    analyticsEntry: String = "web_modal",
    // login_start의 reason(사전 "로그인 안내"). 모달을 띄운 이유를 알 때만.
    analyticsReason: String? = null,
) {
    val context = LocalContext.current
    val viewModel = hiltViewModel<LoginViewModel>()
    val recentProvider by viewModel.recentProvider.collectAsStateWithLifecycle(initialValue = null)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var open by rememberSaveable { mutableStateOf(false) }
    // 시트 열림 여부와 열어 본 약관 종류를 저장해 화면 재생성 시 표시 상태를 복원한다.
    // 약관을 읽을 때는 시트를 composition에 유지해 동의 선택이 그대로 남게 한다.
    var serviceTermsType by rememberSaveable { mutableStateOf<AgreementPolicyType?>(null) }

    val policy = serviceTermsType
    val section = if (policy == AgreementPolicyType.Service) "terms" else policy?.name?.lowercase()
    val screenName = when { policy != null -> "policy"; open -> "signup_terms"; else -> "login" }
    // 입구(from)는 로그인 화면에만 싣는다(iOS). 위에 뜬 약관 시트 · 약관이 닫혀 아래 화면이 다시 보이면 back,
    // 아래 화면이 보이면 그 위 화면은 닫힌 것이라 잊는다(다시 열면 처음 보이는 것).
    val shownScreens = remember { mutableMapOf<String, Int>() }
    kr.bjj_oss.ui.ScreenExposure(
        screenName, section, if (policy == null) "native" else "webview",
        analyticsEntry.takeIf { screenName == "login" },
    ) { parameters ->
        val level = when (parameters["screen_name"]) { "login" -> 0; "signup_terms" -> 1; else -> 2 }
        shownScreens.entries.removeAll { it.value > level }
        val key = "${parameters["screen_name"]}/${parameters["section"].orEmpty()}"
        val shownAgain = shownScreens.put(key, level) != null && parameters["from"] != "resume"
        viewModel.recordScreen(if (shownAgain) parameters + ("from" to "back") else parameters)
    }

    DisposableEffect(viewModel) {
        viewModel.enterLogin(open)
        onDispose { viewModel.leaveScreen() }
    }
    val loading = viewModel.loginUiState is UiState.Loading
    LaunchedEffect(viewModel.loginUiState) {
        if (viewModel.loginUiState is UiState.Error) {
            android.widget.Toast.makeText(context, R.string.login_failed, android.widget.Toast.LENGTH_SHORT).show()
            viewModel.consumeError()
        }
        // 로그인 성공은 가입 시트 열기 또는 홈 이동으로 한 번 처리한다.
        when (viewModel.consumeLoginSuccess()) {
            SnsLoginSucceedType.SIGN_UP -> open = true
            SnsLoginSucceedType.SIGN_IN -> {
                if (viewModel.restoredAccount) android.widget.Toast.makeText(context, R.string.login_account_restored,
                    android.widget.Toast.LENGTH_SHORT).show()
                open = false
                goHome()
            }
            null -> Unit
        }
    }

    // 독립 화면과 웹 로그인은 버튼 동작과 스크롤 상태를 공유하고 배치와 대비만 각 화면에 맞춘다.
    // 버튼은 높이 하한을 두고 내용에 따라 늘어날 수 있게 한다. 시트보다 높아지면 스크롤한다.
    val scrollState = rememberScrollState()
    val buttons: @Composable (Modifier, Dp, Dp, Dp) -> Unit = {
            contentModifier, horizontalPadding, topPadding, bottomPadding ->

        val skipColor = androidx.compose.ui.graphics.Color(0xff83868f)
        Column(
            modifier = contentModifier
                .verticalScroll(scrollState)
                .padding(start = horizontalPadding, end = horizontalPadding, top = topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // TODO: Apple 기존 회원 로그인과 신규 회원 가입을 검증한 뒤 표시 목록에 APPLE을 추가한다.
            listOf(LoginType.KAKAO_ACCOUNT, LoginType.GOOGLE).forEach { provider ->
                val (label, icon, background) = when (provider) {
                    LoginType.KAKAO_ACCOUNT -> Triple(R.string.login_kakao, R.drawable.ic_login_kakao, KakaoBg)
                    LoginType.GOOGLE -> Triple(R.string.login_google, R.drawable.ic_login_google, White)
                    LoginType.APPLE -> Triple(R.string.login_apple, R.drawable.ic_login_apple, AppleBg)
                }
                val active = loading && viewModel.loginType == provider
                val foreground = if (provider == LoginType.APPLE) White else Color1F1F1F
                val recent = recentProvider.equals(provider.type, true)
                val status = when {
                    active -> stringResource(R.string.login_loading)
                    recent -> stringResource(R.string.login_recent)
                    else -> null
                }
                Box {
                    PressableButton(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .semantics { if (status != null) stateDescription = status }
                            .alpha(if (loading && !active) 0.35f else 1f)
                            .then(if (provider == LoginType.GOOGLE) Modifier.border(1.dp, CoolGray75, RoundedCornerShape(12.dp)) else Modifier),
                        text = stringResource(label),
                        enabled = !loading,
                        enabledBgColor = background, pressedBgColor = background, disabledBgColor = background,
                        enableTextColor = foreground, pressedTextColor = foreground, disabledTextColor = foreground,
                        roundedCorner = 12.dp,
                        leadingIcon = {
                            if (active) CircularProgressIndicator(Modifier.size(22.dp), color = foreground, strokeWidth = 2.dp)
                            else Image(painterResource(icon), null, Modifier.size(22.dp))
                        },
                        onClick = { viewModel.startSnsLogin(context, provider, analyticsEntry, analyticsReason) },
                    )
                    if (recent) Surface(
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = (-11).dp).clearAndSetSemantics {},
                        shape = RoundedCornerShape(50), color = androidx.compose.ui.graphics.Color(0xff0091ff),
                        border = androidx.compose.foundation.BorderStroke(2.dp, White)
                    ) {
                        Text(stringResource(R.string.login_recent), Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                            color = White, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            // Skip
            PressableTextButton(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .fillMaxWidth(),
                text = stringResource(R.string.login_skip),
                pressedTextColor = skipColor,
                enableTextColor = skipColor,
                disabledTextColor = skipColor,
                enabled = !loading,
                onClick = {
                    if (analyticsEntry == "launch") viewModel.recordGuestStart()
                    onSkip()
                }
            )
        }
    }
    Box(modifier.fillMaxWidth().fillMaxHeight()) {
        if (showBeltCrowd) {
            // 장면이 측정한 하단 여백을 시트 안에 적용한다. 인증 상태와 약관 표시는 로그인 화면이 맡는다.
            BeltLogin(Modifier.matchParentSize()) { bottomPadding ->
                buttons(Modifier.fillMaxWidth(), 35.dp, 28.dp, bottomPadding)
            }
        } else {
            // 벨트 장면을 생략하는 화면은 기존 컨테이너에서 버튼의 최대 폭과 시스템 바 여백을 정한다.
            kr.bjj_oss.ui.belt.FoldAwarePane(Modifier.matchParentSize()) {
                buttons(
                    Modifier.fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.systemBars)
                        .wrapContentWidth(Alignment.CenterHorizontally)
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    35.dp, 35.dp, 50.dp,
                )
            }
        }

        if (kr.bjj_oss.login.BuildConfig.DEBUG) {
            androidx.compose.material3.TextButton(
                modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.systemBars),
                enabled = !loading, onClick = viewModel::startKakaoTestLogin
            ) { Text(stringResource(R.string.login_kakao_test)) }
        }
    }

    if (open) {
        ModalBottomSheet(
            containerColor = ColorComponents.BottomSheet.Selected.Container.Background,
            contentColor = ColorComponents.BottomSheet.Selected.Container.Title,
            scrimColor = ColorComponents.BottomSheet.Selected.Container.Scrim,
            sheetState = sheetState,
            onDismissRequest = {
                serviceTermsType = null
                open = false
                viewModel.dismissSignup()
            },
            shape = RoundedCornerShape(topStart = 25.dp, topEnd = 25.dp),
            dragHandle = null,
        ) {
            SignUpBottomSheet(previousProvider = recentProvider?.takeUnless { it.equals(viewModel.loginType.type, true) },
                onServiceTermsClick = { type -> serviceTermsType = type }) { agreeList ->
                serviceTermsType = null
                open = false
                // Marketing is optional. Derive the backend flag from the actual selection rather
                // than treating submission of the required agreements as marketing consent.
                goInputNickName(agreeList.contains(SignUpAgreeType.Marketing.code))
            }
        }
    }

    val selectedPolicy = serviceTermsType
    if (open && selectedPolicy != null) {
        // 선택한 약관 종류를 app slot으로 전달하고, 닫을 때만 선택 목적지를 초기화한다.
        serviceTermsContent(selectedPolicy) { serviceTermsType = null }
    }

}
