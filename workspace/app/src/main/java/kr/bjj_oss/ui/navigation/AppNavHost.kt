package kr.bjj_oss.ui.navigation

import kotlinx.coroutines.launch
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import kr.bjj_oss.webview.WebMessage
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.dialog
import androidx.compose.ui.window.DialogProperties
import kr.bjj_oss.profile.screen.PublicProfileDestination
import kr.bjj_oss.profile.screen.PublicProfileScreen
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.LocalOwnersProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import androidx.navigation.toRoute
import kr.bjj_oss.login.screen.LoginScreen
import kr.bjj_oss.nickname.EditNicknameDestination
import kr.bjj_oss.competition.navigation.CompetitionDestination
import kr.bjj_oss.profile.screen.CompetitionEditorDestination
import kr.bjj_oss.profile.screen.ProfileCommunityDestination
import kr.bjj_oss.nickname.screen.NickNameScreen
import kr.bjj_oss.profile.screen.ModifyAcademyScreen
import kr.bjj_oss.profile.screen.ModifyProfileScreen
import kr.bjj_oss.profile.screen.CompetitionInfoScreen
import kr.bjj_oss.profile.screen.ModifyMyStyleScreen
import kr.bjj_oss.openSettingsStore
import kr.bjj_oss.BuildConfig
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kr.bjj_oss.setting.*
import kr.bjj_oss.setting.viewmodel.NotificationViewModel
import kr.bjj_oss.setting.viewmodel.SettingViewModel
import kr.bjj_oss.push.PushSyncWorker
import kr.bjj_oss.web.PublicDocumentContent
import kr.bjj_oss.webview.WebUrlPolicy
import kr.bjj_oss.setting.NotificationRoute
import kr.bjj_oss.setting.NotificationDestination
import kr.bjj_oss.web.WebContentRoute
import kr.bjj_oss.ui.screen.SplashScreen
import kr.bjj_oss.ui.components.DockTab
import kr.bjj_oss.ui.routes.SettingScreen
import kr.bjj_oss.ui.routes.HomeGraph
import kr.bjj_oss.ui.routes.LoginGraph
import kr.bjj_oss.ui.routes.LoginScreen
import kr.bjj_oss.ui.routes.ModifyAcademyScreen
import kr.bjj_oss.ui.routes.ModifyMyStyleScreen
import kr.bjj_oss.ui.routes.ModifyProfileScreen
import kr.bjj_oss.ui.routes.NickNameScreen
import kr.bjj_oss.ui.routes.ProfileScreen
import kr.bjj_oss.ui.routes.HomeScreen
import kr.bjj_oss.ui.routes.SplashScreen

