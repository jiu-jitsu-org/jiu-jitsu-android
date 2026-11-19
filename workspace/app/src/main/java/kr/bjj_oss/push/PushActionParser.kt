package kr.bjj_oss.push

import kr.bjj_oss.webview.WebUrlPolicy
import java.util.Locale

/**
 * 서버의 type/data 문자열만 해석한다. payload의 임의 URL·Intent·클래스 이름은 실행하지 않는다.
 * 생성한 상대 경로도 기존 WebView allowlist로 재검증하여 웹 브리지 신뢰 경계를 공유한다.
 */
internal class PushActionParser(origin: String, debug: Boolean) {
    private val policy = runCatching { WebUrlPolicy(origin, debug) }.getOrNull()

    fun path(type: String?, data: String?): String? {
        // 기존 Android 게시글 정책에 맞춰 양의 ASCII 숫자만 받는다. 공백/경로/인코딩은 거절한다.
        if (data == null || !Regex("[1-9][0-9]*").matches(data)) return null
        val path = when (type?.uppercase(Locale.ROOT)) {
            "BOARD_DETAIL" -> "/community/$data"
            "BALANCE_DETAIL" -> "/community/balance/$data"
            "COMPETITION_DETAIL" -> "/competition/$data"
            else -> return null
        }
        return path.takeIf { policy?.resolveScreenPath(it) != null }
    }
}
