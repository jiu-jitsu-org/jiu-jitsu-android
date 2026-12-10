package kr.bjj_oss.profile.model

/**
 * 마이 스타일 편집 단계(0 포지션 · 1 기술 · 2 서브미션) ↔ 화면 기록 · `profile_edit`의 section(iOS ProfileSection).
 * 편집 화면과 ViewModel이 이 한 곳을 같이 쓰고, 앱의 화면 기록은 화면이 알린 값(onSectionChanged)만 쓴다.
 */
internal object MyStyleSection {
    private val sections = listOf("position", "technique", "submission")

    /** 단계 번호의 section. 범위 밖은 가까운 단계로. */
    fun of(page: Int): String = sections[page.coerceIn(0, sections.lastIndex)]

    /** 편집 화면을 열 때의 단계. [styleType]이 단계 이름이 아니면(첫 설정 all 등) 첫 단계. */
    fun initialPage(styleType: String?): Int = sections.indexOf(styleType).coerceAtLeast(0)

    /** 편집 화면을 열 때의 section(프로필 응답을 받기 전). */
    fun initial(styleType: String?): String = of(initialPage(styleType))
}
