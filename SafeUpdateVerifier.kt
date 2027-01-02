package com.example.novaaiagent.core.security

enum class UpdateKind {
    APP,
    MODEL,
    CONFIG,
    KNOWLEDGE
}

data class UpdatePackage(
    val kind: UpdateKind,
    val versionCode: Int,
    val requiredBytes: Long,
    val expectedSha256: String,
    val actualSha256: String,
    val signatureVerified: Boolean
)

sealed class UpdateVerificationResult {
    data class Ready(val requiresExplicitUserInstall: Boolean) : UpdateVerificationResult()
    data class Rejected(val reasonCode: String) : UpdateVerificationResult()
}

/**
 * Separates app, model, config, and knowledge updates with strict integrity,
 * signature, storage headroom, and monotonic version checks. Never allows
 * silent APK installation.
 */
object SafeUpdateVerifier {
    const val MIN_HEADROOM_BYTES: Long = 128L * 1024L * 1024L
    private val SHA256_HEX = Regex("[0-9a-fA-F]{64}")

    fun verify(
        pkg: UpdatePackage,
        currentVersionCode: Int,
        availableStorageBytes: Long
    ): UpdateVerificationResult {
        if (pkg.versionCode <= currentVersionCode) {
            return UpdateVerificationResult.Rejected("DOWNGRADE_OR_SAME_VERSION")
        }
        if (!SHA256_HEX.matches(pkg.expectedSha256) || !SHA256_HEX.matches(pkg.actualSha256) ||
            !pkg.expectedSha256.equals(pkg.actualSha256, ignoreCase = true)) {
            return UpdateVerificationResult.Rejected("SHA256_MISMATCH")
        }
        if ((pkg.kind == UpdateKind.APP || pkg.kind == UpdateKind.MODEL) && !pkg.signatureVerified) {
            return UpdateVerificationResult.Rejected("SIGNATURE_UNVERIFIED")
        }
        if (pkg.requiredBytes <= 0L || availableStorageBytes < 0L) {
            return UpdateVerificationResult.Rejected("INVALID_STORAGE_SIZE")
        }
        // Subtract only after checking headroom; adding untrusted sizes can overflow Long.
        if (availableStorageBytes < MIN_HEADROOM_BYTES ||
            pkg.requiredBytes > availableStorageBytes - MIN_HEADROOM_BYTES) {
            return UpdateVerificationResult.Rejected("INSUFFICIENT_STORAGE")
        }
        return UpdateVerificationResult.Ready(requiresExplicitUserInstall = pkg.kind == UpdateKind.APP)
    }
}
