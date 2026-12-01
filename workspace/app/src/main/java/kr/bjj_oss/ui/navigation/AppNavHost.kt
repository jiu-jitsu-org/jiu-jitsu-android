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
    settingsFeedbackPadding: PaddingValues = padding,
) {
    val context = LocalContext.current
    val account: SettingViewModel = hiltViewModel()
    val notifications: NotificationViewModel = hiltViewModel()
    SettingsHost(account, notifications, settingsFeedbackPadding, onGuestHome = {
        nav.navigate(HomeScreen) { popUpTo(HomeScreen); launchSingleTop = true }
    }, onDeviceGranted = { PushSyncWorker.enqueue(context) }) { allowed, enable ->
        AppNavigationGraph(nav, modifier, padding, onStartupAuthenticated, onProfileHeaderAppearanceChanged,
            pendingPush, account, notifications, allowed, enable)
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
                enterLoginScreen = {
                    // 초기화는 끝났지만 인증이 없으면 푸시 상세는 게스트 홈에서 연다.
                    // 콘텐츠 안의 로그인 필요 액션은 기존 웹 로그인 계약을 따른다.
                    if (pendingPush != null) {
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
            PublicDocumentContent(origin + document.path, BuildConfig.DEBUG,
                onClose = { if (nav.currentBackStackEntry === entry) nav.popBackStack() },
                modifier = Modifier.fillMaxSize().padding(padding))
        }
        dialog<SettingsLoginDestination>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) { entry ->
            WebLoginFlow(PaddingValues()) { if (nav.currentBackStackEntry === entry) nav.popBackStack() }
        }
        composable<BlockedUsersDestination> { entry ->
            MemberSettingsDetail(account, onGuest = { if (nav.currentBackStackEntry === entry) nav.popBackStack() }) {
                WebContentRoute(padding = padding, initialPath = "/community/blocked-users", onFullscreenChanged = {},
                loginContent = { done -> WebLoginFlow(padding, done) },
                active = nav.currentBackStackEntryAsState().value === entry,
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
                LoginScreen(
                    // 독립 로그인 진입점에서 사용한다. 웹 문서 위의 로그인은 기본 화면으로 구성한다.
                    showBeltCrowd = true,
                    serviceTermsContent = { type, onClose -> ServiceTermsDialog(type, onClose) },
                    modifier = modifier,
                    goHome = {
                        nav.navigate(HomeGraph) {
                            popUpTo(LoginGraph) { inclusive = true }

                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    goInputNickName = { isMarketingAgreed ->
                        nav.navigate(NickNameScreen(isMarketingAgreed)) {
                            popUpTo(LoginGraph) { inclusive = true }

                            launchSingleTop = true
                            restoreState = true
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
                goHome = {
                    nav.navigate(HomeGraph) {
                        popUpTo(NickNameScreen(args.isMarketingAgreed)) { inclusive = true }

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
        dialog<CompetitionEditorDestination>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) { entry ->
            val args = entry.toRoute<CompetitionEditorDestination>()
            val dialogView = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.DisposableEffect(dialogView) {
                val window = (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                window?.let {
                    androidx.core.view.WindowCompat.getInsetsController(it, dialogView)
                        .hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
                }
                onDispose { }
            }
            CompetitionInfoScreen(Modifier, PaddingValues(), onCompleteClick = { nav.popBackStack() },
                onBackClick = { nav.popBackStack() }, originalIndex = args.originalIndex, groupKey = args.groupKey,
                onEditFinished = { operation ->
                    nav.popBackStack()
                    operationScope.launch { android.widget.Toast.makeText(context, operation(), android.widget.Toast.LENGTH_SHORT).show() }
                }, webName = args.webName, webYear = args.webYear, webId = args.webId)
        }
        // A full-screen floating destination retains the MY activity WebView and its nested documents.
        dialog<PublicProfileDestination>(dialogProperties = DialogProperties(
            usePlatformDefaultWidth = false, dismissOnClickOutside = false,
        )) { entry ->
            PublicProfileScreen(onBack = {
                if (nav.currentBackStackEntry === entry) nav.popBackStack()
            })
        }
        composable<ProfileCommunityDestination> { entry ->
            val current = nav.currentBackStackEntryAsState().value
            WebContentRoute(padding = padding, modifier = Modifier.fillMaxSize(), initialPath = "/community/me",
                onFullscreenChanged = {}, loginContent = { done -> WebLoginFlow(padding, done) },
                active = current === entry,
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
                    nav.popBackStack()
                },
                onBackClick = {
                    nav.popBackStack()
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
                    nav.popBackStack()
                },
                onBackClick = {
                    nav.popBackStack()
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
