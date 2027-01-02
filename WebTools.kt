package com.example.novaaiagent.platform.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.novaaiagent.agent.ToolContract
import com.example.novaaiagent.agent.ToolInput
import com.example.novaaiagent.agent.ToolOutput
import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.domain.model.ToolCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl
import okhttp3.Response
import java.util.concurrent.TimeUnit

class WebFetchPreviewTool(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()
) : ToolContract {
    override val id = "web_fetch_preview"
    override val name = "Web HTTPS Preview"
    override val description = "Fetch page title/snippet safely via HTTPS (max 128KB) or open in browser"
    override val category = ToolCategory.WEB
    override val inputSchema = mapOf("url" to "HTTPS URL", "openBrowser" to "true|false")
    override val outputSchema = mapOf("title" to "String", "url" to "String")
    override val requiredPermissions = listOf("android.permission.INTERNET")
    override val riskLevel = RiskLevel.MEDIUM
    override val timeoutMs = 15000L
    override val supportsCancel = true

    override suspend fun execute(input: ToolInput): ToolOutput = withContext(Dispatchers.IO) {
        val rawUrl = input.params["url"]?.trim().orEmpty()
        if (!rawUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext ToolOutput(
                toolId = id,
                success = false,
                summaryFa = "فقط آدرس‌های امن HTTPS مجاز هستند.",
                summaryEn = "Only HTTPS URLs are permitted.",
                errorCode = "INSECURE_URL"
            )
        }
        if (input.params["openBrowser"] == "true") {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return@withContext ToolOutput(
                toolId = id,
                success = true,
                summaryFa = "لینک در مرورگر باز شد: $rawUrl",
                summaryEn = "Opened URL in browser: $rawUrl",
                data = mapOf("title" to rawUrl, "url" to rawUrl)
            )
        }
        runCatching {
            val req = Request.Builder().url(rawUrl).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@runCatching ToolOutput(
                        toolId = id,
                        success = false,
                        summaryFa = "خطای HTTP ${resp.code} هنگام خواندن صفحه.",
                        summaryEn = "HTTP ${resp.code} while fetching page.",
                        errorCode = "HTTP_${resp.code}"
                    )
                }
                val directImage = if (isSupportedImage(resp)) boundedImage(resp) else null
                val snippet = if (isSupportedImage(resp)) "" else resp.peekBody(MAX_BYTES).string()
                val previewImage = directImage ?: if (resp.request.url.isHttps && snippet.isNotEmpty()) {
                    fetchPageImage(resp.request.url, snippet)
                } else null
                val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(snippet)
                    ?.groupValues?.get(1)
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                    .orEmpty()
                val label = titleMatch.ifEmpty { rawUrl }
                ToolOutput(
                    toolId = id,
                    success = true,
                    summaryFa = "پیش‌نمایش صفحه دریافت شد: $label",
                    summaryEn = "Fetched page preview: $label",
                    data = mapOf("title" to label, "url" to resp.request.url.toString()),
                    previewImage = previewImage,
                    previewHtml = snippet.takeIf { resp.request.url.isHttps && resp.header("Content-Type").orEmpty().contains("text/html", ignoreCase = true) && it.isNotBlank() }
                )
            }
        }.getOrElse {
            ToolOutput(
                toolId = id,
                success = false,
                summaryFa = "خطای شبکه یا تایم‌اوت در دریافت صفحه.",
                summaryEn = "Network or timeout error fetching page.",
                errorCode = "NETWORK_ERROR"
            )
        }
    }

    private fun isSupportedImage(response: Response): Boolean {
        val mime = response.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase()
        return mime in setOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/avif")
    }

    private fun boundedImage(response: Response): ByteArray? {
        if (!response.request.url.isHttps || !isSupportedImage(response)) return null
        val bytes = response.peekBody(MAX_IMAGE_BYTES + 1).bytes()
        return bytes.takeIf { it.isNotEmpty() && it.size <= MAX_IMAGE_BYTES }
    }

    // Only fetch one same-origin HTTPS image from the approved, successfully retrieved page.
    // No browser cookie access, scripts, redirects or background frame recording.
    private fun fetchPageImage(page: HttpUrl, html: String): ByteArray? = runCatching {
        val candidate = findPreviewImage(page, html) ?: return@runCatching null
        val imageClient = client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(3, TimeUnit.SECONDS)
            .build()
        imageClient.newCall(Request.Builder().url(candidate).get().build()).execute().use { response ->
            if (response.isSuccessful) boundedImage(response) else null
        }
    }.getOrNull()

    companion object {
        private const val MAX_BYTES = 128L * 1024L
        private const val MAX_IMAGE_BYTES = 512L * 1024L

        internal fun findPreviewImage(page: HttpUrl, html: String): HttpUrl? {
            val tags = Regex("""<(meta|img)\b[^>]*>""", RegexOption.IGNORE_CASE)
            val attrs = Regex("""([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
            val candidates = tags.findAll(html).take(100).mapNotNull { tag ->
                val attributes = attrs.findAll(tag.value).associate { m ->
                    m.groupValues[1].lowercase() to m.groupValues.drop(2).firstOrNull { it.isNotEmpty() }.orEmpty()
                }
                val meta = tag.groupValues[1].equals("meta", ignoreCase = true)
                val label = (attributes["property"] ?: attributes["name"]).orEmpty().lowercase()
                val source = if (meta && label in setOf("og:image", "og:image:url", "twitter:image")) {
                    attributes["content"]
                } else if (!meta) attributes["src"] else null
                val target = source?.replace("&amp;", "&")?.let { page.resolve(it) } ?: return@mapNotNull null
                if (!target.isHttps || target.host != page.host || target.port != page.port ||
                    target.username.isNotEmpty() || target.password.isNotEmpty()) return@mapNotNull null
                (if (meta) 0 else 1) to target
            }.toList()
            return candidates.minByOrNull { it.first }?.second
        }
    }
}
