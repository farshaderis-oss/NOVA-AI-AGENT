package com.example.novaaiagent.feature.chat

import com.example.novaaiagent.ui.components.NovaButton as Button
import com.example.novaaiagent.ui.components.NovaIconButton as IconButton
import com.example.novaaiagent.ui.components.NovaTextButton as TextButton

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.novaaiagent.domain.model.AppLanguage

private const val START_URL = "https://chatgpt.com/"

internal fun safeNovaWebUrl(value: String): String? {
    val trimmed = value.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it == '\\' }) return null
    val normalized = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    val uri = runCatching { java.net.URI(normalized) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() ||
        uri.rawUserInfo != null || uri.port > 65535) return null
    return uri.toASCIIString()
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaWebViewScreen(language: AppLanguage, onBack: () -> Unit, initialUrl: String? = null) {
    val isFa = language == AppLanguage.FA
    val context = LocalContext.current
    val safeStart = initialUrl?.let(::safeNovaWebUrl) ?: START_URL
    var address by rememberSaveable(safeStart) { mutableStateOf(safeStart) }
    var visited by rememberSaveable(safeStart) { mutableStateOf(safeStart) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val web = remember(context) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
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
                    address = url
                    visited = url
                    canGoBack = view.canGoBack()
                }
                override fun onPageFinished(view: WebView, url: String) {
                    canGoBack = view.canGoBack()
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, failure: WebResourceError) {
                    if (request.isForMainFrame) error = if (isFa) "صفحه باز نشد. در مرورگر دستگاه امتحان کنید." else "This page could not load. Try your device browser."
                }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                    if (request.isForMainFrame && response.statusCode >= 400) {
                        error = if (isFa) "سایت این مرورگر را نپذیرفت یا خطایی رخ داد." else "The site rejected this browser or returned an error."
                    }
                }
                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, sslError: SslError) {
                    handler.cancel()
                    error = if (isFa) "اتصال امن برقرار نشد." else "Secure connection failed."
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
            }
            loadUrl(safeNovaWebUrl(visited) ?: START_URL)
        }
    }
    DisposableEffect(web) {
        onDispose { web.stopLoading(); web.destroy() }
    }
    fun openAddress() {
        val url = safeNovaWebUrl(address)
        if (url == null) error = if (isFa) "آدرس HTTPS معتبر وارد کنید." else "Enter a valid HTTPS address."
        else { error = null; web.loadUrl(url) }
    }
    fun browserBack() { if (web.canGoBack()) web.goBack() else onBack() }
    fun external() {
        val url = safeNovaWebUrl(visited) ?: START_URL
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { error = if (isFa) "مرورگر در دسترس نیست." else "No browser available." }
    }
    BackHandler { browserBack() }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (isFa) "مرورگر NOVA" else "NOVA WebView") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, if (isFa) "بازگشت به گفتگو" else "Return to chat") } },
            actions = {
                IconButton(onClick = { web.reload() }) { Icon(Icons.Rounded.Refresh, if (isFa) "بارگذاری مجدد" else "Reload") }
                IconButton(onClick = { external() }) { Icon(Icons.Rounded.OpenInBrowser, if (isFa) "مرورگر دستگاه" else "Open in device browser") }
            }
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { browserBack() }, enabled = canGoBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Browser back") }
                    OutlinedTextField(
                        value = address, onValueChange = { address = it }, modifier = Modifier.weight(1f),
                        singleLine = true, placeholder = { Text("https://") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { openAddress() })
                    )
                    IconButton(onClick = { openAddress() }) { Icon(Icons.Rounded.ArrowForward, "Go") }
                }
            }
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            error?.let { message ->
                Surface(color = MaterialTheme.colorScheme.errorContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton(onClick = { external() }) { Text(if (isFa) "باز کردن در مرورگر دستگاه" else "Open in device browser") }
                    }
                }
            }
            AndroidView(factory = { web }, modifier = Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaConnectionsScreen(language: AppLanguage, onBack: () -> Unit, onOpenWeb: () -> Unit, onOpenProviders: () -> Unit) {
    val isFa = language == AppLanguage.FA
    Scaffold(topBar = {
        TopAppBar(title = { Text(if (isFa) "اتصالات" else "Connections") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isFa) "حالت شخصی" else "Personal mode", style = MaterialTheme.typography.titleLarge)
                    Text(if (isFa) "حساب NOVA الزامی نیست." else "No NOVA account required.")
                }
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ChatGPT Web", style = MaterialTheme.typography.titleLarge)
                    Text(if (isFa) "مرورگر مستقل؛ اتصال خودکار به مکالمات فعال نیست." else "Separate browser; automated chat integration is not enabled.")
                    Button(onClick = onOpenWeb) { Text(if (isFa) "باز کردن WebView" else "Open WebView") }
                }
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isFa) "سرویس‌های API" else "API providers", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = onOpenProviders) { Text(if (isFa) "مدیریت سرویس‌ها" else "Manage providers") }
                }
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isFa) "سرور و سطح دسترسی" else "Server & access", style = MaterialTheme.typography.titleLarge)
                    Text(if (isFa) "مدیریت کاربران و سرور چندکاربره در این نسخه فعال نیست." else "Multi-user server and role management are not enabled in this version.")
                }
            }
        }
    }
}
