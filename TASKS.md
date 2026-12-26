# MAX AI / JARVIS — Spatial Frontend v2.0 Rewrite Tasks

- [x] Task 0: Read-only audit of all `ui/`, `overlay/`, ViewModels, `androidTest` selectors, and external callers.
- [x] Task 1: Lock `ARCHITECTURE.md` and `TASKS.md` (Android-only scope; keep `SplashScreen.kt`, `JarvisAuthScreen.kt`, `JarvisAuthTheme.kt`, `web/` untouched).
- [x] Task 2: Rewrite core theme & boot parity (`Color.kt`, `Theme.kt` with `OLED` mode, `Type.kt`, `Shape.kt`, `MotionSpecs.kt`, `VisualVibe.kt`, `res/values/colors.xml`).
- [x] Task 3: Build unified spatial design primitives (`ui/design/SpatialPrimitives.kt`) and update `Modifiers.kt`, `MaxAiFieldDefaults.kt`, `AppleGroupedComponents.kt`, `SettingsComponents.kt`.
- [x] Task 4: Rewrite flagship Chat experience from zero — `ui/chat/ChatComponents.kt`, `ui/chat/ChatComposer.kt`, `ChatScreen.kt`, `ChatSessionDrawer.kt`, plus restored/wired `ChatEscapeAction` and readiness status helpers.
- [x] Task 5: Rewrite flagship Settings Command Hub & AI Setup from zero — `AdaptiveSettingsScreen.kt` (Hero ring + 2×2 Bento + 4-mode theme swatch picker + adaptive dual pane), `GeminiSetupScreen.kt` (6-tier failover visualizer + 3-tab hub), `ReadinessChecklist.kt`.
- [x] Task 6: Rewrite all 11 secondary screens from zero — `CommandsLibraryScreen.kt`, `KnowledgeBaseScreen.kt`, `SuggestionScreen.kt`, `ProfileScreen.kt`, `PersonalDetailsScreen.kt`, `DisclosureScreen.kt`, `HelpScreen.kt`, `ReportIssueScreen.kt`, `EvalDashboardScreen.kt`, `PrivacyPolicyScreen.kt`, `TermsOfServiceScreen.kt`.
- [x] Task 7: Align live voice orb (`VoiceAuraComponents.kt`) and floating bubble (`FloatingWidgetManager.kt`) to Spatial Indigo→Sky aurora ramp while keeping `Route.Chat` zero-animation and all overlay lifecycles intact.
- [x] Task 8: Verification gate — static checks (`0` raw `Color(0x)`, `0` bold), `216/216` direct unit tests, `216/216` play unit tests, `detekt`, dual `lintDirectDebug`/`lintPlayDebug`, `compileDirectDebugAndroidTestKotlin`, `assembleDirectDebug`, `gitleaks` (`0` leaks), `assembleDirectRelease` (`16KB zipalign` exit `0`), `bundlePlayRelease` audit (in progress; Pixel 10a hardware check `DEFERRED` — device disconnected).
