# NOVA AI Agent Android — Project Status (`v0.8.0-Pro`)

- **Package:** `com.example.novaaiagent`
- **Version:** `0.8.0-Pro` (`versionCode = 10`)
- **Repository:** `farshaderis-oss/NOVA-AI-AGENT`
- **Toolchain:** JDK 17, Gradle 8.10.2 (provided by GitHub Actions), AGP 8.8.2, Kotlin 2.2.21, KSP 2.2.21-2.0.4, `compileSdk` / `targetSdk` 35, `minSdk` 26.
- **Archive layout:** Root-flat source files are intentional. `.github/workflows/android.yml` copies each file into its package/resource path before building the `:app` module.

## Implemented code paths

1. **AI provider routing**
   - OpenRouter, Gemini, Anthropic Messages API and on-device MediaPipe have dedicated adapters.
   - Other provider catalog entries use the shared OpenAI-compatible adapter; protocol compatibility and vendor-specific endpoint requirements must be verified per provider.
   - Provider-specific API keys are read from `SecureStorageManager`.
2. **OpenRouter failover**
   - Cooldown state is maintained per model.
   - HTTP 401 is treated as an account authentication failure; 402, 404, 429, 502, 503, 504 and network failures can rotate to another candidate.
   - Explicitly disabled models are no longer reintroduced as the preferred candidate. If every model is disabled, no model is silently enabled.
3. **Agent safety**
   - Risk policy is applied before tool execution.
   - The user's task text is now passed into the policy's prompt-override detector.
   - MEDIUM/HIGH actions require approval by default; CRITICAL actions require critical confirmation. The explicit `requireApprovalForRisky=false` configuration may allow MEDIUM actions.
4. **Offline model lifecycle**
   - MediaPipe Tasks GenAI integration targets `.task` / `.bin` runtime loading on `arm64-v8a`.
   - Model import is serialized with inference lifecycle operations and uses a temporary file before replacing an existing import.
   - Unload, memory release and deletion operations are serialized with model loading.
   - Deletion is restricted to the app-private model directory; scanning a user Downloads/Documents file does not authorize deleting the original.
5. **Security / privacy**
   - API key storage uses AES/GCM/NoPadding with Android Keystore and random 96-bit IVs.
   - FileProvider is non-exported and exposes only the configured camera cache path.
   - Notification listener capture remains disabled by default. In-app consent and allowlisting are now wired; empty allowlists block all capture.
6. **CI**
   - The workflow reconstructs the app module, runs unit tests, runs Android Lint, assembles a debug APK and computes SHA-256.
   - Android Lint is a blocking CI step.
7. **Notification privacy controls**
   - Capture is opt-in, requires Android Notification Access, and fails closed unless at least one package is allowlisted.
   - Consent and allowlist are persisted locally; a one-tap disable/clear action is provided in Settings.
8. **Offline model integrity and resource gating**
   - App-imported models receive a local manifest with runtime, format, size, ABI and SHA-256. Integrity is checked before load.
   - ResourceGovernor blocks loading models of at least 1 GiB when free RAM, battery or thermal conditions are unsafe.
9. **State/data boundary**
   - Provider credential operations are extracted into `ProviderCredentialRepository`; storage writes return verifiable success/failure and disclose Keystore reset.
10. **Protocol QA**
   - Added MockWebServer contract tests for Anthropic Messages endpoint, headers, payload and missing-key behavior.

## UI/UX redesign — Gemini-inspired NOVA experience

- Reworked the visual foundation with a modern light/dark palette, softer neutral backgrounds, higher-contrast surfaces, rounded component shapes and refreshed typography.
- Rebuilt the Chat landing state around a clear greeting, concise assistant positioning and horizontally scrollable quick actions for Agent, Live Voice and role selection.
- Redesigned the composer as a floating rounded surface with attachment, camera, voice and Agent actions; send is disabled until there is text or an attachment.
- Refined the navigation drawer with a branded workspace header and clearer grouping of core destinations.
- Standardized screen backgrounds and app-bar surfaces across Chat, Agent Workspace, Live Voice, Providers, Local Models, Tools, Memory, History and Settings.
- Added consistent page-introduction components and descriptions to the main management screens.
- Added provider search by display name or provider ID while preserving existing provider selection and credential flows.
- Preserved Persian RTL / English LTR, existing state-holder callbacks, dialogs, permissions and feature navigation.
- Updated the GitHub Actions source-copy map for the new `NovaPageIntro.kt` component.

## Changes made during this review

- Added `AnthropicApiProvider.kt` and registered the native Messages API adapter.
- Fixed generic provider key lookup so configured provider-specific keys are used rather than returning an empty key.
- Corrected OpenRouter failover behavior to match the existing failover tests and documented intent for 402/404.
- Prevented disabled preferred models and all-disabled chains from silently re-enabling a model.
- Updated the MEDIUM-risk test to match the actual default policy (approval required), and added tests for explicit opt-out and prompt-override detection.
- Passed the task prompt into the agent risk policy.
- Serialized local model import/unload/delete operations with the inference mutex and protected user-owned external files from deletion.
- Made Android Lint blocking in CI.
- Replaced the GitHub publishing script's `git push --force` with a guarded, non-force push.

## Not yet verified

- Gradle compilation, unit-test execution, lint, APK assembly and SHA-256 generation have **not** been run in this review environment because Gradle and the Android SDK are not installed here.
- No physical-device test has been performed. RTL/LTR switching is implemented in `MainActivity`; visual regression, TalkBack, font scaling, tablet layouts and HyperOS validation remain device QA tasks.
- Notification capture UI wiring, resource governor integration, broader provider conformance tests, Room migration tests and architectural decomposition of `NovaStateHolder` remain follow-up work.


## Integrated pre-release validation

- PR 60 combines the multi-agent development and audit branches. Build 231 verified unit tests, Android Lint, committed Room v4 schema, and signed ARM64 compact APK (52,494,643 bytes). Those checks are CI, not a physical-device test.
- The compact package remains `com.example.novaaiagent.compact` with its existing test signing path. Never advertise that test signer as a production certificate.
- Production package is `com.example.novaaiagent`. Release build has R8/resource shrinking and ARM64 filtering. For an explicit local signing operation, set all four environment variables: `NOVA_RELEASE_STORE_FILE`, `NOVA_RELEASE_STORE_PASSWORD`, `NOVA_RELEASE_KEY_ALIAS`, `NOVA_RELEASE_KEY_PASSWORD`. Keep the keystore and secret values outside the repository and logs. A partially supplied configuration fails; no debug-signing fallback for release.
- CI validates unsigned release APK/AAB, R8 mapping, package, non-debuggable state, native libraries and size. Unsigned outputs are not installable/release-distributable artifacts.
- Backup policy excludes app files/preferences/databases and device-protected domains for automatic backup and transfer; user-directed model copies and explicit exports are not deleted or changed.
- Release blockers: physical-device regression (4/8 GB RAM, Persian/English, TranslateGemma and ML Kit, offline downloads/resume and URI access, provider failover, background activity, UI), real production signing certificate and signed artifact verification, and scoped-storage migration if Play distribution is intended. Existing all-files access is not a new permission and is not approved by this checklist for Play distribution. No Play publishing is implied.
