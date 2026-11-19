package kr.bjj_oss.data.repository.impl

import kr.bjj_oss.data.repository.CommunityRepository
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.data.session.SessionLocalDataSource
import kr.bjj_oss.data.session.TokenRefreshCoordinator
import kr.bjj_oss.data.push.PushRegistrationCoordinator
import kr.bjj_oss.data.repository.NoticeRepository
import kr.bjj_oss.model.SessionUpdate
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

internal class SessionRepositoryImpl @Inject constructor(
    private val localDataSource: SessionLocalDataSource,
    private val refreshCoordinator: TokenRefreshCoordinator,
    private val communityRepository: CommunityRepository,
    private val push: PushRegistrationCoordinator,
    private val notices: NoticeRepository,
) : SessionRepository {
    override val revision: Flow<Long> = localDataSource.revision
    override suspend fun refreshAccessToken(expiredAccessToken: String?) = refreshCoordinator.refresh(expiredAccessToken)

    override val accessToken: Flow<String?> = localDataSource.accessToken
    override val nickname: Flow<String?> = localDataSource.nickname
    override val profileImageUrl: Flow<String?> = localDataSource.profileImageUrl

    override suspend fun isLoggedIn(): Boolean = localDataSource.isLoggedIn()

    override suspend fun updateSession(update: SessionUpdate) {
        // A new token may belong to a different account. Clear user-scoped memory before the new
        // session becomes visible so the next screen never renders the previous user's profile.
        // 계정 전환은 이전 계정의 푸시 등록 완료/폐기와 직렬화한다. 최초 로그인은 폐기 없이
        // 세션만 저장하며, revision 관찰자가 새 계정의 등록 Worker를 예약한다.
        push.changeSession(discard = { localDataSource.isLoggedIn() }) {
            communityRepository.clearCachedProfile()
            localDataSource.updateSession(update)
            notices.clearUnread()
        }
    }

    override suspend fun updateCachedProfile(nickname: String?, profileImageUrl: String?) {
        localDataSource.updateCachedProfile(nickname, profileImageUrl)
    }

    override fun setTransientAccessToken(accessToken: String?) {
        localDataSource.setTransientAccessToken(accessToken)
    }

    override suspend fun clearSession() {
        // 웹/설정/자동 로그인 만료 모두 이 경계를 지나므로 별도 UI별 SDK 정리가 필요 없다.
        push.changeSession(discard = { true }) {
            localDataSource.clear()
            communityRepository.clearCachedProfile()
            notices.clearUnread()
        }
    }
}
