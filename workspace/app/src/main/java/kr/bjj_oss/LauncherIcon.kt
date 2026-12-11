package kr.bjj_oss

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kr.bjj_oss.data.repository.CommunityRepository
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.model.BELT_RANK

class LauncherIcon @Inject constructor(
    @ApplicationContext private val context: Context,
    private val community: CommunityRepository,
    private val sessions: SessionRepository,
) {
    private var pendingChange: Job? = null
    private val aliases = listOf("Default", "White", "Blue", "Purple", "Brown", "Black")

    fun cancelPendingChange() {
        pendingChange?.cancel()
        pendingChange = null
    }

    // ProcessLifecycleOwner.onStop 이후에도 빠른 앱 복귀는 전환 대상에서 제외한다.
    fun scheduleChange(scope: CoroutineScope) {
        cancelPendingChange()
        pendingChange = scope.launch {
            delay(3_000)
            val target = if (sessions.explicitlySignedOut.first()) {
                "Default"
            } else {
                val profile = community.communityProfile.value ?: return@launch
                when (profile.beltRank) {
                    is BELT_RANK.WHITE -> "White"
                    is BELT_RANK.BLUE -> "Blue"
                    is BELT_RANK.PURPLE -> "Purple"
                    is BELT_RANK.BROWN -> "Brown"
                    is BELT_RANK.BLACK -> "Black"
                    null -> "Default"
                }
            }
            try {
                switchTo(target, currentCoroutineContext())
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: RuntimeException) {
                Log.w("LauncherIcon", "Icon change failed, retry on next background entry", error)
            }
        }
    }

    internal fun repairAfterUpdate() {
        switchTo(requested = null, caller = kotlin.coroutines.EmptyCoroutineContext)
    }

    @Synchronized
    private fun switchTo(requested: String?, caller: kotlin.coroutines.CoroutineContext) {
        val manager = context.packageManager
        val enabledAliases = aliases.filter { alias ->
            val component = ComponentName(context, "kr.bjj_oss.launcher.$alias")
            when (manager.getComponentEnabledSetting(component)) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> alias == "Default"
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                else -> false
            }
        }
        val target = requested ?: recoveryTarget(enabledAliases) ?: return
        // 구버전에서도 런처 진입점이 사라지지 않도록 새 아이콘부터 활성화한다.
        val changes = aliases.sortedBy { it != target }.mapNotNull { alias ->
            if ((alias in enabledAliases) == (alias == target)) return@mapNotNull null
            val state = when {
                (alias == target) == (alias == "Default") -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                alias == target -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            ComponentName(context, "kr.bjj_oss.launcher.$alias") to state
        }
        if (changes.isEmpty()) return
        caller.ensureActive()
        if (Build.VERSION.SDK_INT >= 33) {
            manager.setComponentEnabledSettings(changes.map { (component, state) ->
                PackageManager.ComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            })
        } else {
            changes.forEach { (component, state) ->
                manager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}

// 정상 상태는 건드리지 않는다. 띠가 여러 개면 프로필 확인 전까지 기본 아이콘을 사용한다.
internal fun recoveryTarget(enabledAliases: List<String>): String? {
    if (enabledAliases.size == 1) return null
    return enabledAliases.filterNot { it == "Default" }.singleOrNull() ?: "Default"
}
