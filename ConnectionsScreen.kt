package com.example.novaaiagent.feature.connections

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.ui.components.NovaPageIntro

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionsScreen(
    language: AppLanguage,
    onOpenProviders: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isFa = language == AppLanguage.FA
    var browserFailed by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (isFa) "اتصالات" else "Connections") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = if (isFa) "بازگشت" else "Back"
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                NovaPageIntro(
                    title = if (isFa) "مدیریت اتصال‌ها" else "Manage connections",
                    description = if (isFa)
                        "NOVA شخصی است؛ اتصال به سرویس‌ها و مدیریت کاربران از هم جدا هستند."
                    else
                        "NOVA is personal. Service connections and user access are separate."
                )
            }
            item {
                ConnectionCard(
                    title = if (isFa) "حالت شخصی" else "Personal mode",
                    status = if (isFa) "بدون نیاز به حساب NOVA" else "No NOVA account required",
                    description = if (isFa)
                        "برای استفاده از دستیار روی این دستگاه، ثبت‌نام یا ورود به حساب NOVA لازم نیست."
                    else
                        "Use the assistant on this device without creating or signing into a NOVA account."
                )
            }
            item {
                ConnectionCard(
                    title = "ChatGPT • Web",
                    status = if (isFa) "مرورگر خارجی · دستی" else "External browser · manual",
                    description = if (isFa)
                        "در مرورگر یا برنامه رسمی وارد حساب خود شوید. انتقال پیام و پاسخ دستی است؛ NOVA نشست ورود شما را نمی‌خواند."
                    else
                        "Sign in using your browser or the official app. Transfer prompts and replies manually; NOVA does not read your login session."
                ) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            browserFailed = false
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/"))
                                        .addCategory(Intent.CATEGORY_BROWSABLE)
                                )
                            } catch (_: ActivityNotFoundException) {
                                browserFailed = true
                            } catch (_: SecurityException) {
                                browserFailed = true
                            }
                        }
                    ) {
                        Text(if (isFa) "باز کردن ChatGPT" else "Open ChatGPT")
                    }
                    if (browserFailed) {
                        Text(
                            if (isFa) "باز کردن لینک ممکن نبود. در مرورگر به chatgpt.com بروید."
                            else "Could not open the link. Visit chatgpt.com in your browser.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            item {
                ConnectionCard(
                    title = if (isFa) "اتصال به مدل‌های هوش مصنوعی" else "AI model connections",
                    status = if (isFa) "مدیریت در ارائه‌دهندگان" else "Managed in Providers",
                    description = if (isFa)
                        "کلیدهای API، سرور LAN، مدل‌های محلی و آزمایش اتصال از صفحه ارائه‌دهندگان مدیریت می‌شوند."
                    else
                        "Manage API keys, LAN servers, local models and live connection tests in Providers."
                ) {
                    OutlinedButton(onClick = onOpenProviders, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isFa) "مدیریت ارائه‌دهندگان" else "Manage providers")
                    }
                }
            }
            item {
                ConnectionCard(
                    title = if (isFa) "سرور و دسترسی کاربران" else "Server & user access",
                    status = if (isFa) "غیرفعال · نیازمند سرور" else "Inactive · server required",
                    description = if (isFa)
                        "در نسخه فعلی سرور مدیریت کاربران، دعوت‌نامه و نقش‌های دسترسی وجود ندارد. هیچ اتصال ورودی از این صفحه فعال نمی‌شود."
                    else
                        "This version has no user-management server, invitations or access roles. This page does not enable inbound connections."
                )
            }
        }
    }
}

@Composable
private fun ConnectionCard(
    title: String,
    status: String,
    description: String,
    actions: @Composable () -> Unit = {}
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(status, style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(description, style = MaterialTheme.typography.bodyMedium)
            actions()
        }
    }
}
