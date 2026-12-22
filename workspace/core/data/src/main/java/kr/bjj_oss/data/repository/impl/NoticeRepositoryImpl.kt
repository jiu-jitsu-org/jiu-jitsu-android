package kr.bjj_oss.data.repository.impl

import kr.bjj_oss.data.api.NoticeService
import kr.bjj_oss.data.api.common.mapEnvelope
import kr.bjj_oss.data.api.common.safeApiCall
import kr.bjj_oss.data.model.dto.request.UpdateNoticeSettingRequest
import kr.bjj_oss.data.model.dto.response.toInfo
import kr.bjj_oss.data.repository.NoticeRepository
import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.NoticeSettingInfo
import kr.bjj_oss.model.NoticeUnreadCountInfo
import javax.inject.Inject
import kr.bjj_oss.data.session.SessionLocalDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class NoticeRepositoryImpl @Inject constructor(
    private val noticeService: NoticeService,
    private val sessions: SessionLocalDataSource,
): NoticeRepository {
    private val unread = MutableStateFlow(false)
    private val invalidations = MutableStateFlow(0L)
    override val hasUnread = unread.asStateFlow()
    override val unreadInvalidations = invalidations.asStateFlow()
    override fun invalidateUnread() { invalidations.update { it + 1 } }

    override suspend fun getNoticeUnreadCnt(): AppResult<Long?> {
        val snapshot = sessions.tokenSnapshot()
        if (snapshot.accessToken.isNullOrBlank()) {
            unread.value = false
            return AppResult.Success(0L)
        }
        val result = safeApiCall { noticeService.reqNoticeUnreadCnt() }
            .mapEnvelope { response -> response }
        // 로그아웃/계정 교체 후 도착한 이전 계정 응답은 점 상태에 적용하지 않는다.
        if (sessions.revision.value == snapshot.revision && result is AppResult.Success) {
            unread.value = (result.data ?: 0) > 0
        }
        return result
    }

    /** 세션 변경 때 이전 계정의 점이 새 계정에 잠시 보이지 않게 즉시 비운다. */
    override fun clearUnread() { unread.value = false; invalidateUnread() }

    private val changes = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val settingChanges = changes
    override fun invalidateSetting() { changes.tryEmit(Unit) }

    override suspend fun fetchNoticeSetting(): AppResult<NoticeSettingInfo> =
        safeApiCall { noticeService.fetchNoticeSetting() }
            .mapEnvelope(requireSuccessCode = false) { response -> response.toInfo() }

    override suspend fun updateNoticeSetting(
        setting: NoticeSettingInfo,
        includeCompetition: Boolean,
        includeBalanceResult: Boolean,
        sessionRevision: Long,
    ): AppResult<NoticeSettingInfo> =
        safeApiCall { noticeService.updateNoticeSetting(UpdateNoticeSettingRequest(
            setting.securityEnabled, setting.serviceEnabled, setting.communityEnabled, setting.marketingEnabled,
            // null인 선택 필드는 JSON에서 생략된다. 다른 기기가 바꾼 서버 값을 유지하기 위함이다.
            balanceResultEnabled = setting.balanceResultEnabled.takeIf { includeBalanceResult },
            competitionEnabled = setting.competitionEnabled.takeIf { includeCompetition },
        ), kr.bjj_oss.data.session.SessionRequestRevision(sessionRevision)) }
            .mapEnvelope(requireSuccessCode = false) { response -> response.toInfo() }

}
