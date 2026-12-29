package com.example.novaaiagent

import com.example.novaaiagent.feature.chat.safeNovaWebUrl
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
}
