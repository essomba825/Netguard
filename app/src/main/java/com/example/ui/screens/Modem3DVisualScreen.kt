package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.ConsoleMessage
import android.webkit.WebResourceRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.example.model.ConnectivityState
import com.example.model.NetworkFaultType
import com.example.ui.NetworkUiState
import com.example.util.NetworkTransportType

private fun NetworkUiState.toThreeModelState(): String = when (faultType) {
    NetworkFaultType.ISP_OUTAGE, NetworkFaultType.FIBER_SIGNAL_LOW -> "isp_outage"
    NetworkFaultType.POWER_OUTAGE -> "power_outage"
    NetworkFaultType.MODEM_OVERHEAT -> "overheating"
    NetworkFaultType.WIFI_INTERFERENCE,
    NetworkFaultType.DHCP_POOL_EXHAUSTED,
    NetworkFaultType.ETHERNET_CABLE_FAULT -> "degraded"
    NetworkFaultType.DNS_SERVER_DOWN -> "wifi_no_internet"
    NetworkFaultType.NONE_ONLINE -> when {
        // Si un Wi-Fi est supervisé mais que le téléphone est sur 4G ou un autre Wi-Fi,
        // la box supervisée n'est pas connectée au téléphone -> ne pas afficher "normal"
        supervisedSsid.isNotBlank() &&
            (transportType == NetworkTransportType.MOBILE_DATA || transportType == NetworkTransportType.WIFI_OTHER) ->
            "wifi_offline"
        networkConnectivityState == ConnectivityState.ONLINE -> "normal"
        networkConnectivityState == ConnectivityState.DEGRADED -> "degraded"
        networkConnectivityState == ConnectivityState.NO_INTERNET -> "wifi_no_internet"
        networkConnectivityState == ConnectivityState.OFFLINE -> "wifi_offline"
        else -> "connecting_unknown"
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Modem3DVisualScreen(
    uiState: NetworkUiState,
    onSelectModem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val nativeState = uiState.toThreeModelState()
    val latestNativeState by rememberUpdatedState(nativeState)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0D1017))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                val assetLoader = WebViewAssetLoader.Builder()
                    .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
                    .build()
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(AndroidColor.rgb(13, 16, 23))
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.loadsImagesAutomatically = true
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                            Log.e("NetGuard3D", "${message.message()} (${message.sourceId()}:${message.lineNumber()})")
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView,
                            request: WebResourceRequest
                        ) = assetLoader.shouldInterceptRequest(request.url)

                        override fun onPageFinished(view: WebView, url: String?) {
                            val js = {
                                view.evaluateJavascript(
                                    "window.dispatchEvent(new CustomEvent('netguard-state',{detail:'${latestNativeState}'}));",
                                    null
                                )
                            }
                            view.postDelayed({ js() }, 300)
                            view.postDelayed({ js() }, 900)
                        }
                    }
                    loadUrl("https://appassets.androidplatform.net/assets/modem3d/index.html")
                }
            },
            update = { webView ->
                webView.evaluateJavascript(
                    "window.dispatchEvent(new CustomEvent('netguard-state',{detail:'$nativeState'}));",
                    null
                )
            },
            onRelease = { webView ->
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.removeAllViews()
                webView.destroy()
            }
        )
    }
}
