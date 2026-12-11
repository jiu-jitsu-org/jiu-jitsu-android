package kr.bjj_oss.push

import kr.bjj_oss.webview.WebUrlPolicy
import java.net.URI
import java.net.URLDecoder

/**
 * 공유 링크 · 앱 주소에서 앱이 열 상세. [path]는 경로 + 쿼리, [utmMedium]은 진입 기록용(안쪽 https 주소 기준),
 * [viaAppScheme]는 앱 주소로 들어왔는지(진입 기록 `scheme`, iOS openSource).
 */
internal data class AppLink(val path: String, val utmMedium: String?, val viaAppScheme: Boolean = false)

/**
 * 공유 링크(`https://<웹>/…`)와 웹 '앱으로 보기'의 앱 주소(`bjjossapp://open?url=<https 주소>`)를 해석한다(iOS DeepLink).
 * 앱 주소는 전송 수단일 뿐이라 안에 실린 https 주소에 같은 검사를 한 번만 한다. 그래서 중첩된 앱 주소도 걸러진다.
 * 글 · 밸런스 게임 · 대회 상세만 받고, 쿼리(`commentId` · `utm_*`)는 그대로 넘겨 웹이 해석한다.
 */
internal class AppLinkParser(origin: String, debug: Boolean) {
    private val policy = runCatching { WebUrlPolicy(origin, debug) }.getOrNull()

    fun parse(link: String?): AppLink? {
        val uri = toUri(link) ?: return null
        val web = when (uri.scheme?.lowercase()) {
            "https" -> uri
            APP_SCHEME -> if (uri.host.equals(APP_HOST, true)) toUri(queryValue(uri.rawQuery, PAYLOAD) ?: return null) ?: return null else return null
            else -> return null
        }
        if (!web.scheme.equals("https", true)) return null
        // 끝의 `/` 하나는 같은 상세로 본다(iOS pathComponents와 같음).
        val path = web.rawPath.orEmpty().let { if (it.length > 1) it.removeSuffix("/") else it }
        if (DETAILS.none { it.matches(path) }) return null
        val target = path + (web.rawQuery?.let { "?$it" } ?: "")
        if (policy?.isTrustedDocument("${web.scheme}://${web.rawAuthority}$target") != true) return null
        return AppLink(target, queryValue(web.rawQuery, "utm_medium"), viaAppScheme = web !== uri)
    }

    private fun toUri(value: String?): URI? = runCatching {
        require(!value.isNullOrBlank() && value.none { it.isWhitespace() })
        URI(value).also { require(it.isAbsolute && !it.isOpaque) }
    }.getOrNull()

    /** 첫 번째 같은 이름 값을 한 번만 디코딩한다. `+`는 공백이 아니라 그대로 둔다(웹은 encodeURIComponent로 싣는다). */
    private fun queryValue(rawQuery: String?, name: String): String? = rawQuery?.split('&')
        ?.firstOrNull { it.substringBefore('=') == name }
        ?.substringAfter('=', "")
        ?.let { runCatching { URLDecoder.decode(it.replace("+", "%2B"), Charsets.UTF_8.name()) }.getOrNull() }

    private companion object {
        /** 웹(FE app-link.ts) · iOS가 쓰는 앱 주소. 매니페스트 intent-filter와 같아야 한다. */
        const val APP_SCHEME = "bjjossapp"
        const val APP_HOST = "open"
        const val PAYLOAD = "url"
        /** 매니페스트 LinkEntryActivity의 pathPattern은 이보다 넓게(숫자로 시작) 받는다. 경로를 늘리면 두 곳을 같이 고친다. */
        val DETAILS = listOf(
            Regex("/community/[1-9][0-9]*"),
            Regex("/community/balance/[1-9][0-9]*"),
            Regex("/competition/[1-9][0-9]*"),
        )
    }
}
