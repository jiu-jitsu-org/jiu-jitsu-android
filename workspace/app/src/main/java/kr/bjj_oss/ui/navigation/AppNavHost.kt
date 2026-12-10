package kr.bjj_oss.ui.navigation

import kotlinx.coroutines.launch
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import kr.bjj_oss.webview.WebMessage
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.dialog
import androidx.compose.ui.window.DialogProperties
import kr.bjj_oss.profile.screen.PublicProfileDestination
import kr.bjj_oss.profile.screen.PublicProfileScreen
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
import kr.bjj_oss.BuildConfig
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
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
    pendingPush: String? = null,
    onPushConsumed: (String) -> Unit = {},
    analyticsObscured: Boolean = false,
    settingsFeedbackPadding: PaddingValues = padding,
) {
    val context = LocalContext.current
    val analytics = (context.applicationContext as kr.bjj_oss.App).analytics
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val screen = when {
        destination == null -> null
        destination.hasRoute(SettingScreen::class) -> "settings"
        destination.hasRoute(AnalyticsDestination::class) -> "settings"
        destination.hasRoute(NotificationDestination::class) -> "notification_settings"
        destination.hasRoute(PublicProfileDestination::class) -> "user_profile"
        destination.hasRoute(ProfileScreen::class) -> "my_profile"
        destination.hasRoute(ModifyProfileScreen::class) -> "my_profile_edit"
        destination.hasRoute(EditNicknameDestination::class) -> "my_profile_edit"
        destination.hasRoute(ModifyAcademyScreen::class) -> "my_profile_edit"
        destination.hasRoute(ModifyMyStyleScreen::class) -> "my_profile_edit"
        destination.hasRoute(CompetitionEditorDestination::class) -> "competition_record_add"
        destination.hasRoute(DocumentDestination::class) -> "policy"
        else -> null
    }
    val document = if (screen == "policy") entry?.toRoute<DocumentDestination>()?.document else null
    val section = when {
        document != null -> document.name.lowercase()
        destination?.hasRoute(EditNicknameDestination::class) == true -> "nickname"
        destination?.hasRoute(ModifyAcademyScreen::class) == true -> "academy"
        destination?.hasRoute(ModifyMyStyleScreen::class) == true -> entry?.toRoute<ModifyMyStyleScreen>()?.styleType
        else -> null
    }
    kr.bjj_oss.ui.ScreenExposure(screen.takeUnless { analyticsObscured }, section, if (document == null) "native" else "webview",
        identity = if (screen == "settings") screen else entry,
    ) {
        val current = entry
        val seen = current?.savedStateHandle?.get<Boolean>("analyticsScreenSeen") == true
        val parameters = if (seen && "from" !in it) it + ("from" to "back") else it
        analytics.record("screen_view", parameters)
        if (!seen && current != null) {
            current.savedStateHandle["analyticsScreenSeen"] = true
            if (screen == "user_profile") analytics.record("profile_view", emptyMap())
            if (screen == "competition_record_add") {
                val args = current.toRoute<CompetitionEditorDestination>()
                if (args.originalIndex < 0) analytics.record("competition_record_start", buildMap {
                    put("from", when {
                        args.webId != null || args.webName != null -> "record"
                        args.groupKey != null -> "division_add"
                        else -> "my_profile"
                    })
                    args.webId?.let { id -> put("competition_id", "comp_$id") }
                })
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
                pendingPush, account, notifications, allowed, enable)
        }
    }
}

