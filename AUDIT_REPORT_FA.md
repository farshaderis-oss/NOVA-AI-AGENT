# گزارش ممیزی نسخه یکپارچه `v0.6.0-unified`

این گزارش ممیزی ایستا (Static Audit) روی بسته Root-flat نسخه `v0.6.0-unified` است. اجرای واقعی Gradle/Android SDK روی **GitHub Actions (`ubuntu-latest`)** انجام می‌شود.

## ۱. بررسی ایمنی و کلیدها
- هیچ کلید API ثابتی (`AIza...` یا `sk-or-v1-...`) در کد وجود ندارد.
- کلیدهای OpenRouter، Gemini و سرور محلی با `AES-256-GCM` در Android Keystore (`SecureStorageManager`) ذخیره می‌شوند.
- کلید `android.enableJetifier=true` در `gradle.properties` فعال نیست (سازگار با MediaPipe `tasks-genai:0.10.22`).

## ۲. بررسی سینتکس Kotlin و رشته‌ها
- رفع ۲ خطای کوتیشن escape نشده در `AgentOrchestrator.kt` و `MemoryTools.kt`.
- رفع ۳ خطای `Unsupported escape sequence` در `AgentOrchestrator.kt` (`\S+`)، `GeminiApiProvider.kt` (`\s+`) و `WebTools.kt` (`\s+`).
- اسکن خودکار برای نبود `TODO`، نبود `runBlocking`، تعادل براکت‌ها/پرانتزها و نبود نام کلاس تکراری.

## ۳. بررسی Manifest و منابع XML
- اضافه شدن `<uses-native-library android:name="libOpenCL.so" android:required="false" />` و `libOpenCL-pixel.so` برای MediaPipe.
- تمام فایل‌های XML در ریشه و پوشه `res` با نام‌گذاری استاندارد Root-flat نگه‌داری می‌شوند و توسط `android.yml` کپی می‌شوند.

## ۴. هشدار Google Play Protect
- وجود `NovaNotificationListenerService` در APKهای سایدلود ممکن است باعث هشدار بررسی Play Protect شود؛ اگر هدف نصب بدون هشدار برای تست ساده است، می‌توانید در یک flavor مجزا این سرویس را غیرفعال کنید (جزئیات در `README_SETUP_FA.md`).
