package kr.bjj_oss.data.push

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kr.bjj_oss.data.utils.decryptPreferenceOrNull
import kr.bjj_oss.data.utils.encryptToBlob
import kotlinx.coroutines.flow.first
import java.util.Base64
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

// 세션 저장소의 clear()와 분리한다. 폐기 대기 정보는 로그아웃 이후에도 남아야 한다.
private val Context.pushPreferences by preferencesDataStore(name = "push_registration")

@Singleton
internal class PushRegistrationStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : PushRegistrationStorage {
    private val tokenKey = stringPreferencesKey("encrypted_token")
    private val deletionKey = booleanPreferencesKey("pending_deletion")
    private val deviceKey = stringPreferencesKey("installation_id")

    override suspend fun cachedToken(): String? = context.pushPreferences.data.first()[tokenKey]?.let { encoded ->
        decryptPreferenceOrNull(encoded) ?: run {
            // 설치 ID와 서버 폐기 대기는 유지하고, 그 사이 새로 발급된 토큰은 건드리지 않는다.
            context.pushPreferences.edit { prefs ->
                if (prefs[tokenKey] == encoded) prefs.remove(tokenKey)
            }
            null
        }
    }

    override suspend fun cacheToken(token: String?) {
        context.pushPreferences.edit {
            if (token == null) it.remove(tokenKey)
            else it[tokenKey] = Base64.getEncoder().encodeToString(encryptToBlob(token.encodeToByteArray()))
        }
    }

    override suspend fun pendingDeletion() = context.pushPreferences.data.first()[deletionKey] == true
    override suspend fun setPendingDeletion(pending: Boolean) {
        context.pushPreferences.edit { it[deletionKey] = pending }
    }

    override suspend fun deviceId(): String {
        // 하드웨어 ID 대신 앱 설치 단위 UUID를 사용한다. 앱 데이터 삭제/재설치 시 새 ID이며
        // 백업 복원으로 다른 기기에 복제되지 않도록 이 DataStore는 백업 규칙에서 제외한다.
        val preferences = context.pushPreferences.edit {
            if (it[deviceKey] == null) it[deviceKey] = UUID.randomUUID().toString()
        }
        return requireNotNull(preferences[deviceKey])
    }
}
