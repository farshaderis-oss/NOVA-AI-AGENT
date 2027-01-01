package com.example.novaaiagent.feature.chat

import com.example.novaaiagent.ui.components.novaWaterPanel
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import com.example.novaaiagent.ui.components.NovaGlassButton as Button
import com.example.novaaiagent.ui.components.NovaGlassMenuItem as DropdownMenuItem
import com.example.novaaiagent.ui.components.novaLiquidGlass
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.novaaiagent.domain.model.AppLanguage
import kotlinx.coroutines.delay

private const val START_URL = "https://chatgpt.com/"

internal fun safeNovaWebUrl(value: String): String? {
    val trimmed = value.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
    val normalized = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    val uri = runCatching { java.net.URI(normalized) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() ||
        uri.rawUserInfo != null || uri.port > 65535) return null
    return uri.toASCIIString()
}

// In-memory only; no WebView, credentials or history are written to disk by NOVA.
class NovaBrowserSession {
    var history: Bundle? = null
    var lastUrl: String? = null
    fun clear() { history = null; lastUrl = null }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaWebViewScreen(language: AppLanguage, onBack: () -> Unit, initialUrl: String? = null, session: NovaBrowserSession = remember { NovaBrowserSession() }) {
    val isFa = language == AppLanguage.FA
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val safeStart = initialUrl?.let(::safeNovaWebUrl) ?: START_URL
    var address by rememberSaveable(safeStart) { mutableStateOf(session.lastUrl?.let(::safeNovaWebUrl) ?: safeStart) }
    var visited by rememberSaveable(safeStart) { mutableStateOf(safeStart) }
    var progress by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadAttempt by remember { mutableIntStateOf(0) }
    var rendererGone by remember { mutableStateOf(false) }
    var rendererGeneration by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    fun syncHistory(view: WebView) {
        canGoBack = view.canGoBack()
        canGoForward = view.canGoForward()
    }
    var error by remember { mutableStateOf<String?>(null) }
    val rendererDead = remember(rendererGeneration) { mutableStateOf(false) }
    val web = remember(context, rendererGeneration) {
        WebView(context).apply {
            setBackgroundColor(android.graphics.Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.safeBrowsingEnabled = true
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    safeNovaWebUrl(request.url.toString()) == null
                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                    error = null
                    loading = true
                    progress = 0
                    address = url
                    visited = url
                    syncHistory(view)
                }
                override fun onPageCommitVisible(view: WebView, url: String) {
                    loading = false
                    syncHistory(view)
                }
                override fun onPageFinished(view: WebView, url: String) {
                    loading = false
                    syncHistory(view)
                }
                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    safeNovaWebUrl(url)?.let { visited = it; address = it }
                    syncHistory(view)
                }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    loading = false
                    rendererDead.value = true
                    rendererGone = true
                    canGoBack = false
                    canGoForward = false
                    session.history = null
                    error = if (isFa) "موتور مرورگر متوقف شد. دوباره بارگذاری کنید." else "Browser renderer stopped. Reload to retry."
                    return true
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, failure: WebResourceError) {
                    if (request.isForMainFrame) {
                        loading = false
                        error = if (isFa) "صفحه باز نشد (کد ${failure.errorCode}). اتصال اینترنت را بررسی کنید." else "Page failed to load (${failure.errorCode}). Check your connection."
                    }
                }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                    if (request.isForMainFrame && response.statusCode >= 400) {
                        loading = false
                        error = if (isFa) "سایت پاسخ HTTP ${response.statusCode} داد." else "Website returned HTTP ${response.statusCode}."
                    }
                }
                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, sslError: SslError) {
                    handler.cancel()
                    loading = false
                    error = if (isFa) "اتصال امن برقرار نشد." else "Secure connection failed."
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
            }
        }
    }
    LaunchedEffect(web, loadAttempt, loading) {
        if (loading) {
            delay(25_000)
            if (loading && !rendererGone) {
                loading = false
                web.stopLoading()
                error = if (isFa) "صفحه در زمان تعیین‌شده نمایش داده نشد. دوباره تلاش کنید." else "Page did not render in time. Retry."
            }
        }
    }
    fun navigateTo(url: String) {
        visited = url
        address = url
        error = null
        progress = 0
        loading = true
        loadAttempt++
        if (rendererGone) {
            rendererGone = false
            rendererGeneration++
        } else web.loadUrl(url)
    }
    fun openAddress() {
        val url = safeNovaWebUrl(address)
        if (url == null) error = if (isFa) "آدرس HTTPS معتبر وارد کنید." else "Enter a valid HTTPS address."
        else { focusManager.clearFocus(); navigateTo(url) }
    }
    fun leaveBrowser(keepSession: Boolean) {
        if (keepSession) {
            session.lastUrl = safeNovaWebUrl(visited)
            if (!rendererGone) {
                val snapshot = Bundle()
                session.history = runCatching { web.saveState(snapshot) }.getOrNull()?.let { snapshot }
            }
        } else session.clear()
        onBack()
    }
    fun browserBack() {
        if (!rendererGone && web.canGoBack()) web.goBack() else leaveBrowser(true)
    }
    fun reload() {
        if (rendererGone) navigateTo(safeNovaWebUrl(visited) ?: safeStart)
        else { error = null; progress = 0; loading = true; loadAttempt++; web.reload() }
    }
    fun external() {
        val url = Uri.parse(safeNovaWebUrl(visited) ?: safeStart)
        val chrome = runCatching {
            CustomTabsIntent.Builder().setShowTitle(true).build().apply {
                intent.setPackage("com.android.chrome")
            }.launchUrl(context, url)
        }
        if (chrome.isFailure) {
            runCatching { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, url) }
                .recoverCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
                .onFailure { error = if (isFa) "مرورگر در دسترس نیست." else "No browser available." }
        }
    }
    fun sharePage() {
        val url = safeNovaWebUrl(visited) ?: return
        runCatching {
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
            }, null))
        }.onFailure { error = if (isFa) "اشتراک‌گذاری در دسترس نیست." else "Sharing unavailable." }
    }
    BackHandler { browserBack() }
    Scaffold(topBar = {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
            title = { Text(if (isFa) "مرورگر داخلی نوا" else "NOVA Browser", style = MaterialTheme.typography.titleMedium) },
            navigationIcon = {
                IconButton(onClick = { leaveBrowser(true) }) {
                    Icon(Icons.Rounded.KeyboardArrowDown, if (isFa) "کوچک کردن و بازگشت" else "Minimize and return")
                }
            },
            actions = {
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, if (isFa) "گزینه‌ها" else "Options") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false },
                        modifier = Modifier.novaWaterPanel(seed = 24, contrast = true),
                        shape = RoundedCornerShape(24.dp),
                        // This independent popup cannot sample native WebView pixels; use a readable translucent body.
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp, shadowElevation = 0.dp
                    ) {
                        DropdownMenuItem(text = { Text(if (isFa) "باز کردن با Chrome یا مرورگر گوشی" else "Open with Chrome or device browser") },
                            leadingIcon = { Icon(Icons.Rounded.OpenInBrowser, contentDescription = null) },
                            onClick = { menuOpen = false; external() })
                        DropdownMenuItem(text = { Text(if (isFa) "اشتراک‌گذاری لینک" else "Share link") },
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                            onClick = { menuOpen = false; sharePage() })
                    }
                }
                IconButton(onClick = { leaveBrowser(false) }) { Icon(Icons.Rounded.Close, if (isFa) "بستن مرورگر" else "Close browser") }
            }
        )
    }, bottomBar = {
        Surface(
            color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 5.dp)
                .novaWaterPanel(seed = 28), shape = RoundedCornerShape(28.dp)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { navigateTo(safeStart) }, integrated = true) { Icon(Icons.Rounded.Home, if (isFa) "صفحهٔ آغازین" else "Start page") }
                    IconButton(onClick = { sharePage() }, integrated = true) { Icon(Icons.Rounded.Share, if (isFa) "اشتراک‌گذاری" else "Share") }
                    IconButton(onClick = { external() }, integrated = true) { Icon(Icons.Rounded.OpenInBrowser, if (isFa) "مرورگر گوشی" else "Device browser") }
                }
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)) {
                    // A single glass navigation capsule, with a second row on very narrow screens.
                    val inline = maxWidth >= 320.dp
                    val secure = error == null && !loading && safeNovaWebUrl(visited) != null
                    Column(Modifier.fillMaxWidth().novaWaterPanel(seed = 26).padding(5.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (!inline) {
                            NovaBrowserAddressField(address, { address = it }, secure, isFa,
                                onGo = { openAddress() }, modifier = Modifier.fillMaxWidth())
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (inline) Arrangement.spacedBy(2.dp) else Arrangement.SpaceEvenly) {
                            IconButton(onClick = { web.goBack() }, enabled = canGoBack && !rendererGone,
                                modifier = Modifier.size(44.dp), integrated = true) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, if (isFa) "صفحهٔ قبلی" else "Previous page")
                            }
                            IconButton(onClick = { web.goForward() }, enabled = canGoForward && !rendererGone,
                                modifier = Modifier.size(44.dp), integrated = true) {
                                Icon(Icons.Rounded.ArrowForward, if (isFa) "صفحهٔ بعدی" else "Next page")
                            }
                            if (inline) {
                                NovaBrowserAddressField(address, { address = it }, secure, isFa,
                                    onGo = { openAddress() }, modifier = Modifier.weight(1f))
                            }
                            IconButton(onClick = { reload() }, modifier = Modifier.size(44.dp), integrated = true) {
                                Icon(Icons.Rounded.Refresh, if (isFa) "بارگذاری مجدد" else "Reload")
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(visible = loading, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                val track = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(6.dp))
                if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = track)
                else LinearProgressIndicator(modifier = track)
            }
            error?.let { message ->
                Surface(color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.86f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).novaLiquidGlass(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton(onClick = { navigateTo(safeNovaWebUrl(visited) ?: START_URL) }) { Text(if (isFa) "تلاش مجدد" else "Retry") }
                        TextButton(onClick = { external() }) { Text(if (isFa) "باز کردن در مرورگر دستگاه" else "Open in device browser") }
                    }
                }
            }
            if (!rendererGone) {
                // Only the surrounding native frame is glass; the actual website stays opaque and interactive.
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
                    .novaWaterPanel(seed = 22).padding(4.dp)) {
                key(web) {
                    AndroidView(factory = {
                        web.apply {
                            val saved = session.history
                            session.history = null
                            if (saved == null || runCatching { restoreState(saved) }.getOrNull() == null) {
                                loadUrl(safeNovaWebUrl(visited) ?: safeStart)
                            } else {
                                syncHistory(this)
                                url?.let { current -> safeNovaWebUrl(current)?.let { visited = it; address = it } }
                            }
                        }
                    }, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)),
                        onRelease = { released ->
                            if (!rendererDead.value) released.stopLoading()
                            released.destroy()
                        })
                }
                }
            } else Spacer(Modifier.weight(1f))
        }
    }
}

