package kr.bjj_oss.push

import kr.bjj_oss.webview.WebUrlPolicy
import java.util.Locale

/**
 * 서버의 목적지와 ID 문자열만 해석한다. payload의 임의 URL·Intent·클래스 이름은 실행하지 않는다.
 * 생성한 상대 경로도 기존 WebView allowlist로 재검증하여 웹 브리지 신뢰 경계를 공유한다.
 */
internal class PushActionParser(origin: String, debug: Boolean) {
    private val policy = runCatching { WebUrlPolicy(origin, debug) }.getOrNull()

    private val positiveId = Regex("[1-9][0-9]*")

    fun path(type: String?, data: String?, commentId: String? = null): String? {
        // 기존 Android 게시글 정책에 맞춰 양의 ASCII 숫자만 받는다. 공백/경로/인코딩은 거절한다.
        if (data == null || !positiveId.matches(data)) return null
        // 잘못된 댓글 ID는 무시하되 글은 연다. 검증된 숫자만 쿼리에 들어가므로 다른 파라미터를 주입할 수 없다.
        val focus = commentId?.takeIf(positiveId::matches)?.let { "?commentId=$it" }.orEmpty()
        val path = when (type?.uppercase(Locale.ROOT)) {
            "BOARD_DETAIL" -> "/community/$data$focus"
            "BALANCE_DETAIL" -> "/community/balance/$data$focus"
            "COMPETITION_DETAIL" -> "/competition/$data"
            else -> return null
        }
        return path.takeIf { policy?.resolveScreenPath(it) != null }
    }
}