@Composable
private fun AppNavigationGraph(
    nav: NavHostController, modifier: Modifier, padding: PaddingValues,
    onStartupAuthenticated: () -> Unit, onProfileHeaderAppearanceChanged: (Boolean) -> Unit,
    pendingPush: String?, account: SettingViewModel, notifications: NotificationViewModel,
    allowed: Boolean?, enable: () -> Unit,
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
                onUnauthenticated = { guestRemembered ->
                    // 초기화는 끝났지만 인증이 없으면 푸시 상세는 게스트 홈에서 연다.
                    // 콘텐츠 안의 로그인 필요 액션은 기존 웹 로그인 계약을 따른다.
                    if (guestRemembered || pendingPush != null) {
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

            composable<SettingScreen> {
                // 기존 설정 목적지를 설정 feature의 화면 진입점에 연결한다.
                SettingRoute(
                    versionName = BuildConfig.VERSION_NAME, versionCode = BuildConfig.VERSION_CODE,
                    supportAddress = BuildConfig.SETTINGS_SUPPORT_EMAIL, model = account,
                    onBack = { nav.popBackStack() },
                    onLogin = { nav.navigate(SettingsLoginDestination) { launchSingleTop = true } },
                    onDocument = openDocument,
                    onAnalytics = { nav.navigate(AnalyticsDestination) { launchSingleTop = true } },
                    onBlocked = {
                        if (webPolicy?.resolveScreenPath("/community/blocked-users") != null)
                            nav.navigate(BlockedUsersDestination) { launchSingleTop = true }
                    },
                    onUpdate = {
                        val url = BuildConfig.SETTINGS_STORE_URL
                        if (url.isNotBlank()) try {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                        } catch (_: android.content.ActivityNotFoundException) { }
                    },
                    onNotifications = { nav.navigate(NotificationDestination) { launchSingleTop = true } },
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
        dialog<SettingsLoginDestination>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) { entry ->
            WebLoginFlow(PaddingValues(), analyticsEntry = "settings", showBeltCrowd = false) { if (nav.currentBackStackEntry === entry) nav.popBackStack() }
        }
        composable<BlockedUsersDestination> { entry ->
            MemberSettingsDetail(account, onGuest = { if (nav.currentBackStackEntry === entry) nav.popBackStack() }) {
                WebContentRoute(padding = padding, initialPath = "/community/blocked-users", onFullscreenChanged = {},
                loginContent = { done -> WebLoginFlow(padding, onFinished = done) },
                active = nav.currentBackStackEntryAsState().value === entry,
                onOpenHomeFeed = nav::openHomeFeed,
                onOpenCompetition = { if (nav.currentBackStackEntry === entry) nav.openCompetitionRecord(it) },
                onOpenProfile = { if (nav.currentBackStackEntry === entry) nav.openAuthorProfile(it) },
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
            ) {
                val loginEntry = it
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
        composable<ProfileCommunityDestination> { entry ->
            val current = nav.currentBackStackEntryAsState().value
            WebContentRoute(padding = padding, modifier = Modifier.fillMaxSize(), initialPath = "/community/me",
                onFullscreenChanged = {}, loginContent = { done -> WebLoginFlow(padding, onFinished = done) },
                active = current === entry,
                onOpenHomeFeed = nav::openHomeFeed,
                onOpenCompetition = { if (nav.currentBackStackEntry === entry) nav.openCompetitionRecord(it) },
                onOpenProfile = { request ->
                    if (nav.currentBackStackEntry === entry) nav.openAuthorProfile(request)
                },
                onCloseInitialSubview = { if (nav.currentBackStackEntry === entry) nav.popBackStack() })
        }
        // Modify Profile
        composable<ModifyProfileScreen> {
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
                onEditCompetition = { index, key -> nav.navigate(CompetitionEditorDestination(index, key)) { launchSingleTop = true } },
                onCommunityClick = { nav.navigate(ProfileCommunityDestination) { launchSingleTop = true } },
                onHeaderAppearanceChanged = onProfileHeaderAppearanceChanged,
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
                onCompleteClick = {
                    if (nav.currentBackStackEntry == backStackEntry) nav.popBackStack()
                },
                onBackClick = {
                    if (nav.currentBackStackEntry == backStackEntry) nav.popBackStack()
                }
            )
        }

    }
}

/** Only the WebView's current parent destination can place a profile above it. */
internal fun NavHostController.openCompetitionRecord(record: WebMessage.OpenCompetitionRecord) {
    navigate(CompetitionEditorDestination(webName = record.name, webYear = record.year, webId = record.competitionId)) { launchSingleTop = true }
}

internal fun NavHostController.openAuthorProfile(request: WebMessage.OpenUserProfile) {
    val destination = currentDestination ?: return
    val webTab = destination.hasRoute(HomeScreen::class) || destination.hasRoute(CompetitionDestination::class)
    if (!webTab && !destination.hasRoute(ProfileCommunityDestination::class) && !destination.hasRoute(BlockedUsersDestination::class)) return
    when {
        !request.isMe -> navigate(PublicProfileDestination(request.userId))
        webTab -> navigate(ModifyProfileScreen)
        else -> navigate(ProfileScreen) { popUpTo(HomeScreen); launchSingleTop = true }
    }
}