@Composable
fun AppNavHost(
    nav: NavHostController,
    modifier: Modifier,
    padding: PaddingValues,
    onStartupAuthenticated: () -> Unit,
    onProfileHeaderAppearanceChanged: (Boolean) -> Unit,
    onStartupLinkExpired: () -> Unit,
    pendingPush: String? = null,
    onPushConsumed: (String) -> Unit = {},
    analyticsObscured: Boolean = false,
    settingsFeedbackPadding: PaddingValues = padding,
) {
    val context = LocalContext.current
    val analytics: NavigationAnalyticsViewModel = hiltViewModel()
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val screen = when {
        destination == null -> null
        destination.hasRoute(SettingScreen::class) -> "settings"
        destination.hasRoute(AnalyticsDestination::class) -> "settings"
        destination.hasRoute(NotificationDestination::class) -> "notification_settings"
        destination.hasRoute(PublicProfileDestination::class) -> "user_profile"
        destination.hasRoute(ProfileScreen::class) -> "my_profile"
        // 홈 · 웹에서 연 내 프로필도 MY 화면 그대로다(iOS 홈에 쌓인 MY와 같음).
        destination.hasRoute(ModifyProfileScreen::class) -> "my_profile"
        destination.hasRoute(EditNicknameDestination::class) -> "my_profile_edit"
        destination.hasRoute(ModifyAcademyScreen::class) -> "my_profile_edit"
        destination.hasRoute(ModifyMyStyleScreen::class) -> "my_profile_edit"
        destination.hasRoute(CompetitionEditorDestination::class) -> "competition_record_add"
        destination.hasRoute(DocumentDestination::class) -> "policy"
        else -> null
    }
    val document = if (screen == "policy") entry?.toRoute<DocumentDestination>()?.document else null
    val styleSection = remember(entry) {
        entry?.takeIf { it.destination.hasRoute(ModifyMyStyleScreen::class) }?.savedStateHandle?.getStateFlow<String?>(STYLE_SECTION_KEY, null)
    }?.collectAsState()?.value
    val section = when {
        document == SettingDocument.CommunityGuidelines -> "guidelines"
        document != null -> document.name.lowercase()
        destination?.hasRoute(EditNicknameDestination::class) == true -> "nickname"
        destination?.hasRoute(ModifyAcademyScreen::class) == true -> "academy"
        // 마이 스타일은 보이는 단계(포지션 · 기술 · 서브미션)가 section이다. 첫 설정(all)은 단계마다 바뀐다(iOS styleSection).
        // 화면이 첫 프레임부터 알린다(onSectionChanged). 알리기 전 한 프레임은 비어 있고 ScreenExposure가 0.5초 대기를 다시 시작한다.
        destination?.hasRoute(ModifyMyStyleScreen::class) == true -> styleSection
        else -> null
    }
    // 홈 · 웹에서 연 MY(편집 목적지)의 시트 · 축하 화면도 MY 탭처럼 MY 기록을 가린다(시트는 ProfileScreen이 남긴다).
    var obscuredProfileEntry by remember { mutableStateOf<NavBackStackEntry?>(null) }
    // 다른 탭에서 MY 탭으로 다시 들어오면 tab_bar(iOS isTabSwitch). 웹 탭끼리는 WebContentRoute가 가른다.
    val previousDestination = remember { arrayOfNulls<NavDestination>(1) }
    var enteredFromTab by remember(entry) {
        val previous = previousDestination[0]
        mutableStateOf(destination?.hasRoute(ProfileScreen::class) == true && previous != null &&
            (previous.hasRoute(HomeScreen::class) || previous.hasRoute(CompetitionDestination::class)))
    }
    SideEffect { previousDestination[0] = destination }
    val obscured = analyticsObscured || (entry != null && obscuredProfileEntry === entry)
    kr.bjj_oss.ui.ScreenExposure(screen.takeUnless { obscured }, section, if (document == null) "native" else "webview",
        identity = if (screen == "settings") screen else entry,
    ) {
        val current = entry
        // 한 목적지 안에서 section이 바뀌면(마이 스타일 단계) 새 화면이다. 돌아간 단계는 다시 보임(back).
        val seenKey = "analyticsScreenSeen" + (it["section"]?.let { value -> ":$value" } ?: "")
        val seenOwner = if (current?.destination?.hasRoute(AnalyticsDestination::class) == true) {
            nav.previousBackStackEntry?.takeIf { it.destination.hasRoute(SettingScreen::class) } ?: current
        } else current
        val seen = seenOwner?.savedStateHandle?.get<Boolean>(seenKey) == true
        val parameters = if (seen && "from" !in it) it + ("from" to if (enteredFromTab) "tab_bar" else "back") else it
        analytics.recordScreen(parameters)
        enteredFromTab = false
        // 게스트 MY 탭의 로그인 안내(iOS logMyTabLoginPrompt). 새로 보일 때만 — 다시 보임 · 앱 복귀는 뺀다.
        if (screen == "my_profile" && current?.destination?.hasRoute(ProfileScreen::class) == true &&
            parameters["from"] != "back" && parameters["from"] != "resume" && analytics.guest.value == true) {
            analytics.recordMyTabLoginPrompt()
        }
        if (!seen && current != null) {
            seenOwner?.savedStateHandle?.set(seenKey, true)
            // screen은 구성 때 값이고 current는 지금 값이다. 0.5초 시점에 목적지가 막 바뀌었으면 다른 entry의 인자를 읽지 않는다.
            if (screen == "user_profile" && current.destination.hasRoute(PublicProfileDestination::class)) {
                analytics.recordProfileView(current.toRoute<PublicProfileDestination>().from)
            }
            if (screen == "competition_record_add") {
                val args = current.toRoute<CompetitionEditorDestination>()
                args.startParameters()?.let(analytics::recordCompetitionRecordStart)
            }
        }
    }
    val account: SettingViewModel = hiltViewModel()
    val notifications: NotificationViewModel = hiltViewModel()
    SettingsHost(account, notifications, settingsFeedbackPadding, onGuestHome = {
        nav.navigate(HomeScreen) { popUpTo(HomeScreen); launchSingleTop = true }
    }, onDeviceGranted = { PushSyncWorker.enqueue(context) }) { allowed, enable ->
        kr.bjj_oss.profile.screen.AcademyFeedbackHost(padding) {
            AppNavigationGraph(nav, modifier, padding, onStartupAuthenticated, onProfileHeaderAppearanceChanged,
                onStartupLinkExpired, pendingPush, account, notifications, allowed, enable,
                onProfileObscured = { profileEntry, value ->
                    obscuredProfileEntry = if (value) profileEntry else obscuredProfileEntry.takeUnless { it === profileEntry }
                })
        }
    }
}

