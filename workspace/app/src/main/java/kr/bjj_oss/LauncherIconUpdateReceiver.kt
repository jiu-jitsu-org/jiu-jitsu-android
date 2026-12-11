package kr.bjj_oss

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LauncherIconUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val launcherIcon = (context.applicationContext as App).launcherIcon
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                launcherIcon.repairAfterUpdate()
            } catch (error: RuntimeException) {
                Log.w("LauncherIcon", "Failed to repair launcher after update", error)
            } finally {
                pending.finish()
            }
        }
    }
}
