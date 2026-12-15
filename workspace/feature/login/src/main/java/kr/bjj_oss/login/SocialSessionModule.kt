package kr.bjj_oss.login

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.kakao.sdk.auth.AuthApiClient
import com.kakao.sdk.user.UserApiClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kr.bjj_oss.data.repository.SocialSessionCleaner

@Module
@InstallIn(SingletonComponent::class)
internal object SocialSessionModule {
    @Provides
    fun provideSocialSessionCleaner(@ApplicationContext context: Context) = SocialSessionCleaner {
        clearSocialSessions(
            clearGoogle = {
                // 제공자가 이전 세션의 계정을 다음 요청에서도 우선할 수 있어 명시적으로 종료를 알린다.
                // 특히 탈퇴 유예 중에는 같은 계정으로 다시 로그인하면 서버에서 탈퇴가 취소될 수 있다.
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            },
            logoutKakao = {
                // SDK에 토큰이 있을 때만 카카오 로그아웃을 요청한다. 앱 세션은 이미 정리했으므로
                // 비동기 콜백 결과를 기다리거나 그 결과로 앱의 로그아웃 성공 여부를 바꾸지 않는다.
                if (AuthApiClient.instance.hasToken()) UserApiClient.instance.logout { }
            },
        )
    }
}

internal suspend fun clearSocialSessions(clearGoogle: suspend () -> Unit, logoutKakao: () -> Unit) {
    try {
        clearGoogle()
    } catch (cancelled: CancellationException) {
        // 호출 코루틴의 취소는 그대로 전파한다.
        throw cancelled
    } catch (_: Exception) {
        // Google 정리 오류가 카카오 로그아웃 시도까지 건너뛰게 하지 않는다.
    }
    try {
        logoutKakao()
    } catch (_: Exception) {
        // 토큰 확인이나 로그아웃 요청 자체에서 동기 예외가 발생해도 앱 세션 종료를 마친다.
    }
}
