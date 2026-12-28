# NOVA AI Agent Android (v0.9.0-UI)

## v0.9.0-UI Redesign Highlights
- **Minimal Soft Palette (`NovaTheme.kt`)**: Soft off-white light background (`#F8F9FC`) and soft charcoal dark background (`#13151A`, elevated surfaces `#1B1E26`) with generous `24.dp` cards and `28.dp` pill composer tokens.
- **Ultra-Clean Chat (`ChatScreen.kt`)**: Minimal `TopAppBar` with compact overflow menu (`MoreVert`), floating rounded **Composer** pill with collapsible **`+`** `AnimatedVisibility` tray (Gallery, Camera `TakePicture`, File picker, Agent shortcut), airy bubbles with Persian RTL `MarkdownMessageText`.
- **3-Level Progressive Disclosure (`AgentWorkspaceScreen.kt`)**: Summary/Controls → Approval & Steps → collapsible **Diagnostics & Graph** (`DeviceStatusGaugesCard` + `AgentGraphStatusCard`, collapsed by default).
- **Live View (`AgentLiveMonitorCard.kt` & `ExpandedLiveViewOverlay`)**: PiP pill card expanding into full-screen rounded card stack; closing the overlay never cancels the running Agent task.
- **All `v0.8.0-Pro` Core & CI #40 Fixes Preserved**: 33 providers, Room `MIGRATION_1_2`, `SecureStorageManager` `v2:` per-provider AES-256-GCM keys, `RiskPolicyEngine`, `LocalInferenceEngine` (`Mutex`, OOM-safe), `ResourceGovernor`, and green `NovaStage4UnitTest.kt` + `Test_OpenRouterFailover.kt`.
