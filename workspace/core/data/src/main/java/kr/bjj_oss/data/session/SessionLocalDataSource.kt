package kr.bjj_oss.data.session

import kr.bjj_oss.data.datastore.PrefKeys
import kr.bjj_oss.data.datastore.SecurePreferences
import kr.bjj_oss.model.SessionUpdate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates encrypted session persistence with the synchronous token used by networking.
 *
 * This class is public only so Hilt-generated code can construct it across compilation units; it
 * is a data-layer implementation detail and must not be imported by app, domain, or feature code.
 */
@Singleton
class SessionLocalDataSource @Inject constructor(
    private val securePreferences: SecurePreferences,
    private val accessTokenProvider: AccessTokenProvider,
) {
    private val mutationLock = Mutex()
    val revision = MutableStateFlow(0L)

    val accessToken: Flow<String?> =
        securePreferences.getValueToDecrypt(PrefKeys.USER_TOKEN)

    val provider = securePreferences.getValueToDecrypt(PrefKeys.PROVIDER)
    val recentProvider = kotlinx.coroutines.flow.combine(
        securePreferences.getValueToDecrypt(PrefKeys.LAST_LOGIN_PROVIDER), provider
    ) { last, current -> last ?: current }
    val userId = securePreferences.getValueToDecrypt(PrefKeys.USER_ID)

    val nickname: Flow<String?> =
        securePreferences.getValueToDecrypt(PrefKeys.USER_NICK_NAME)

    val profileImageUrl: Flow<String?> =
        securePreferences.getValueToDecrypt(PrefKeys.USER_PROFILE_IMG)

    suspend fun rememberGuestBrowse() = securePreferences.rememberGuestBrowse()
    suspend fun isGuestBrowseRemembered(): Boolean = securePreferences.isGuestBrowseRemembered()
    suspend fun isLoggedIn(): Boolean = !tokenSnapshot().accessToken.isNullOrBlank()

    suspend fun updateSession(update: SessionUpdate) = mutationLock.withLock {
        // Persist the complete session in one DataStore transaction before publishing it to
        // OkHttp. A request can therefore never use a token pair that was only partly written.
        securePreferences.setEncryptedValues(
            mapOf(
                Pair(PrefKeys.USER_TOKEN, update.accessToken),
                Pair(PrefKeys.PROVIDER, update.provider),
                Pair(PrefKeys.USER_ID, update.userId?.toString()),
                Pair(PrefKeys.USER_REFRESH_TOKEN, update.refreshToken),
                Pair(PrefKeys.USER_NICK_NAME, update.nickname),
                Pair(PrefKeys.USER_PROFILE_IMG, update.profileImageUrl),
            ).toMutableMap().apply {
                val provider = update.provider?.uppercase()
                if (provider in setOf("GOOGLE", "KAKAO", "APPLE")) put(PrefKeys.LAST_LOGIN_PROVIDER, provider)
            },
        )
        signupToken = null
        accessTokenProvider.update(update.accessToken, revision.value + 1)
        revision.value++
    }

    suspend fun tokenSnapshot(): TokenSnapshot = mutationLock.withLock {
        val (token, refresh) = securePreferences.readTokens()
        accessTokenProvider.update(token, revision.value)
        TokenSnapshot(revision.value, token, refresh)
    }

    suspend fun updateTokensIfCurrent(snapshot: TokenSnapshot, accessToken: String, refreshToken: String): Boolean =
        mutationLock.withLock {
            if (revision.value != snapshot.revision || this.accessToken.first() != snapshot.accessToken) return@withLock false
            securePreferences.setEncryptedValues(mapOf(
                Pair(PrefKeys.USER_TOKEN, accessToken),
                Pair(PrefKeys.USER_REFRESH_TOKEN, refreshToken),
            ))
            accessTokenProvider.update(accessToken, revision.value)
            true
        }

    suspend fun updateCachedProfile(
        nickname: String?,
        profileImageUrl: String?,
        expectedRevision: Long = revision.value,
    ) = mutationLock.withLock {
        // 홈에서 바로 로그아웃하거나 계정을 바꿀 수 있다. 세션 변경과 동일한 잠금 안에서
        // 요청 당시 계정을 확인하고 저장해야 늦게 도착한 이전 계정의 프로필이 섞이지 않는다.
        if (revision.value != expectedRevision) return@withLock
        securePreferences.setEncryptedValues(
            mapOf(
                Pair(PrefKeys.USER_NICK_NAME, nickname),
                Pair(PrefKeys.USER_PROFILE_IMG, profileImageUrl),
            ),
        )
    }

    suspend fun refreshToken(): String? =
        securePreferences.getValueToDecrypt(PrefKeys.USER_REFRESH_TOKEN).first()

    fun currentAccessToken(): String? = accessTokenProvider.current()

    @Volatile internal var signupToken: String? = null
        private set

    fun setTransientAccessToken(accessToken: String?) {
        // Sign-up APIs require the short-lived login token, but it must not be persisted as a
        // durable authenticated session before sign-up succeeds.
        signupToken = accessToken
    }

    suspend fun clear(keepProvider: Boolean, keepRecentProvider: Boolean = true) = mutationLock.withLock {
        signupToken = null
        securePreferences.clear(keepProvider, keepRecentProvider)
        accessTokenProvider.update(null, revision.value + 1)
        revision.value++
    }
}

/** Sensitive snapshot: intentionally has no generated toString(). */
class TokenSnapshot(val revision: Long, val accessToken: String?, val refreshToken: String?)
