package yokai.presentation.webview

import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.kevinnzou.web.AccompanistWebViewClient
import com.kevinnzou.web.LoadingState
import com.kevinnzou.web.WebView
import com.kevinnzou.web.rememberWebViewNavigator
import com.kevinnzou.web.rememberWebViewState
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.util.system.extensionIntentForText
import eu.kanade.tachiyomi.util.system.getHtml
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import yokai.i18n.*
import yokai.presentation.component.AppBar
import yokai.presentation.component.AppBarActions
import yokai.presentation.component.AppBarTitle
import yokai.presentation.component.UpIcon
import yokai.presentation.component.WarningBanner

@Composable
fun WebViewScreenContent(
    onNavigateUp: () -> Unit,
    initialTitle: String?,
    url: String,
    onShare: (String) -> Unit,
    onOpenInApp: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onClearCookies: (String) -> Unit,
    headers: Map<String, String> = emptyMap(),
    onUrlChange: (String) -> Unit = {},
) {
    val state = rememberWebViewState(url = url, additionalHttpHeaders = headers)
    val navigator = rememberWebViewNavigator()
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentUrl by remember { mutableStateOf(url) }
    var showCloudflareHelp by remember { mutableStateOf(false) }

    val webClient = remember {
        object : AccompanistWebViewClient() {
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                url?.let {
                    currentUrl = it
                    onUrlChange(it)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                scope.launch {
                    val html = view.getHtml()
                    showCloudflareHelp = "window._cf_chl_opt" in html || "Ray ID is" in html
                }
            }

            override fun doUpdateVisitedHistory(
                view: WebView,
                url: String?,
                isReload: Boolean,
            ) {
                super.doUpdateVisitedHistory(view, url, isReload)
                url?.let {
                    currentUrl = it
                    onUrlChange(it)
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                request?.let {
                    val requestUrl = it.url.toString()
                    val normalizedUrl = requestUrl.lowercase(java.util.Locale.ROOT)
                    // Don't attempt to open HTTPS blobs as webpages
                    if (normalizedUrl.startsWith("blob:https:")) {
                        return false
                    }

                    // Block non-http(s) schemes (intent:, javascript:, file:, content:, etc.)
                    val scheme = it.url.scheme?.lowercase(java.util.Locale.ROOT)
                    if (scheme != "http" && scheme != "https") {
                        return true
                    }

                    // Re-issuing the navigation through `loadUrl` always performs a GET. For the
                    // usual login form submit (POST) that drops both the body and the Set-Cookie
                    // that arrives with the response, so the session never lands in the cookie
                    // store. Non-GET navigations and cross-origin/subframe requests are left to WebView.
                    if (shouldForwardSourceHeaders(requestUrl, url, it.isForMainFrame, it.method, headers)) {
                        view?.loadUrl(requestUrl, headers)
                        return true
                    }
                }
                return super.shouldOverrideUrlLoading(view, request)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // WebView persists its cookie store lazily, and the process is often killed right
            // after the user leaves this screen. Flushing here is what makes a fresh login
            // survive and be visible to the app's HTTP client on the next request.
            CookieManager.getInstance().flush()
        }
    }

    val hasExtensionIntent by produceState(
        initialValue = false,
        currentUrl,
        navigator.canGoBack,
    ) {
        value = if (!navigator.canGoBack) {
            false
        } else {
            withContext(Dispatchers.IO) {
                context.extensionIntentForText(currentUrl) != null
            }
        }
    }

    Scaffold (
        topBar = {
            Box {
                Column {
                    TopAppBar(
                        title = {
                            AppBarTitle(
                                title = state.pageTitle ?: initialTitle,
                                subtitle = currentUrl,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onNavigateUp) {
                                UpIcon(navigationIcon = Icons.Outlined.Close)
                            }
                        },
                        actions = {
                            AppBarActions(
                                persistentListOf(
                                    AppBar.Action(
                                        title = stringResource(MR.strings.action_webview_back),
                                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                                        onClick = {
                                            if (navigator.canGoBack) {
                                                navigator.navigateBack()
                                            }
                                        },
                                        enabled = navigator.canGoBack,
                                    ),
                                    AppBar.Action(
                                        title = stringResource(MR.strings.action_webview_forward),
                                        icon = Icons.AutoMirrored.Outlined.ArrowForward,
                                        onClick = {
                                            if (navigator.canGoForward) {
                                                navigator.navigateForward()
                                            }
                                        },
                                        enabled = navigator.canGoForward,
                                    ),
                                    AppBar.OverflowAction(
                                        title = stringResource(MR.strings.action_webview_refresh),
                                        onClick = { navigator.reload() },
                                    ),
                                    AppBar.OverflowAction(
                                        title = stringResource(MR.strings.share),
                                        onClick = { onShare(currentUrl) },
                                    ),
                                    AppBar.OverflowAction(
                                        title = stringResource(MR.strings.open_in_app),
                                        onClick = { onOpenInApp(currentUrl) },
                                        isVisible = hasExtensionIntent,
                                    ),
                                    AppBar.OverflowAction(
                                        title = stringResource(MR.strings.open_in_browser),
                                        onClick = { onOpenInBrowser(currentUrl) },
                                    ),
                                    AppBar.OverflowAction(
                                        title = stringResource(MR.strings.clear_cookies),
                                        onClick = { onClearCookies(currentUrl) },
                                    ),
                                ),
                            )
                        },
                    )

                    if (showCloudflareHelp) {
                        Surface(
                            modifier = Modifier.padding(8.dp),
                        ) {
                            WarningBanner(
                                textRes = MR.strings.information_cloudflare_help,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable {
                                        uriHandler.openUri(
                                            "https://mihon.app/docs/guides/troubleshooting/#cloudflare",
                                        )
                                    },
                            )
                        }
                    }
                }
                when (val loadingState = state.loadingState) {
                    is LoadingState.Initializing -> LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter),
                    )
                    is LoadingState.Loading -> LinearProgressIndicator(
                        progress = { (loadingState as? LoadingState.Loading)?.progress ?: 1f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter),
                    )
                    else -> {}
                }
            }
        },
    ) { contentPadding ->
        WebView(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .imePadding(),
            navigator = navigator,
            onCreated = { webView ->
                webView.setDefaultSettings()

                // Most real-world logins go through a widget or an auth subdomain (VK/Google OAuth
                // buttons, id.site.com while browsing site.com). Without this the page can look
                // logged in while the resulting session cookie is never stored - so every request
                // the app makes afterwards is still unauthenticated.
                CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

                // Debug mode (chrome://inspect/#devices)
                if (BuildConfig.DEBUG &&
                    0 != webView.context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE
                ) {
                    WebView.setWebContentsDebuggingEnabled(true)
                }

                // Login sessions are bound to the User-Agent on several sources, so the WebView has
                // to send exactly the same UA the app sends with its own requests.
                //
                // This used to be `headers["user-agent"]`, but the map is built from
                // `Headers.toMultimap()`, which keeps the original casing ("User-Agent"): the
                // lookup never matched, the WebView silently kept its default UA, and a session
                // created here was then rejected by the app's HTTP client.
                headers.headerValue("user-agent")?.let {
                    webView.settings.userAgentString = it
                }
            },
            client = webClient,
        )
    }
}

/** Case-insensitive header lookup: HTTP header names from [okhttp3.Headers] are case-preserving. */
private fun Map<String, String>.headerValue(name: String): String? =
    entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }

internal fun shouldForwardSourceHeaders(
    requestUrl: String,
    initialUrl: String,
    isForMainFrame: Boolean,
    method: String?,
    headers: Map<String, String>,
): Boolean {
    if (headers.isEmpty() || !isForMainFrame || !method.equals("GET", ignoreCase = true)) {
        return false
    }
    val req = requestUrl.toHttpUrlOrNull() ?: return false
    val init = initialUrl.toHttpUrlOrNull() ?: return false
    return req.scheme.equals(init.scheme, ignoreCase = true) &&
        req.host.equals(init.host, ignoreCase = true) &&
        req.port == init.port &&
        (req.scheme.equals("https", ignoreCase = true) || req.scheme.equals("http", ignoreCase = true))
}
