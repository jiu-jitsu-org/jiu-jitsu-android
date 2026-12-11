package kr.bjj_oss.webview

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.webkit.WebViewClient

enum class WebLoadFailure { Connection, Other }

fun ConnectivityManager.hasInternetNetwork(): Boolean =
    getNetworkCapabilities(activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

internal inline fun classifyWebError(code: Int, offline: () -> Boolean): WebLoadFailure = when (code) {
    WebViewClient.ERROR_TIMEOUT, WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> WebLoadFailure.Other
    WebViewClient.ERROR_HOST_LOOKUP -> WebLoadFailure.Connection
    else -> if (offline()) WebLoadFailure.Connection else WebLoadFailure.Other
}
