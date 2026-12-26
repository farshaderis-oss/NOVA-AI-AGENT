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
import java.util.concurrent.TimeUnit

class WebFetchPreviewTool(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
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
                data = mapOf("url" to rawUrl)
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
                val snippet = resp.peekBody(MAX_BYTES).string()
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
                    data = mapOf("title" to label, "url" to rawUrl)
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

    companion object {
        private const val MAX_BYTES = 128L * 1024L
    }
}
