package kr.bjj_oss

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle

/**
 * 기본·띠 아이콘의 런처 별칭이 공유하는 진입점이다. 별도 태스크에서 실제 앱 태스크를 열고
 * 종료하므로, 이후 아이콘을 바꿔 기존 별칭이 비활성화되어도 앱 태스크의 루트는 [MainActivity]다.
 *
 * 앱이 백그라운드에 있거나 프로세스가 없는 동안 Firebase SDK가 표시한 notification + data
 * 알림은 click_action이 없으면 활성 런처 별칭으로 열린다. 이때 SDK가 클릭 정보를 런처
 * Intent의 extras에 담는다. makeMainActivity()는 새 Intent를 만들기 때문에 필요한 값을
 * 여기서 복사해야 MainActivity가 상세 이동과 push_open 기록을 처리할 수 있다.
 */
class LauncherEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val main = Intent.makeMainActivity(ComponentName(this, MainActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // 일반 아이콘 실행과 푸시 클릭을 구분한다. 목적지 type이 없어도 pushType만 있으면
        // 알림을 누른 것이므로 MainActivity에서 push_open을 기록할 수 있게 전달한다.
        if (intent.hasExtra("type") || intent.hasExtra("pushType")) {
            // 외부에 공개된 별칭이므로 앱의 푸시 계약에 속하는 문자열만 복사한다.
            // type과 data는 목적지 종류와 콘텐츠 ID이고, pushType은 분석용 알림 종류다.
            // 목적지 검증은 직접 표시한 알림과 동일하게 PushNavigationViewModel에 맡긴다.
            for (key in listOf("type", "data", "commentId", "pushType")) {
                intent.getStringExtra(key)?.let { main.putExtra(key, it) }
            }
            // 백그라운드 태스크에 MainActivity가 있으면 CLEAR_TOP으로 그 화면까지 돌아가고
            // SINGLE_TOP으로 기존 인스턴스의 onNewIntent에 이번 클릭을 전달한다.
            // 새로 시작하면 MainActivity의 onCreate가 같은 클릭 처리 경로를 호출한다.
            main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(main)
        finish()
    }
}
