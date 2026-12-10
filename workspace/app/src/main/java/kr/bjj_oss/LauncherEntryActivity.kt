package kr.bjj_oss

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** 런처 별칭의 수명을 실제 화면과 분리한다. 외부 Intent의 extras는 전달하지 않는다. */
class LauncherEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent.makeMainActivity(android.content.ComponentName(this, MainActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
