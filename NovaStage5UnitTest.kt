package com.example.novaaiagent

import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.platform.media.MediaHelper
import com.example.novaaiagent.platform.media.ScreenCapturePolicy
import com.example.novaaiagent.platform.notifications.NovaNotificationListenerService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaStage5UnitTest {

    @Test
    fun screenCapturePolicyStatesRealAndroidLimits() {
        assertTrue(ScreenCapturePolicy.REQUIRES_PER_SESSION_CONSENT)
        assertFalse(ScreenCapturePolicy.ML_KIT_SUPPORTS_PERSIAN_OCR)
        assertTrue(ScreenCapturePolicy.explanationFa().isNotBlank())
        assertTrue(ScreenCapturePolicy.explanationEn().isNotBlank())
    }

    @Test
    fun aiRequestSupportsOptionalMultimodalImage() {
        val req = AiRequest(
            model = "gemini-2.5-flash",
            systemInstruction = "Inspect",
            history = emptyList(),
            userPrompt = "Describe image",
            imageBase64 = "ZmFrZQ==",
            imageMimeType = "image/jpeg"
        )
        assertEquals("image/jpeg", req.imageMimeType)
        assertTrue(MediaHelper.MAX_IMAGE_BYTES <= 2_000_000)
    }

    @Test
    fun notificationBufferStartsAndClearsCleanly() {
        NovaNotificationListenerService.clearBuffer()
        assertTrue(NovaNotificationListenerService.recentNotifications.value.isEmpty())
    }
}
