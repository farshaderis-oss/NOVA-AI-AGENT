# NOVA AI AGENT ANDROID — Project Status (`v0.6.1-livemonitor`)

- **Package:** `com.example.novaaiagent`
- **Version:** `0.6.0-unified` (`versionCode = 7`)
- **Repository:** `farshaderis-oss/NOVA-AI-AGENT`
- **Toolchain:** JDK 17 (`temurin`), Gradle `8.10.2`, AGP `8.8.2`, Kotlin `2.1.0`, KSP `2.1.0-1.0.29`, `compileSdk`/`targetSdk` `35`, `minSdk` `26`.

## Integrated Capabilities
1. **OpenRouter Unified API + Auto-Failover:**
   - Single encrypted key (`sk-or-v1-...`) stored via `SecureStorageManager` (AES-256-GCM / Android Keystore).
   - `OpenRouterProvider.kt` + `FallbackChainManager.kt` auto-rotate on HTTP `429`, `402`, `404`, `502`, `503`, `504`, or network timeouts with per-model cooldown tracking.
   - Live free-model refresh (`GET https://openrouter.ai/api/v1/models` filtering `:free`).
   - Subtle per-message model metadata & failover count indicator in `ChatScreen`.
2. **Local / LAN OpenAI-Compatible Servers:**
   - Presets in `OpenAiCompatibleProvider.kt`: Ollama (`:11434`), FreeLLMAPI (`:31415`), LM Studio (`:1234`), and Custom URL.
3. **On-Device Offline Inference (Merged from `PersianLiteAgent`):**
   - `com.google.mediapipe:tasks-genai:0.10.22` (`arm64-v8a` with graceful fallback on non-arm64 emulators).
   - `LocalInferenceEngine.kt`, `LocalInferenceProvider.kt`, and `LocalModelsScreen.kt` (SAF import `.task`/`.bin`, Load/Unload/Delete, RAM indicator).
4. **Prior Core & CI Fixes:**
   - Room Database, DataStore, 10-stage `AgentOrchestrator`, ToolRegistry, VoiceEngine (`SpeechRecognizer` + `TextToSpeech` barge-in), MediaHelper, WorkManager, NotificationListenerService.
   - Fixed all 2 quote-escape bugs (`AgentOrchestrator.kt`, `MemoryTools.kt`) and all 3 Kotlin regex-escape bugs (`AgentOrchestrator.kt`, `GeminiApiProvider.kt`, `WebTools.kt`).
5. **Tests:**
   - `NovaStateUnitTest.kt`, `NovaStage3UnitTest.kt`, `NovaStage4UnitTest.kt`, `NovaStage5UnitTest.kt`, `Test_AgentOrchestrator.kt`, `Test_OpenRouterFailover.kt`.

## Added in `v0.6.1-livemonitor`
- **Android System Back Button Fix:**
  - `NovaNavigation.kt` uses `launchSingleTop = true` + `safePopBack()` without emptying the backstack.
  - `BackHandler` on all 8 screens: `ChatScreen` closes drawer → collapses expanded monitor → requires double-press Back within 2s to exit with Toast; `SettingsScreen` closes active dialog before popping; all secondary screens pop cleanly back.
- **Floating Live Agent Monitor Card (`AgentLiveMonitorCard.kt`):**
  - PiP-style rounded card centered near the top of `ChatScreen.kt` (matching screenshot reference) and embedded inside `AgentWorkspaceScreen.kt`.
  - Collapsed mini viewport (`WebView` read-only isolated preview for `https://` URLs or animated virtual tool canvas with moving pointer/typing feedback), expand chevron `⌄`, live thinking banner, scrollable real-time `AgentActionEvent` timeline, and quick Pause / Resume / Kill Switch controls.
  - Live telemetry wired through `AgentOrchestrator.liveMonitor` and `NovaStateHolder.liveMonitor`.
- **Unit Test:** `Test_LiveMonitorBackNav.kt`.
