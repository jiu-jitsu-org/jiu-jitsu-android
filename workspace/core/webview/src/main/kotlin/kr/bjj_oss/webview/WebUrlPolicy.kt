package kr.bjj_oss.webview

import java.net.URI

/** Document allowlist; resource/CDN requests are deliberately outside this policy. */
class WebUrlPolicy private constructor(
    origin: String,
    private val debug: Boolean,
    private val documentPath: String?,
) {
    constructor(origin: String, debug: Boolean = false) : this(origin, debug, null)
    private val base = parse(origin) ?: error("Invalid web origin")
    val origin: String
    init {
        require(base.rawPath.isNullOrEmpty() || base.rawPath == "/")
        require(base.rawQuery == null && base.rawFragment == null)
        require(base.scheme.equals("https", true) ||
            (debug && base.scheme.equals("http", true) && base.host in LOCAL_HOSTS))
        val scheme = base.scheme.lowercase()
        val port = port(base)
        this.origin = "$scheme://${base.host.lowercase()}" +
            if (port == if (scheme == "https") 443 else 80) "" else ":$port"
    }

    fun isTrustedDocument(url: String?): Boolean {
        val uri = parse(url) ?: return false
        val trustedPath = if (documentPath == null) {
            isScreenPath(uri.rawPath.orEmpty())
        } else {
            uri.rawPath.orEmpty().ifEmpty { "/" } == documentPath
        }
        return uri.scheme.equals(base.scheme, true) && uri.host.equals(base.host, true) &&
            port(uri) == port(base) && trustedPath
    }

    /** 네이티브 목적지 설정은 같은-origin의 절대 경로만 받는다. 전체/프로토콜 상대 URL은 거절한다. */
    fun resolveScreenPath(path: String?): String? {
        if (path.isNullOrBlank() || !path.startsWith("/") || path.startsWith("//")) return null
        return (origin + path).takeIf(::isTrustedDocument)
    }

    fun isExternalWebUrl(url: String): Boolean {
        val uri = parse(url) ?: return false
        return uri.scheme.lowercase() in setOf("http", "https") && !sameOrigin(uri)
    }

    fun needsNativeClose(url: String): Boolean =
        parse(url)?.path?.startsWith("/community/") != true

    private fun sameOrigin(uri: URI) = uri.scheme.equals(base.scheme, true) &&
        uri.host.equals(base.host, true) && port(uri) == port(base)

    private fun isScreenPath(path: String): Boolean = path in setOf(
        "", "/", "/community/blocked-users", "/community/search", "/community/write", "/community/notifications", "/community/me",
        // 글쓰기 안내 링크(FE #176)는 OPEN_SUBVIEW로 운영정책을 연다. 여기서는 rawPath만 검사하고
        // 호스트는 원본 URL을 자식 WebView에 전달한다. 웹은 view=subview로 뒤로 앱바를 표시하고
        // 선택적인 from=post_write로 유입을 기록한다. 자식이 닫히면 부모의 작성 내용은 그대로 남는다.
        "/policies/community-guidelines",
        "/policies", "/policies/terms-of-service", "/competition",
        "/policies/privacy-policy", "/policies/marketing-consent", "/service-info", "/version-info",
    ) || Regex("/community/[1-9][0-9]*").matches(path)
        // 웹 게시글 수정 화면(FE #44). ⋮ 수정하기가 OPEN_SUBVIEW로 연다. 비로그인 · 남의 글은 웹 서버가 상세로 redirect한다.
        || Regex("/community/[1-9][0-9]*/edit").matches(path)
        // FCM type/data에서 생성한 상세와 웹 알림함 OPEN_SUBVIEW가 같은 검증을 사용한다.
        || Regex("/community/balance/[1-9][0-9]*").matches(path)
        || Regex("/competition/[1-9][0-9]*").matches(path)

    companion object {
        /** 환경 설정의 공개 약관 URL만 허용한다. 커뮤니티의 공통 allowlist는 확장하지 않는다. */
        fun forDocument(url: String, debug: Boolean = false): WebUrlPolicy {
            val uri = parse(url) ?: error("Invalid policy URL")
            val origin = "${uri.scheme}://${uri.rawAuthority}"
            return WebUrlPolicy(origin, debug, uri.rawPath.orEmpty().ifEmpty { "/" }).also {
                require(it.isTrustedDocument(url))
            }
        }

        private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")
        private fun parse(value: String?): URI? = runCatching {
            require(!value.isNullOrBlank() && value.none { it.isWhitespace() || it == '\\' })
            URI(value).also {
                require(it.isAbsolute && !it.isOpaque && !it.host.isNullOrBlank())
                require(it.rawUserInfo == null && it.port in -1..65535 && it.port != 0)
            }
        }.getOrNull()
        private fun port(uri: URI): Int = if (uri.port != -1) uri.port else
            if (uri.scheme.equals("https", true)) 443 else 80
    }
}
