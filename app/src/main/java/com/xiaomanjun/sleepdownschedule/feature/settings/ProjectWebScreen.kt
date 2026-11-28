package com.xiaomanjun.sleepdownschedule.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.xiaomanjun.sleepdownschedule.SettingsDetailActivity
import com.xiaomanjun.sleepdownschedule.app.ui.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.app.ui.enableSleepDownDownloads
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownActionState
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownActionStyle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownCapsuleButton
import java.net.URI
import java.net.URISyntaxException

internal fun extractProjectHost(url: String): String? {
    val uri = try {
        URI(url)
    } catch (_: URISyntaxException) {
        return null
    }
    return uri.host.takeIf {
        uri.scheme.equals("https", ignoreCase = true) && uri.rawUserInfo == null && uri.port in -1..65535
    }
}

internal fun resolveExternalProjectUrl(currentUrl: String?, initialUrl: String): String? =
    currentUrl.orEmpty().trim().ifEmpty { initialUrl.trim() }.takeIf { extractProjectHost(it) != null }

/** Project documentation stays inside the app, without the school authentication bridge. */
internal fun Context.openInAppProjectPage(url: String) {
    require(extractProjectHost(url) != null)
    startActivity(Intent(this, SettingsDetailActivity::class.java)
        .putExtra("settings_page", "ProjectWeb").putExtra("project_url", url))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProjectWebScreen() {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val initial = remember { activity?.intent?.getStringExtra("project_url").orEmpty() }
    val valid = remember(initial) { extractProjectHost(initial) != null }
    var currentUrl by remember { mutableStateOf(initial) }
    var loading by remember { mutableStateOf(valid) }
    var error by remember { mutableStateOf<String?>(null) }
    var renderProcessGone by remember { mutableStateOf(false) }
    var browser by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    val externalUrl = remember(currentUrl, initial) { resolveExternalProjectUrl(currentUrl, initial) }
    val host = remember(externalUrl) { externalUrl?.let(::extractProjectHost) }

    fun goBack() {
        val view = browser ?: return
        if (view.canGoBack()) view.goBack()
    }

    BackHandler(enabled = canGoBack, onBack = ::goBack)

    Column(Modifier.fillMaxSize().padding(top = detailContentTopPadding()).navigationBarsPadding()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            host?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SleepDownCapsuleButton(
                    "上一页", onClick = ::goBack, style = SleepDownActionStyle.Secondary, enabled = canGoBack
                )
                SleepDownCapsuleButton(
                    label = if (loading) "加载中…" else "刷新",
                    style = SleepDownActionStyle.Secondary,
                    state = if (loading) SleepDownActionState.Busy else SleepDownActionState.Ready,
                    enabled = valid,
                    onClick = {
                        error = null
                        loading = true
                        if (renderProcessGone) {
                            renderProcessGone = false
                        } else {
                            val view = browser
                            val target = externalUrl ?: initial
                            if (view == null || view.url.isNullOrBlank()) view?.loadUrl(target) else view.reload()
                        }
                    }
                )
                SleepDownCapsuleButton(
                    label = "在浏览器打开",
                    enabled = externalUrl != null,
                    onClick = {
                        val url = resolveExternalProjectUrl(browser?.url ?: currentUrl, initial)
                        if (url == null) {
                            Toast.makeText(context, "无法打开当前网页地址", Toast.LENGTH_SHORT).show()
                        } else {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url).normalizeScheme())
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try {
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, "未找到可打开此网页的浏览器", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (valid && !renderProcessGone) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { owner ->
                        WebView(owner).apply {
                            browser = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.setSupportMultipleWindows(false)
                            enableSleepDownDownloads()
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                    extractProjectHost(request.url.toString()) == null

                                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                    currentUrl = url
                                    loading = true
                                    error = null
                                    canGoBack = view.canGoBack()
                                }

                                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                                    currentUrl = url
                                    canGoBack = view.canGoBack()
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    loading = false
                                    canGoBack = view.canGoBack()
                                }

                                override fun onReceivedError(
                                    view: WebView, request: WebResourceRequest, failure: WebResourceError
                                ) {
                                    if (request.isForMainFrame) {
                                        loading = false
                                        error = "页面暂时无法加载，请点击刷新。"
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView, request: WebResourceRequest, response: WebResourceResponse
                                ) {
                                    if (request.isForMainFrame) {
                                        loading = false
                                        error = "页面返回 ${response.statusCode}，请稍后刷新。"
                                    }
                                }

                                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                    (view.parent as? ViewGroup)?.removeView(view)
                                    view.destroy()
                                    browser = null
                                    canGoBack = false
                                    loading = false
                                    renderProcessGone = true
                                    error = "网页已停止运行，请点击刷新。"
                                    return true
                                }
                            }
                            loadUrl(externalUrl ?: initial)
                        }
                    },
                    update = { view -> view.visibility = if (error == null) View.VISIBLE else View.INVISIBLE },
                    onRelease = { view ->
                        if (browser === view) {
                            browser = null
                            view.stopLoading()
                            view.webViewClient = WebViewClient()
                            view.destroy()
                        }
                    }
                )
            }
            val pageError = if (valid) error else "无法打开这个页面"
            pageError?.let { Text(it, Modifier.padding(24.dp)) }
            if (loading && valid && error == null && !renderProcessGone) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            }
        }
    }
}
