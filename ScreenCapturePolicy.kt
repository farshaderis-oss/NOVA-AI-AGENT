package com.example.novaaiagent.platform.media

object ScreenCapturePolicy {
    const val REQUIRES_PER_SESSION_CONSENT = true
    const val ML_KIT_SUPPORTS_PERSIAN_OCR = false

    fun explanationFa(): String {
        return "در اندروید 14 به بعد، ضبط صفحه (MediaProjection) در هر جلسه نیازمند تأیید مجدد کاربر است و ذخیره دائمی توکن مجاز نیست. همچنین ML Kit OCR از زبان فارسی پشتیبانی نمی‌کند؛ بنابراین پس از تأیید شما، تحلیل متن/تصویر صفحه از طریق Gemini Multimodal انجام می‌شود."
    }

    fun explanationEn(): String {
        return "On Android 14+, MediaProjection requires fresh user consent per session. Also, ML Kit on-device OCR does not support Persian script, so screen understanding uses Gemini Multimodal after explicit consent."
    }
}