@Composable
private fun AppNavigationGraph(
    nav: NavHostController, modifier: Modifier, padding: PaddingValues,
    onStartupAuthenticated: () -> Unit, onProfileHeaderAppearanceChanged: (Boolean) -> Unit,
    onStartupLinkExpired: () -> Unit, pendingPush: String?, account: SettingViewModel, notifications: NotificationViewModel,
    allowed: Boolean?, enable: () -> Unit,
    onProfileObscured: (NavBackStackEntry, Boolean) -> Unit,
) {
    val context = LocalContext.current
    // 스플래시가 백 스택에서 제거되어도 프로필 요청은 루트 화면의 수명을 따른다.
    val startupProfile = hiltViewModel<kr.bjj_oss.ui.StartupProfileViewModel>()
    val operationScope = androidx.compose.runtime.rememberCoroutineScope()
    val origin = BuildConfig.OSS_WEB_ORIGIN.trimEnd('/')
    val webPolicy = androidx.compose.runtime.remember(origin) { runCatching { WebUrlPolicy(origin, BuildConfig.DEBUG) }.getOrNull() }
    val openDocument: (SettingDocument) -> Unit = { document ->
        if (webPolicy != null) nav.navigate(DocumentDestination(document)) { launchSingleTop = true }
    }
    NavHost(
        navController = nav,
        startDestination = SplashScreen,
        modifier = modifier,
    ) {
        // Belt Crowd가 시작 화면의 브랜딩에서 이어지므로 스플래시에는 기본 퇴장 페이드를 적용하지 않는다.
        composable<SplashScreen>(exitTransition = { ExitTransition.None }) {
            SplashScreen(
                onUnauthenticated = { guestRemembered, expired ->
                    // 초기화는 끝났지만 인증이 없으면 푸시 상세는 게스트 홈에서 연다.
                    // 콘텐츠 안의 로그인 필요 액션은 기존 웹 로그인 계약을 따른다.
                    if (guestRemembered || pendingPush != null) {
                        // 푸시로 열 콘텐츠가 있으면 게스트 홈에서 이동을 이어가고 앱 루트가 만료 알럿을 표시한다.
                        if (expired) onStartupLinkExpired()
                        nav.navigate(HomeGraph) {
                            popUpTo(SplashScreen) { inclusive = true }
                            launchSingleTop = true
                        }
                    } else {
                        nav.navigate(LoginGraph) {
                            popUpTo(SplashScreen) { inclusive = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                        if (expired) nav.currentBackStackEntry?.savedStateHandle?.set(EXPIRED_NOTICE_KEY, true)
                    }
                },
                enterHomeScreen = {
                    // 시작 화면이 현재 목적지일 때만 인사를 예약한다. 홈은 즉시 구성하고
                    // 화면 전체를 덮는 인사 전환은 앱 루트가 맡는다.
                    if (nav.currentDestination?.hasRoute(SplashScreen::class) == true) {
                        if (pendingPush == null) onStartupAuthenticated()
                        nav.navigate(HomeGraph) {
                            popUpTo(SplashScreen) { inclusive = true }

                            launchSingleTop = true
                            restoreState = true
                        }
                        startupProfile.refresh()
                    }
                }
            )
        }
        // Home
        navigation<HomeGraph>(startDestination = HomeScreen) {
            // 실제 탭 본문은 MainTabHost에서 한 번 생성해 유지한다. NavHost는 목적지/상세 스택만 소유한다.
            // 루트 목적지 전환에는 본문 페이드를 적용하지 않는다(도크의 선택 캡슐만 애니메이션).
            composable<ProfileScreen>(enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None }) { }
            composable<CompetitionDestination>(
                enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
            ) { }
            composable<HomeScreen>(enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None }) { }

            composable<SettingScreen> { entry ->
                // 로그아웃 · 탈퇴 뒤 홈으로 가는 동안 설정은 페이드로 사라지며 아직 눌린다.
                // 그 사이 누름이 홈을 꺼내거나 다른 화면을 열지 않게 현재 화면일 때만 처리한다.
                val current = { nav.currentBackStackEntry === entry }
                // 기존 설정 목적지를 설정 feature의 화면 진입점에 연결한다.
                SettingRoute(
                    versionName = BuildConfig.VERSION_NAME, versionCode = BuildConfig.VERSION_CODE,
                    supportAddress = BuildConfig.SETTINGS_SUPPORT_EMAIL, model = account,
                    onBack = { if (current()) nav.popBackStack() },
                    onLogin = { if (current()) nav.navigate(SettingsLoginDestination) { launchSingleTop = true } },
                    onDocument = { if (current()) openDocument(it) },
                    onAnalytics = { if (current()) nav.navigate(AnalyticsDestination) { launchSingleTop = true } },
                    onBlocked = {
                        if (current() && webPolicy?.resolveScreenPath("/community/blocked-users") != null)
                            nav.navigate(BlockedUsersDestination) { launchSingleTop = true }
                    },
                    onUpdate = { if (current()) context.openSettingsStore() },
                    onNotifications = { if (current()) nav.navigate(NotificationDestination) { launchSingleTop = true } },
                    padding = padding,
                )
            }
        }
        // A detail destination outside HomeGraph hides the bottom tabs and preserves Settings below it.
        composable<NotificationDestination> { entry ->
            MemberSettingsDetail(account, onGuest = { if (nav.currentBackStackEntry === entry) nav.popBackStack() }) {
                NotificationRoute(
                    model = notifications, allowed = allowed, onEnable = enable,
                    onBack = { nav.popBackStack() }, padding = padding,
                )
            }
        }
        composable<AnalyticsDestination> {
            AnalyticsRoute(account, { openDocument(SettingDocument.Privacy) }, { nav.popBackStack() }, padding)
        }
        composable<DocumentDestination> { entry ->
            val document = entry.toRoute<DocumentDestination>().document
            val path = when (document) {
                SettingDocument.Notices -> BuildConfig.NOTICES_PATH
                SettingDocument.Terms -> BuildConfig.SERVICE_TERMS_PATH
                SettingDocument.Privacy -> BuildConfig.PRIVACY_POLICY
                SettingDocument.Marketing -> BuildConfig.MARKETING_POLICY
                SettingDocument.CommunityGuidelines -> BuildConfig.COMMUNITY_GUIDELINES_PATH
            }
            PublicDocumentContent(path.takeIf { it.isNotBlank() }?.let { origin + "/" + it.trimStart('/') }, BuildConfig.DEBUG,
                onClose = { if (nav.currentBackStackEntry === entry) nav.popBackStack() },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding))
        }
        // MY 로그인은 별도 Window에 뜬다. 배경은 시스템 바 뒤까지 그리고,
        // 버튼의 안전 여백은 BeltLogin이 실제 창의 inset으로 계산하도록 맡긴다.
        dialog<MyLoginDestination>(
            dialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) { entry ->
            WebLoginFlow(
                padding = PaddingValues(),
                analyticsEntry = "my_profile",
                analyticsReason = "my_tab",
                showBeltCrowd = true,
            ) { result ->
                // 뒤늦은 인증 콜백이 이미 닫힌 로그인 창 아래의 MY 화면까지 꺼내지 않도록 한다.
                if (nav.currentBackStackEntry === entry) {
                    // 기존 회원은 창만 닫으면 세션을 관찰하는 MY가 내 프로필을 표시한다.
                    // 둘러보기와 가입 취소도 같은 위치로 복귀하며 게스트 상태를 유지한다.
                    nav.popBackStack()
                    // 닉네임까지 등록한 신규 회원만 홈에서 시작한다. 로그인 창은 탭 복원 대상에서 제외한다.
                    if (result == LoginFlowResult.SignedUp) nav.selectMainTab(DockTab.Home)
                }
            }
        }
        // 외부 인증 Activity가 앱을 가려도 로그인 요청을 소유한 화면 구성을 유지한다.
        composable<SettingsLoginDestination> { entry ->
            WebLoginFlow(PaddingValues(), analyticsEntry = "settings", analyticsReason = "my_tab") { result ->
                if (nav.currentBackStackEntry === entry) {
                    val fromSettings = nav.previousBackStackEntry?.destination?.hasRoute(SettingScreen::class) == true
                    if (result.authenticated && fromSettings) {
                        nav.popBackStack<SettingScreen>(inclusive = true)
                    } else {
                        // 취소하거나 세션 만료 안내에서 시작한 경우 로그인 목적지만 닫는다.
                        nav.popBackStack()
                    }
                    if (result == LoginFlowResult.SignedUp) nav.selectMainTab(DockTab.Home)
                }
            }
        }
        composable<BlockedUsersDestination> { entry ->
            MemberSettingsDetail(account, onGuest = { if (nav.currentBackStackEntry === entry) nav.popBackStack() }) {
                WebContentRoute(padding = padding, initialPath = "/community/blocked-users", onFullscreenChanged = {},
                loginContent = { done -> WebLoginFlow(padding) { result -> done(result.authenticated) } },
                active = nav.currentBackStackEntryAsState().value === entry,
                onOpenHomeFeed = nav::openHomeFeed,
                onOpenCompetition = { if (nav.currentBackStackEntry === entry) nav.openCompetitionRecord(it) },
                onOpenProfile = { request, fromScreen -> if (nav.currentBackStackEntry === entry) nav.openAuthorProfile(request, fromScreen) },
                onCloseInitialSubview = { if (nav.currentBackStackEntry === entry) nav.popBackStack() })
            }
        }
        // Login
        navigation<LoginGraph>(startDestination = LoginScreen) {
            composable<LoginScreen>(
                enterTransition = {
                    // 스플래시와 같은 시작 배치에서 로그인 자체의 인트로가 이어진다.
                    if (initialState.destination.hasRoute(SplashScreen::class)) EnterTransition.None else null
                },
            ) { loginEntry ->
                // 만료로 진입한 로그인 목적지에만 표시 요청이 있다. 토스트를 띄우기 전에 요청을
                // 소비해 화면 회전이나 다른 화면에서 돌아온 경우에도 같은 안내가 반복되지 않게 한다.
                androidx.compose.runtime.LaunchedEffect(loginEntry) {
                    if (loginEntry.savedStateHandle.remove<Boolean>(EXPIRED_NOTICE_KEY) == true) {
                        val message = context.getString(kr.bjj_oss.R.string.session_expired_toast,
                            context.getString(kr.bjj_oss.R.string.session_expired_title),
                            context.getString(kr.bjj_oss.R.string.session_expired_message))
                        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
                val login = hiltViewModel<kr.bjj_oss.login.LoginViewModel>()
                val goHome: () -> Unit = {
                    nav.navigate(HomeGraph) {
                        popUpTo(LoginGraph) { inclusive = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                LoginScreen(
                    analyticsEntry = "launch",
                    showBeltCrowd = true,
                    serviceTermsContent = { type, onClose -> ServiceTermsDialog(type, onClose) },
                    modifier = modifier,
                    goHome = goHome,
                    onSkip = {
                        operationScope.launch {
                            try {
                                login.rememberGuestBrowse()
                            } catch (_: java.io.IOException) {
                                // 저장 실패 시에도 이번 실행에서는 게스트 홈을 연다.
                            }
                            if (nav.currentBackStackEntry === loginEntry) goHome()
                        }
                    },
                    goInputNickName = { isMarketingAgreed ->
                        nav.navigate(NickNameScreen(isMarketingAgreed)) {
                            launchSingleTop = true
                        }
                    },
                )
            }
        }
        // NickName
        composable<NickNameScreen> { backStackEntry ->
            val args = backStackEntry.toRoute<NickNameScreen>()
            NickNameScreen(
                modifier = modifier,
                padding = padding,
                isMarketingAgree = args.isMarketingAgreed,
                analyticsEntry = "launch",
                onBackClick = { nav.popBackStack() },
                goHome = {
                    nav.navigate(HomeGraph) {
                        popUpTo(LoginGraph) { inclusive = true }

                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
        composable<EditNicknameDestination> { entry ->
            val args = entry.toRoute<EditNicknameDestination>()
            NickNameScreen(modifier, padding, isMarketingAgree = false, initialNickname = args.nickname,
                goHome = { nav.popBackStack() }, onBackClick = { nav.popBackStack() })
        }
        composable<CompetitionEditorDestination> { entry ->
            val args = entry.toRoute<CompetitionEditorDestination>()
            CompetitionInfoScreen(Modifier, padding, onCompleteClick = { nav.popBackStack() },
                onBackClick = { nav.popBackStack() }, originalIndex = args.originalIndex, groupKey = args.groupKey,
                onEditFinished = { operation ->
                    operationScope.launch {
                        val message = operation()
                        if (message == kr.bjj_oss.profile.R.string.profile_competition_deleted ||
                            message == kr.bjj_oss.profile.R.string.profile_competition_updated) {
                            if (nav.currentBackStackEntry == entry) nav.popBackStack()
                            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }, webName = args.webName, webYear = args.webYear, webId = args.webId)
        }
        composable<PublicProfileDestination> { entry ->
            PublicProfileScreen(
                onBack = { if (nav.currentBackStackEntry === entry) nav.popBackStack() },
            )
        }
        // 목적지는 뒤로 가기와 화면 수명을 소유한다. 실제 웹 본문은 아래 형제 호스트가 그린다.
        composable<ProfileCommunityDestination> {}
        // Modify Profile
        composable<ModifyProfileScreen> { profileEntry ->
            ModifyProfileScreen(
                modifier = modifier,
                padding = padding,
                onAcademyClick = { academyName ->
                    nav.navigate(ModifyAcademyScreen(academyName))
                },
                onMyStyleClick = { screenName ->
                    nav.navigate(ModifyMyStyleScreen(screenName))
                },
                onBackClick = { nav.popBackStack() },
                onNicknameClick = { nav.navigate(EditNicknameDestination(it)) { launchSingleTop = true } },
                onCompetitionClick = { nav.navigate(CompetitionEditorDestination()) { launchSingleTop = true } },
                onEditCompetition = { destination -> nav.navigate(destination) { launchSingleTop = true } },
                onCommunityClick = { nav.navigate(ProfileCommunityDestination) { launchSingleTop = true } },
                onHeaderAppearanceChanged = onProfileHeaderAppearanceChanged,
                onRootObscured = { onProfileObscured(profileEntry, it) },
            )
        }
        // Modify Profile Academy
        composable<ModifyAcademyScreen> { backStackEntry ->
            val args = backStackEntry.toRoute<ModifyAcademyScreen>()
            ModifyAcademyScreen(
                modifier = modifier,
                padding = padding,
                academyName = args.academyName,
                onCompleted = {
                    if (nav.currentBackStackEntry == backStackEntry) nav.popBackStack()
                },
                onBackClick = {
                    if (nav.currentBackStackEntry == backStackEntry) nav.popBackStack()
                }
            )
        }
        // Modify My Style
        composable<ModifyMyStyleScreen> { backStackEntry ->
            val args = backStackEntry.toRoute<ModifyMyStyleScreen>()
            ModifyMyStyleScreen(
                modifier = modifier,
                padding = padding,
                type = args.styleType,
                onSectionChanged = { backStackEntry.savedStateHandle[STYLE_SECTION_KEY] = it },
                onCompleteClick = {
                    if (nav.currentBackStackEntry == backStackEntry) nav.popBackStack()
                },
                onBackClick = {
                    if (nav.currentBackStackEntry == backStackEntry) nav.popBackStack()
                }
            )
        }

    }
    ProfileCommunityHost(nav, modifier, padding)
}

/**
 * 공개 프로필이나 기록 입력을 push하면 NavHost는 이전 목적지의 본문을 composition에서 제거한다.
 * 커뮤니티 웹은 각 entry가 스택에 머무는 동안 같은 WebView와 이벤트 수집기를 유지해야 한다.
 * 따라서 화면 표시 여부는 현재 entry로, 웹 생성·해제 여부는 ComposeNavigator의 스택으로 정한다.
 */
@Composable
private fun ProfileCommunityHost(
    nav: NavHostController,
    modifier: Modifier,
    padding: PaddingValues,
) {
    val navigator = remember(nav) { nav.navigatorProvider.getNavigator(ComposeNavigator::class.java) }
    val current by nav.currentBackStackEntryAsState()
    val entries by navigator.backStack.collectAsState()
    val stateHolder = rememberSaveableStateHolder()
    entries.filter { it.destination.hasRoute(ProfileCommunityDestination::class) }.forEach { entry ->
        // 같은 경로로 다시 진입해도 별도 웹 스택이다. pop/popUpTo로 이 entry가 빠지면
        // WebContentRoute의 onDispose가 해당 entry의 WebView들을 함께 해제한다.
        key(entry.id) {
            entry.LocalOwnersProvider(stateHolder) {
                val active = current === entry
                // 가려진 동안 WebView는 GONE/onPause 상태이고 BackHandler도 비활성이다.
                // profileEvents 수집기는 계속 살아 있어 차단·기록 저장을 기존 문서에 전달한다.
                WebContentRoute(
                    modifier = modifier.retainedContentVisibility(active),
                    padding = padding,
                    initialPath = "/community/me",
                    active = active,
                    onFullscreenChanged = {},
                    loginContent = { done -> WebLoginFlow(padding) { done(it.authenticated) } },
                    onOpenHomeFeed = { if (nav.currentBackStackEntry === entry) nav.openHomeFeed(it) },
                    onOpenCompetition = { if (nav.currentBackStackEntry === entry) nav.openCompetitionRecord(it) },
                    onOpenProfile = { request, fromScreen ->
                        if (nav.currentBackStackEntry === entry) nav.openAuthorProfile(request, fromScreen)
                    },
                    onCloseInitialSubview = { if (nav.currentBackStackEntry === entry) nav.popBackStack() },
                )
            }
        }
    }
}

@kotlinx.serialization.Serializable
internal data object MyLoginDestination

/** Only the WebView's current parent destination can place a profile above it. */
internal fun CompetitionEditorDestination.startParameters(): Map<String, String>? {
    if (originalIndex >= 0) return null
    return buildMap {
        put("from", when {
            webId != null || webName != null -> "record"
            groupKey != null -> "division_add"
            else -> "my_profile"
        })
        (webId ?: divisionCompetitionId)?.let { put("competition_id", "comp_$it") }
    }
}

internal fun NavHostController.openCompetitionRecord(record: WebMessage.OpenCompetitionRecord) {
    navigate(CompetitionEditorDestination(webName = record.name, webYear = record.year, webId = record.competitionId)) { launchSingleTop = true }
}

/** [fromScreen]: 프로필을 연 웹 화면 이름. 다른 회원 프로필이면 profile_view from으로 목적지에 싣는다. */
internal fun NavHostController.openAuthorProfile(request: WebMessage.OpenUserProfile, fromScreen: String? = null) {
    val destination = currentDestination ?: return
    val source = when {
        destination.hasRoute(HomeScreen::class) -> AuthorProfileSource.Home
        destination.hasRoute(CompetitionDestination::class) -> AuthorProfileSource.Competition
        destination.hasRoute(ProfileCommunityDestination::class) || destination.hasRoute(BlockedUsersDestination::class) -> AuthorProfileSource.MySubview
        else -> return
    }
    when (authorProfileTarget(source, request.isMe)) {
        AuthorProfileTarget.Public -> navigate(PublicProfileDestination(request.userId, profileViewEntry(fromScreen)))
        AuthorProfileTarget.PushMy -> navigate(ModifyProfileScreen)
        AuthorProfileTarget.MyTab -> navigate(ProfileScreen) { popUpTo(HomeScreen); launchSingleTop = true }
    }
}

internal enum class AuthorProfileSource { Home, Competition, MySubview }
internal enum class AuthorProfileTarget { Public, PushMy, MyTab }

/** 본인은 홈 탭에서만 MY를 쌓고, 대회 탭 · MY 하위 화면에서는 MY 탭으로 간다(iOS AppTabFeature). */
internal fun authorProfileTarget(source: AuthorProfileSource, isMe: Boolean): AuthorProfileTarget = when {
    !isMe -> AuthorProfileTarget.Public
    source == AuthorProfileSource.Home -> AuthorProfileTarget.PushMy
    else -> AuthorProfileTarget.MyTab
}

private const val EXPIRED_NOTICE_KEY = "expiredSessionNotice"
private const val STYLE_SECTION_KEY = "analyticsStyleSection"
