package com.example.novaaiagent

import com.example.novaaiagent.core.security.SafeUpdateVerifier
import com.example.novaaiagent.core.security.UpdateKind
import com.example.novaaiagent.core.security.UpdatePackage
import com.example.novaaiagent.core.security.UpdateVerificationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_SafeUpdateVerifier {
    @Test
    fun enforcesIntegritySignatureStorageAndNoSilentApkInstall() {
        val hash = "a".repeat(64)
        val validApp = UpdatePackage(UpdateKind.APP, 10, 50_000_000L, hash, hash, true)
        val ok = SafeUpdateVerifier.verify(validApp, 9, 500_000_000L)
        assertTrue(ok is UpdateVerificationResult.Ready)
        assertTrue((ok as UpdateVerificationResult.Ready).requiresExplicitUserInstall)

        assertEquals(
            UpdateVerificationResult.Rejected("DOWNGRADE_OR_SAME_VERSION"),
            SafeUpdateVerifier.verify(validApp.copy(versionCode = 9), 9, 500_000_000L)
        )
        assertEquals(
            UpdateVerificationResult.Rejected("SHA256_MISMATCH"),
            SafeUpdateVerifier.verify(validApp.copy(actualSha256 = "b".repeat(64)), 9, 500_000_000L)
        )
        assertEquals(
            UpdateVerificationResult.Rejected("SIGNATURE_UNVERIFIED"),
            SafeUpdateVerifier.verify(validApp.copy(signatureVerified = false), 9, 500_000_000L)
        )
        assertEquals(
            UpdateVerificationResult.Rejected("INSUFFICIENT_STORAGE"),
            SafeUpdateVerifier.verify(validApp, 9, 10_000_000L)
        )
    }
}
