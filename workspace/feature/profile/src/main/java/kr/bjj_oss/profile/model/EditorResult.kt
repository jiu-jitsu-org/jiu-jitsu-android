package kr.bjj_oss.profile.model

/** 편집 화면을 닫을 때의 안내. [message]가 없으면 토스트 없이 닫는다. [categories]는 [message]의 %1$s에 ' · '로 이어 넣을 분류 이름. */
data class EditorResult(val message: Int? = null, val categories: List<Int> = emptyList())
