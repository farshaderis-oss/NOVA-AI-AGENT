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

    @Test
    fun rejectsMalformedHashesAndOverflowingStorageEstimates() {
        val hash = "a".repeat(64)
        val valid = UpdatePackage(UpdateKind.APP, 10, 1L, hash, hash, true)
        val headroom = SafeUpdateVerifier.MIN_HEADROOM_BYTES
        assertEquals(UpdateVerificationResult.Rejected("SHA256_MISMATCH"),
            SafeUpdateVerifier.verify(valid.copy(expectedSha256 = "abc", actualSha256 = "abc"), 9, Long.MAX_VALUE))
        assertEquals(UpdateVerificationResult.Rejected("SHA256_MISMATCH"),
            SafeUpdateVerifier.verify(valid.copy(expectedSha256 = "z".repeat(64), actualSha256 = "z".repeat(64)), 9, Long.MAX_VALUE))
        for (invalid in listOf(0L, -1L, Long.MIN_VALUE)) {
            assertEquals(UpdateVerificationResult.Rejected("INVALID_STORAGE_SIZE"),
                SafeUpdateVerifier.verify(valid.copy(requiredBytes = invalid), 9, Long.MAX_VALUE))
        }
        assertEquals(UpdateVerificationResult.Rejected("INVALID_STORAGE_SIZE"),
            SafeUpdateVerifier.verify(valid, 9, -1L))
        assertEquals(UpdateVerificationResult.Rejected("INSUFFICIENT_STORAGE"),
            SafeUpdateVerifier.verify(valid.copy(requiredBytes = Long.MAX_VALUE), 9, Long.MAX_VALUE))
        assertTrue(SafeUpdateVerifier.verify(valid, 9, headroom + 1L) is UpdateVerificationResult.Ready)
    }
}
