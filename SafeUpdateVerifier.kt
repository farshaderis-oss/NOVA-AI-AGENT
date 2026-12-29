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

    fun verify(
        pkg: UpdatePackage,
        currentVersionCode: Int,
        availableStorageBytes: Long
    ): UpdateVerificationResult {
        if (pkg.versionCode <= currentVersionCode) {
            return UpdateVerificationResult.Rejected("DOWNGRADE_OR_SAME_VERSION")
        }
        if (pkg.expectedSha256.isBlank() || !pkg.expectedSha256.equals(pkg.actualSha256, ignoreCase = true)) {
            return UpdateVerificationResult.Rejected("SHA256_MISMATCH")
        }
        if ((pkg.kind == UpdateKind.APP || pkg.kind == UpdateKind.MODEL) && !pkg.signatureVerified) {
            return UpdateVerificationResult.Rejected("SIGNATURE_UNVERIFIED")
        }
        if (availableStorageBytes < pkg.requiredBytes + MIN_HEADROOM_BYTES) {
            return UpdateVerificationResult.Rejected("INSUFFICIENT_STORAGE")
        }
        return UpdateVerificationResult.Ready(requiresExplicitUserInstall = pkg.kind == UpdateKind.APP)
    }
}
