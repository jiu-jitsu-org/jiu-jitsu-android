package kr.bjj_oss.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import kr.bjj_oss.BuildConfig
import kr.bjj_oss.competition.navigation.CompetitionDestination
import kr.bjj_oss.nickname.EditNicknameDestination
import kr.bjj_oss.profile.screen.CompetitionEditorDestination
import kr.bjj_oss.profile.screen.ProfileCommunityDestination
import kr.bjj_oss.profile.screen.ProfileScreen as ProfileTabScreen
import kr.bjj_oss.ui.components.DockTab
import kr.bjj_oss.ui.routes.*
import kr.bjj_oss.web.WebContentRoute

/**
 * NavHost의 개별 destination 밖에서 탭 본문을 보유한다. 탭 이동/상세 push가 본문을 dispose하면
 * WebView의 DOM·스크롤·입력과 MY 목록이 손실되므로 세 화면의 composition을 유지한다.
 * Activity가 소유하며 프로세스 종료 후 DOM 복원까지 보장하지 않는다. 탭은 feature에 의존하지 않는다.
 */
@Composable
fun MainTabHost(
    nav: NavHostController,
    dock: TabDockController,
    rootDestination: Boolean,
    padding: PaddingValues,
    reservedHeight: Dp,
    greetingVisible: Boolean,
    homeScrollToken: Long,
    competitionScrollToken: Long,
    headerRefreshToken: Long,
    onWebFullscreenChanged: (DockTab, Boolean) -> Unit,
    onProfileObscured: (Boolean) -> Unit,
    onProfileHeaderAppearanceChanged: (Boolean) -> Unit,
    onRootTint: (DockTab, androidx.compose.ui.graphics.Color?) -> Unit,
    pendingPush: String?,
    onPushConsumed: (String) -> Unit,
    nativeBackdrop: GraphicsLayer,
) {
    var homeLoaded by remember { mutableStateOf(false) }
    val mounted = remember { mutableStateListOf(DockTab.Home) }
    // 선택 탭은 즉시 mount하고, 홈 로딩(실패 포함)/인사가 끝나면 미방문 탭도 미리 만든다.
    SideEffect {
        if (dock.selected !in mounted) mounted.add(dock.selected)
        if (homeLoaded && !greetingVisible) DockTab.entries.forEach { if (it !in mounted) mounted.add(it) }
    }
    // Android의 루트 Back은 홈으로 돌아간다. 비활성 WebView의 BackHandler는 등록하지 않는다.
    BackHandler(rootDestination && dock.selected != DockTab.Home) { nav.selectMainTab(DockTab.Home) }
    Box(Modifier.fillMaxSize()) {
        DockTab.entries.filter { it in mounted }.forEach { tab ->
            key(tab) {
                val active = rootDestination && dock.selected == tab
                // 투명도만으로는 Compose 클릭 영역이 남는다. 비활성 본문은 그리기/입력 좌표도
                // 창 밖으로 옮기고 접근성을 제거한다. WebView는 별도로 GONE/onPause 처리한다.
                // Modifier 노드 구조도 고정한다. 활성화 때 wrapper를 추가/제거하면 내부
                // rememberLazyListState 등 보존 대상이 재생성될 수 있음을 기기에서 확인했다.
                val visibility = Modifier.graphicsLayer {
                    alpha = if (active) 1f else 0f
                    translationX = if (active) 0f else size.width * 2f
                }.semantics { if (!active) hideFromAccessibility() }
                val nativeRecording = Modifier.drawWithContent {
                    // 실제 네이티브 본문만 기록한다. 형제 WebView가 GONE으로 바뀌기 전의
                    // 전환 프레임까지 GL functor가 섞이지 않도록 Scaffold 전체는 기록하지 않는다.
                    if (tab == DockTab.My && active) {
                        nativeBackdrop.record { this@drawWithContent.drawContent() }
                        drawLayer(nativeBackdrop)
                    } else this@drawWithContent.drawContent()
                }
                Box(Modifier.fillMaxSize().then(visibility).then(nativeRecording)) {
                    when (tab) {
                        DockTab.Home, DockTab.Competition -> {
                            val home = tab == DockTab.Home
                            val destination = if (home) HomeScreen::class else CompetitionDestination::class
                            val homeState = if (home && rootDestination) nav.currentBackStackEntry?.takeIf { it.destination.hasRoute(HomeScreen::class) }?.savedStateHandle else null
                            val feedPath = homeState?.getStateFlow<String?>("homeFeedPath", null)?.collectAsState()?.value
                            WebContentRoute(
                                onRootTint = { onRootTint(tab, it) },
                                onOpenHomeFeed = nav::openHomeFeed,
                                homeFeedRequest = feedPath,
                                onHomeFeedConsumed = { homeState?.set<String?>("homeFeedPath", null) },
                                modifier = Modifier.fillMaxSize(),
                                padding = if (active) padding else WindowInsets.statusBars.asPaddingValues(),
                                initialPath = if (home) "/" else "/competition",
                                useCommunityRoot = home,
                                pullToRefreshEnabled = true,
                                active = active,
                                screenObscured = greetingVisible,
                                selectedTab = dock.selected == tab,
                                dockReservedHeight = reservedHeight,
                                scrollToTopToken = if (home) homeScrollToken else competitionScrollToken,
                                onRootScroll = { dock.scroll(tab, it) },
                                onRootSheetOpen = { dock.sheet(tab, it) },
                                onRootLoadFinished = { if (home) homeLoaded = true },
                                onFullscreenChanged = { onWebFullscreenChanged(tab, it) },
                                loginContent = { done -> WebLoginFlow(padding) { result -> done(result.authenticated) } },
                                onOpenCompetition = { if (nav.currentDestination?.hasRoute(destination) == true) nav.openCompetitionRecord(it) },
                                onOpenProfile = { request, fromScreen ->
                                    if (nav.currentDestination?.hasRoute(destination) == true) {
                                        nav.openAuthorProfile(request, fromScreen)
                                    }
                                },
                                refreshHeaderToken = headerRefreshToken,
                                // 홈과 대회 웹은 탭을 바꿔도 함께 유지되므로 활성 탭 한 곳에만 전달한다.
                                // WebContentRoute는 웹이 준비되고 작성 보호 등이 풀린 뒤 상세를 연다.
                                // 같은 상세가 이미 맨 위에 있으면 그대로 소비하고, 스택이 가득 차면 요청을 남긴다.
                                pushRequest = pendingPush.takeIf { active },
                                onPushConsumed = onPushConsumed,
                            )
                        }
                        DockTab.My -> ProfileTabScreen(
                            modifier = Modifier.fillMaxSize(),
                            // 본문은 도크 뒤까지 그리되 스크롤 끝만 예약한다. 이미 포함한 B를 재가산하지 않는다.
                            padding = PaddingValues(bottom = reservedHeight), active = active,
                            onRootScroll = { dock.scroll(DockTab.My, it) },
                            onRootObscured = onProfileObscured,
                            onAcademyClick = { nav.navigate(ModifyAcademyScreen(it)) },
                            onMyStyleClick = { nav.navigate(ModifyMyStyleScreen(it)) },
                            onCompetitionClick = { nav.navigate(CompetitionEditorDestination()) { launchSingleTop = true } },
                            onNicknameClick = { nav.navigate(EditNicknameDestination(it)) { launchSingleTop = true } },
                            onEditCompetition = { index, key -> nav.navigate(CompetitionEditorDestination(index, key)) { launchSingleTop = true } },
                            onSettingsClick = { nav.navigate(SettingScreen) { launchSingleTop = true } },
                            onCommunityClick = { nav.navigate(ProfileCommunityDestination) { launchSingleTop = true } },
                            onLoginClick = {
                                nav.navigate(LoginGraph) { launchSingleTop = true }
                                // 게스트 MY의 [로그인]은 첫 실행 로그인(launch)과 나눈다(iOS my_profile · my_tab, guest_start 아님).
                                nav.currentBackStackEntry?.savedStateHandle?.apply {
                                    set(LOGIN_ENTRY_KEY, "my_profile")
                                    set(LOGIN_REASON_KEY, "my_tab")
                                }
                            },
                            onHeaderAppearanceChanged = onProfileHeaderAppearanceChanged,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 보류 요청은 `클릭 ID|경로` 형식이다. 같은 대회의 알림을 두 번 눌러도 클릭 ID가 달라
 * 먼저 열린 상세의 소비 콜백이 나중 클릭을 지우지 않는다. 탭 선택에는 구분자 뒤의 경로만 쓴다.
 * 대회 상세는 대회 목록과 같은 웹 스택에 열고, 게시글과 밸런스 상세는 홈 웹 스택에 연다.
 */
internal fun pushTab(request: String): DockTab =
    if (request.substringAfter('|').startsWith("/competition/")) DockTab.Competition else DockTab.Home

/** 목적지만 바꾼다. 탭 화면은 MainTabHost가 유지하고 기존 Android 저장/복원 스택을 재사용한다. */
fun NavHostController.selectMainTab(tab: DockTab) {
    val target: Any = when (tab) {
        DockTab.Home -> HomeScreen
        DockTab.Competition -> CompetitionDestination
        DockTab.My -> ProfileScreen
    }
    navigate(target) {
        popUpTo(HomeScreen) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

internal fun NavHostController.openHomeFeed(path: String) {
    popBackStack<HomeScreen>(inclusive = false)
    getBackStackEntry<HomeScreen>().savedStateHandle["homeFeedPath"] = path
}
