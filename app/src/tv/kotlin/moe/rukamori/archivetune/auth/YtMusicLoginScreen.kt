package moe.rukamori.archivetune.auth

import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import moe.rukamori.archivetune.utils.resetAuthWebViewSession

private const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
private const val TAG = "TvSignIn"

/**
 * TV sign-in WebView, mirroring the phone login flow: starts at Google sign-in,
 * captures the merged YouTube cookie only once it actually carries SAPISID
 * (logged in), and recreates itself if the renderer process dies (white screen).
 */
@Composable
fun YtMusicLoginScreen(
    mode: WebSessionMode = WebSessionMode.IN_APP,
    configureWebView: (WebView) -> Unit = {},
    captureRequest: Int = 0,
    onPageReady: (Boolean) -> Unit = {},
    onCaptured: (CapturedSession, (Boolean) -> Unit) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var recreateKey by remember { mutableIntStateOf(0) }
    var captured by remember { mutableStateOf(false) }
    var readySignalled by remember { mutableStateOf(false) }

    var lastFinishedUrl by remember { mutableStateOf<String?>(null) }

    fun tryCapture(webView: WebView) {
        if (captured) return
        // Only capture on a landed YouTube page, like the phone flow: on
        // accounts.google.com the jar may still be missing youtube cookies.
        val host = runCatching { android.net.Uri.parse(lastFinishedUrl).host }.getOrNull().orEmpty()
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return
        val cookie = mergeCookies()
        if (!cookie.contains("SAPISID=") || !(cookie.contains("SID=") || cookie.contains("__Secure-1PSID="))) return
        captured = true
        webView.evaluateJavascript("document.documentElement.innerHTML") { html ->
            val raw = runCatching { org.json.JSONTokener(html).nextValue() as? String }.getOrNull().orEmpty()
            val visitor = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""").find(raw)?.groupValues?.get(1)
            val dataSync = Regex(""""DATASYNC_ID"\s*:\s*"([^"]+)"""").find(raw)?.groupValues?.get(1)
            onCaptured(
                CapturedSession(
                    cookie = cookie,
                    dataSyncId = dataSync,
                    visitorData = visitor,
                    loggedIn = true,
                ),
            ) { success ->
                // A failed login attempt must not latch: Done retries stay possible.
                if (!success) captured = false
            }
        }
    }

    val webView = remember(recreateKey) {
        WebView(context).apply {
            configureWebView(this)
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.domStorageEnabled = true
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    lastFinishedUrl = url
                    if (!readySignalled) {
                        readySignalled = true
                        onPageReady(true)
                    }
                    tryCapture(view)
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError,
                ) {
                    super.onReceivedError(view, request, error)
                    android.util.Log.e(TAG, "WebView error ${error.errorCode} ${error.description} for ${request.url}")
                }

                override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                    android.util.Log.e(TAG, "WebView renderer gone (didCrash=${detail.didCrash()}); recreating")
                    view.destroy()
                    if (recreateKey < 3) recreateKey++
                    return true
                }
            }
            resetAuthWebViewSession(context, this, clearCookies = true) {
                loadUrl(LOGIN_URL)
            }
        }
    }

    // Legacy dialog bump: page-ready increments captureRequest; capture is now
    // automatic on SAPISID, this just re-checks immediately.
    LaunchedEffect(captureRequest) {
        if (captureRequest > 0) tryCapture(webView)
    }

    AndroidView(factory = { webView }, modifier = modifier)
}

private fun mergeCookies(): String {
    val manager = CookieManager.getInstance()
    val parts = linkedMapOf<String, String>()
    // Mirror the phone flow exactly: youtube.com-scoped cookies only. Reading
    // google.com cookies last would overwrite SAPISID with the google-scoped
    // value, and the resulting SAPISIDHASH is rejected with 401.
    val urls = listOf(
        "https://music.youtube.com",
        "https://www.youtube.com",
        "https://youtube.com",
    )
    manager.flush()
    for (url in urls) {
        manager.getCookie(url)?.split(';')?.forEach { chunk ->
            val trimmed = chunk.trim()
            val eq = trimmed.indexOf('=')
            if (eq > 0) {
                val name = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                if (name.isNotBlank()) parts[name] = value
            }
        }
    }
    return parts.entries.joinToString("; ") { "${it.key}=${it.value}" }
}
