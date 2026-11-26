package kr.bjj_oss.ui.components

/** 도크의 시각적 항목만 정의한다. 목적지/인증/화면 수명은 app에서 조합한다. */
enum class DockTab { Home, Competition, My }

/** 모든 거리는 dp. 웹의 물리 px는 feature 경계에서 변환한다. 관성도 사용자 스크롤이다. */
data class TabRootScroll(val offset: Float, val maxOffset: Float, val isUserScrolling: Boolean)
