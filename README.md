# NOVA AI Agent Android (v0.8.0-Pro)

## Highlights
- **33 provider profiles** via `ProviderCatalog.kt` & `ProvidersScreen.kt`. This is a catalog, not 33 separate native SDK integrations: OpenRouter, Gemini, Anthropic and on-device MediaPipe have dedicated adapters; the remaining profiles are routed through the shared OpenAI-compatible adapter and therefore require an endpoint that actually implements that protocol.
- **Offline On-Device Inference** powered by `com.google.mediapipe:tasks-genai:0.10.22` (`arm64-v8a` only; `.task` / `.bin` bundles). GGUF / LiteRT-LM entries are labeled clearly as reference formats for external runtimes such as Ollama or llama.cpp.
- **Database Safety**: Room DB v3 uses explicit `MIGRATION_1_2` and `MIGRATION_2_3` without `fallbackToDestructiveMigration()`.
- **Security & Privacy**:
  - AES-256-GCM encryption via Android Keystore with unique `SecureRandom` IV and `v2:` format prefix.
  - Isolated per-provider API key storage.
  - Cloud backup and device transfer exclude encrypted shared preferences and databases.
  - `FileProvider` restricted to camera cache path (`exported="false"`).
  - Notification listener source includes package filtering, OTP/banking keyword filtering and a six-hour in-memory buffer. However, the current archive does not yet wire an in-app setting to enable capture or configure the allowlist; capture remains disabled by default.
  - `RiskPolicyEngine` enforces user approval on `MEDIUM`, `HIGH`, and `CRITICAL` actions with prompt-injection override checks.
- **CI/CD**: The authoritative workflow runs `testCompactUnitTest`, `lintCompact`, and `assembleCompact`, validates signature and required ARM64 native engines, checks the 55,000,000-byte APK limit against the approved 52,314,419-byte baseline, and generates a SHA-256 checksum.
- **Standard ARM64 APK**: CI uploads `NOVA-ARM64-APK` as the default installable artifact. It keeps R8/resource shrinking and the validated `.compact` application ID and existing debug signing configuration, so the accepted build identity is unchanged. Upgrades require the same signing certificate; the separate legacy `.debug` app retains its private data. Production `release` retains its existing application ID and signing requirements and uses ARM64 with the same shrinking. Debug remains available for development, not as the default artifact.

- **Agent web reports:** the live status/preview floats under the crystal; completed reports are saved in their originating conversation with bounded local image/HTML previews and an explicit Open Browser action. Snapshot HTML is rendered with scripts, network, and file access disabled; it is not a full remote browser recording.

## NOVA Language Bridge
Optional Persian–English on-device translation in local model chat, powered by Google Translate via ML Kit ([translation documentation](https://developers.google.com/ml-kit/language/translation), [Google Translate](https://translate.google.com/)). Direct mode is default; Auto enables the bridge for supported small Qwen 2.5 models and Enhanced attempts it for other loaded MediaPipe models. The Persian language pack must be explicitly downloaded using Wi-Fi or the user's chosen current network (which may consume mobile data); chat requests never trigger downloads. Wi-Fi-only mode checks the active network first. The UI can stop waiting, and a pending SDK task may continue after a two-minute wait timeout. Tool commands, code, URLs and technical tokens bypass translation. Text and translated outputs are processed on-device; the ML Kit SDK may contact Google for updates and send usage/performance metrics ([ML Kit privacy](https://developers.google.com/ml-kit/terms)). Translation may introduce errors, so accuracy and latency require real-device comparisons.

## Background downloads
User-triggered model and translation-pack downloads use a non-exported Android dataSync foreground service with an ongoing Stop notification and a scoped wake lock. Navigating away or backgrounding an Activity does not cancel the service; removing the app task stops it (the ML Kit SDK may retain its own pending download). Existing checksum-verified partial language-model files are preserved. Android and vendor battery policies, force stop, and Android 15+ foreground-service time limits still apply. Other Agent/inference tasks have not been migrated to this service.

## Known Limitations
- The repository uses an intentional Root-flat source archive. `.github/workflows/android.yml` reconstructs the Android module layout before invoking Gradle; the flat filenames are not, by themselves, a project-structure defect.
- Final Gradle compilation, Android Lint, and physical-device testing (including Xiaomi HyperOS) have not been executed in this review environment. The GitHub Actions workflow is the authoritative build path.
- Offline MediaPipe inference requires importing a compatible `.task` bundle manually. A `.bin` extension alone cannot prove model compatibility; the runtime load attempt is the final compatibility check.
- `ResourceGovernor` currently reports resource conditions but is not yet integrated as a hard pre-load gate in `LocalInferenceEngine`.
- Some catalog endpoints may require vendor-specific headers, model identifiers or protocol adapters beyond the generic OpenAI-compatible contract.
