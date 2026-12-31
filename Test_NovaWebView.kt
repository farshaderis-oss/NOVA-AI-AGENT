package com.example.novaaiagent

import com.example.novaaiagent.feature.chat.safeNovaWebUrl
import com.example.novaaiagent.platform.tools.WebFetchPreviewTool
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class Test_NovaWebView {
    @Test fun acceptsHttpsAndHost() {
        assertEquals("https://chatgpt.com/", safeNovaWebUrl("https://chatgpt.com/"))
        assertEquals("https://example.com", safeNovaWebUrl("example.com"))
        assertEquals("https://example.com/path?q=1", safeNovaWebUrl(" https://example.com/path?q=1 "))
    }

    @Test fun blocksUntrustedSchemesCredentialsAndMalformedUrls() {
        listOf("", "http://example.com", "file:///data/local", "javascript:alert(1)",
            "https://user:pass@example.com", "https://", "https://example.com:99999",
            "https://example.com\\fake", "https://example.com /path").forEach {
            assertNull(it, safeNovaWebUrl(it))
        }
    }
    @Test fun browserSessionClearDropsPreviousLocation() {
        val session = com.example.novaaiagent.feature.chat.NovaBrowserSession()
        session.lastUrl = "https://example.com/previous"
        session.clear()
        assertNull(session.lastUrl)
        assertNull(session.history)
    }

    @Test fun previewPrefersSameOriginMetadataImage() {
        val page = "https://example.com/articles/read".toHttpUrl()
        val html = """<img src="/fallback.png"><meta content="/hero.jpg" property="og:image">"""
        assertEquals("https://example.com/hero.jpg", WebFetchPreviewTool.findPreviewImage(page, html)?.toString())
    }

    @Test fun previewRejectsUnsafeOrCrossOriginImages() {
        val page = "https://example.com/".toHttpUrl()
        listOf("https://other.example/hero.jpg", "http://example.com/photo.png",
            "https://user:pass@example.com/hero.jpg", "https://example.com:8443/photo.png",
            "data:image/png;base64,abc", "file:///test.png").forEach { url ->
            assertNull(WebFetchPreviewTool.findPreviewImage(page, """<img src="$url">"""))
        }
        assertEquals("https://example.com/p.png", WebFetchPreviewTool.findPreviewImage(page, """<img src="/p.png">""")?.toString())
    }

}
