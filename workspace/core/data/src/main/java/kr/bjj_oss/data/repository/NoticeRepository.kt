package kr.bjj_oss.data.repository

import kotlinx.coroutines.flow.SharedFlow
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.NoticeSettingInfo
import kotlinx.coroutines.flow.StateFlow

interface NoticeRepository {
    /** 시스템 수신은 무효화 신호만 보내며 표시할 점의 원본은 항상 서버 조회 결과다. */
    val hasUnread: StateFlow<Boolean>
    val unreadInvalidations: StateFlow<Long>
    fun invalidateUnread()
    fun clearUnread()
    suspend fun getNoticeUnreadCnt() : AppResult<Long?>

    val settingChanges: SharedFlow<Unit>
    fun invalidateSetting()

    suspend fun fetchNoticeSetting(): AppResult<NoticeSettingInfo>
    /** 관심 대회 · 밸런스 게임 결과 알림은 include가 true일 때만 보내 다른 기기 · 웹에서 바꾼 값을 덮지 않는다. */
    suspend fun updateNoticeSetting(
        setting: NoticeSettingInfo,
        includeCompetition: Boolean,
        includeBalanceResult: Boolean,
        sessionRevision: Long,
    ): AppResult<NoticeSettingInfo>
}
