package kr.bjj_oss.webview

import android.webkit.WebViewClient
import org.junit.Assert.assertEquals
import org.junit.Test

class WebLoadFailureTest {
    @Test fun dnsFailureCanRecoverEvenWhenANetworkExists() {
        assertEquals(WebLoadFailure.Connection, classifyWebError(WebViewClient.ERROR_HOST_LOOKUP) { false })
    }

    @Test fun connectFailureDependsOnNetworkAtFailure() {
        assertEquals(WebLoadFailure.Other, classifyWebError(WebViewClient.ERROR_CONNECT) { false })
        assertEquals(WebLoadFailure.Connection, classifyWebError(WebViewClient.ERROR_CONNECT) { true })
        assertEquals(WebLoadFailure.Connection, classifyWebError(WebViewClient.ERROR_UNKNOWN) { true })
    }

    @Test fun timeoutAndTlsFailureRemainManualEvenOffline() {
        assertEquals(WebLoadFailure.Other, classifyWebError(WebViewClient.ERROR_TIMEOUT) { true })
        assertEquals(WebLoadFailure.Other, classifyWebError(WebViewClient.ERROR_FAILED_SSL_HANDSHAKE) { true })
    }
}
