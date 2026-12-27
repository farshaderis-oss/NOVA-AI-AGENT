# راهنمای راه‌اندازی و بیلد `NOVA AI AGENT ANDROID v0.6.0-unified`

## ۱. بیلد خودکار با GitHub Actions
1. محتوای این ZIP را به صورت **Root-flat** در مخزن `farshaderis-oss/NOVA-AI-AGENT` آپلود کنید (یا از `PUSH_TO_GITHUB.ps1` استفاده کنید).
2. در تب **Actions** گیت‌هاب، workflow به نام **NOVA AI Agent Android CI** اجرا می‌شود.
3. فایل `NOVA-AI-Agent-debug-apk` پس از پاس شدن `testDebugUnitTest` و `assembleDebug` قابل دانلود است.

## ۲. تنظیم OpenRouter و Failover خودکار
1. کلید خود را از `https://openrouter.ai/settings/keys` دریافت کنید (`sk-or-v1-...`).
2. در اپلیکیشن وارد **تنظیمات > ارائه‌دهنده هوش مصنوعی** شوید و **OpenRouter** را انتخاب کنید.
3. در **تنظیمات > پیکربندی API و سرور** کلید را ذخیره کنید.
4. در **تنظیمات > انتخاب مدل و Failover** می‌توانید مدل‌های رایگان زنده را تازه‌سازی کنید، ترتیب را با ▲/▼ تغییر دهید یا Cooldown را ریست کنید.

## ۳. سرورهای محلی / LAN (Ollama، LM Studio، FreeLLMAPI)
- در **پیکربندی API و سرور** یکی از پیش‌تنظیم‌ها را انتخاب کنید:
  - **Ollama:** `http://127.0.0.1:11434/v1`
  - **FreeLLMAPI:** `http://127.0.0.1:31415/v1`
  - **LM Studio:** `http://127.0.0.1:1234/v1`
  - **Custom:** هر آدرس سازگار با OpenAI.

## ۴. مدل‌های آفلاین (MediaPipe)
- از منوی کشویی وارد **مدل‌های آفلاین** شوید.
- یک فایل مدل `.task` یا `.bin` (مانند **Gemma 3 1B IT int4**) را از حافظه دستگاه وارد و بارگذاری کنید.
- اجرای آفلاین نیازمند دستگاه **arm64-v8a** است. روی شبیه‌سازهای x86_64 از OpenRouter یا Ollama استفاده کنید.

## ۵. نکته درباره Google Play Protect
سرویس `NovaNotificationListenerService` برای خواندن اعلان‌ها با مجوز صریح کاربر طراحی شده است. در نصب‌های Debug سایدلود، Google Play Protect ممکن است هشدار بررسی امنیتی نشان دهد؛ می‌توانید «Install anyway / نصب به هر حال» را انتخاب کنید یا در یک نسخه Clean/Lite این سرویس را از Manifest حذف کنید.