/** Editable address field; the original HTTPS validation and Go callback remain outside this visual component. */
@Composable
private fun NovaBrowserAddressField(
    address: String,
    onAddressChange: (String) -> Unit,
    secure: Boolean,
    isFa: Boolean,
    onGo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.novaLiquidGlass(20.dp).padding(start = 7.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(if (secure) Icons.Rounded.Lock else Icons.Rounded.Language,
            contentDescription = null, modifier = Modifier.size(15.dp), tint = colors.onSurfaceVariant)
        BasicTextField(
            value = address, onValueChange = onAddressChange, singleLine = true,
            modifier = Modifier.weight(1f).semantics { contentDescription = if (isFa) "آدرس وب" else "Web address" },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                    if (address.isEmpty()) Text("https://", style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant, maxLines = 1)
                    inner()
                }
            }
        )
        IconButton(onClick = onGo, modifier = Modifier.size(36.dp), integrated = true) {
            Icon(Icons.Rounded.ArrowForward, if (isFa) "باز کردن آدرس" else "Go to address", modifier = Modifier.size(19.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaConnectionsScreen(language: AppLanguage, onBack: () -> Unit, onOpenWeb: () -> Unit, onOpenProviders: () -> Unit) {
    val isFa = language == AppLanguage.FA
    Scaffold(topBar = {
        TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            title = { Text(if (isFa) "اتصالات" else "Connections") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 61),
                color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isFa) "حالت شخصی" else "Personal mode", style = MaterialTheme.typography.titleLarge)
                    Text(if (isFa) "حساب NOVA الزامی نیست." else "No NOVA account required.")
                }
            }
            Surface(modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 61),
                color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ChatGPT Web", style = MaterialTheme.typography.titleLarge)
                    Text(if (isFa) "مرورگر مستقل؛ اتصال خودکار به مکالمات فعال نیست." else "Separate browser; automated chat integration is not enabled.")
                    Button(onClick = onOpenWeb) { Text(if (isFa) "باز کردن WebView" else "Open WebView") }
                }
            }
            Surface(modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 61),
                color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isFa) "سرویس‌های API" else "API providers", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = onOpenProviders) { Text(if (isFa) "مدیریت سرویس‌ها" else "Manage providers") }
                }
            }
            Surface(modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 61),
                color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isFa) "سرور و سطح دسترسی" else "Server & access", style = MaterialTheme.typography.titleLarge)
                    Text(if (isFa) "مدیریت کاربران و سرور چندکاربره در این نسخه فعال نیست." else "Multi-user server and role management are not enabled in this version.")
                }
            }
        }
    }
}
