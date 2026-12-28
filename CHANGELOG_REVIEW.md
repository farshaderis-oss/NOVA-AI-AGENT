# Review changes — NOVA AI Agent v0.8.0-Pro

## Code changes
- Added a native Anthropic Messages API adapter and registered it in `NovaApp`.
- Fixed provider-specific API-key lookup for catalog providers.
- Corrected OpenRouter model rotation for HTTP 402 and 404 to match the existing tests and user-facing messages.
- Prevented disabled models from being silently re-added to failover; an all-disabled chain now stays disabled.
- Passed the active agent request into the risk-policy prompt-override detector.
- Updated the MEDIUM-risk test to match the default approval-required policy and added coverage for explicit opt-out and prompt override.
- Serialized offline-model import, unload, release and delete operations with the inference mutex.
- Made model import use a temporary file and backup/restore replacement path.
- Prevented deletion of files outside the app-private model directory.
- Moved model-directory scanning to the IO dispatcher.
- Made Android Lint a blocking GitHub Actions step.
- Removed `git push --force` from the publishing helper and added remote validation.

## Documentation changes
- Replaced stale v0.6.0/v0.6.2 project status with a v0.8.0-Pro status report.
- Added an evidence-based audit report and clarified that the Root-flat archive is reconstructed by the CI workflow.
- Clarified that the 33 provider entries are catalog profiles, not 33 separate native SDK integrations.
- Documented unimplemented notification UI wiring and remaining QA tasks.

## Verification
- All 11 XML files parsed successfully.
- GitHub Actions workflow YAML parsed successfully.
- All 70 `cp` source mappings in the workflow point to existing files.
- All 59 Kotlin files are included in the workflow copy mapping.
- Gradle build, unit tests, Android Lint and APK assembly were not run in this environment; no passing status is claimed.


## v0.8.0-Pro implementation expansion
- Extracted provider credential access into `ProviderCredentialRepository` as a first step toward feature-level state-holder decomposition.
- Secure secret writes now return durable success/failure, use synchronous commit verification, sanitize provider IDs, and surface Keystore reset warnings.
- Added opt-in notification capture controls, system Notification Access handoff, persistent package allowlist, fail-closed empty allowlist, and local-only retention policy.
- Connected ResourceGovernor to large offline-model loading and added a local SHA-256/runtime/format/size/ABI sidecar manifest.
- Added Anthropic protocol MockWebServer tests and additional policy contract tests.
- Updated CI source mappings for new implementation and tests.
- Enforced randomized AES-GCM encryption through Android Keystore-generated IVs.
- Corrected the production Anthropic endpoint to `https://api.anthropic.com/v1` instead of reusing the local server URL.
- Provider activation now stops when credential persistence fails.
- Added OpenAI-compatible protocol contract coverage and device resource diagnostics.
- Made the Notification Listener service system-bindable while retaining the platform binding permission.


## Gemini-inspired UI redesign pass
- Replaced the previous color foundation with a calmer modern light/dark palette, updated typography and a shared rounded shape system.
- Redesigned the empty Chat landing state and floating composer; added a branded navigation drawer header and streamlined the top bar.
- Applied consistent screen backgrounds and app-bar treatment across all feature screens.
- Added shared `NovaPageIntro` hierarchy to Agent, Providers, Local Models, Tools, Memory, History and Settings.
- Added live provider search by display name and ID without changing provider activation or credential flows.
- Added `NovaPageIntro.kt` to the GitHub Actions source assembly mapping.
- Device rendering, accessibility, large-font, tablet and HyperOS checks remain pending; no Android build success is claimed.
