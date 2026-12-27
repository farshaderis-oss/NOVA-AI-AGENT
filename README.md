# NOVA AI Agent Android (v0.8.0-Pro)

## Highlights
- **33 AI Providers** via `ProviderCatalog.kt` & `ProvidersScreen.kt` (OpenRouter, Gemini, OpenAI, Anthropic, Groq, DeepSeek, Ollama, LM Studio, FreeLLMAPI, On-device MediaPipe, Custom OpenAI-compatible).
- **Offline On-Device Inference** powered by `com.google.mediapipe:tasks-genai:0.10.22` (`arm64-v8a` only; `.task` / `.bin` bundles). GGUF / LiteRT-LM entries are labeled clearly as reference formats for external runtimes such as Ollama or llama.cpp.
- **Database Safety**: Room DB v2 uses explicit `MIGRATION_1_2` without `fallbackToDestructiveMigration()`.
- **Security & Privacy**:
  - AES-256-GCM encryption via Android Keystore with unique `SecureRandom` IV and `v2:` format prefix.
  - Isolated per-provider API key storage.
  - Cloud backup and device transfer exclude encrypted shared preferences and databases.
  - `FileProvider` restricted to camera cache path (`exported="false"`).
  - Notification listener is opt-in with package allow/denylist, OTP/banking keyword filtering, and 6-hour in-memory retention.
  - `RiskPolicyEngine` enforces user approval on `MEDIUM`, `HIGH`, and `CRITICAL` actions with prompt-injection override checks.
- **CI/CD**: Single authoritative workflow at `.github/workflows/android.yml` running `testDebugUnitTest`, `lintDebug`, `assembleDebug`, and generating a SHA-256 checksum.

## Known Limitations
- Final Gradle compilation, Android Lint, and physical device testing (e.g., Xiaomi HyperOS) must be executed via GitHub Actions / Android SDK.
- Offline MediaPipe inference requires importing a compatible `.task` or `.bin` bundle manually.
