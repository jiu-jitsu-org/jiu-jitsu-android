package kr.bjj_oss

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * 공유 링크 · 앱 주소를 받아 앱 작업의 [MainActivity]로 넘긴다. 카카오톡처럼 새 작업 없이 여는 앱에서
 * MainActivity를 바로 받으면 그 앱 작업 안에 앱이 하나 더 생긴다. 주소만 넘기고 링크에 딸려 온 extras는
 * 전달하지 않는다(링크가 푸시 클릭으로 해석되지 않게). 주소 검사는 MainActivity 한 곳(AppLinkParser)에서 한다.
 */
class LinkEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val forward = Intent(this, MainActivity::class.java)
        if (intent?.action == Intent.ACTION_VIEW) intent?.data?.let { forward.setAction(Intent.ACTION_VIEW).setData(it) }
        // 앱 작업에 MainActivity가 이미 있으면 위 화면을 닫고 그 화면이 onNewIntent로 받는다(두 개가 되지 않게).
        startActivity(forward.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}
