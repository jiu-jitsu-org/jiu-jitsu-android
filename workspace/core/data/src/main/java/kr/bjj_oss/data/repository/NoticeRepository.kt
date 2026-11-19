package kr.bjj_oss.data.repository

import kr.bjj_oss.data.model.dto.request.UpdateNoticeSettingRequest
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

    suspend fun fetchNoticeSetting(): AppResult<NoticeSettingInfo>
    suspend fun updateNoticeSetting(body: UpdateNoticeSettingRequest): AppResult<NoticeSettingInfo>
}
