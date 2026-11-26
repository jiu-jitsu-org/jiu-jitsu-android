package kr.bjj_oss.competition.screen

import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * 의도적인 빈 화면. 도크는 app이 overlay로 그리므로 여기서는 하단 바/시스템 inset을 추가하지 않는다.
 * 목록을 구현할 때는 app이 전달하는 고정 예약 높이를 contentPadding으로 적용하고,
 * 루트 스크롤/맨 위로 명령을 홈과 같은 계약으로 연결한다. 데이터 계층은 그때 추가한다.
 */
@Composable
internal fun CompetitionScreen(modifier: Modifier = Modifier) {
    Box(modifier.drawBehind { drawRect(Color(0xFFFAFAFA)) })
}
