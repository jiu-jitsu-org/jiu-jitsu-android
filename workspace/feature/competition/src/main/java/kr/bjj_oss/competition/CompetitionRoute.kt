package kr.bjj_oss.competition

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kr.bjj_oss.competition.screen.CompetitionScreen

/**
 * 대회 기능의 공개 진입점. 현재 요구사항은 빈 화면이므로 ViewModel/가짜 데이터/통신을 만들지 않는다.
 * 실제 개발 시 여기에서 상태 수집과 탐색 콜백을 연결하고 Screen은 렌더링만 담당한다.
 */
@Composable
fun CompetitionRoute(modifier: Modifier = Modifier) = CompetitionScreen(modifier)
