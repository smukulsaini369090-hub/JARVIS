# MAX AI / JARVIS — Spatial Frontend v2.0 Architecture (Master Mode)

## 1. Scope & Non-Negotiable Constraints
- **Target:** Complete ground-up rewrite of the **Android Jetpack Compose application frontend** inside `C:\Users\mukul\AndroidStudioProjects\JARVIS`.
- **Explicit Exclusions (Preserved Untouched):**
  - `app/src/main/java/com/maxai/jarvis/ui/SplashScreen.kt` & `app/src/test/java/com/maxai/jarvis/ui/SplashScreenTest.kt`
  - `app/src/main/java/com/maxai/jarvis/ui/auth/JarvisAuthScreen.kt`, `JarvisAuthTheme.kt`, `LoginScreen.kt`, `SignupScreen.kt`
  - `web/` Next.js Web Portal
  - All backend/engine/security/ViewModel layers (`ui/viewmodel/*`, `data/*`, `core/*`, `util/*`, `MaxAiAccessibilityService.kt`, `AndroidManifest.xml`, `build.gradle.kts`, `libs.versions.toml`)
  - External folders (`MAXAI`, `Backups\JARVIS`)
- **Zero Cost / Zero New Dependencies:** No new Gradle or npm packages. `arm64-v8a` release APK delta must stay `<= +3 MB` with `zipalign -c -P 16 4` exit `0`.
- **Security & Flavor Invariants:**
  - `playRelease` preserves `0/6` forbidden permissions (`REQUEST_INSTALL_PACKAGES`, `SEND_SMS`, `CALL_PHONE`, `ANSWER_PHONE_CALLS`, `READ_CALL_LOG`, `READ_PHONE_STATE`) and `CallReceiver=False`.
  - Passwords and API keys live exclusively in in-memory `SecretInputViewModels` (`remember` only, zero `rememberSaveable`).
  - Zero raw `Color(0x...)` outside `ui/theme/Color.kt` (and excluded Splash/Auth files).
  - Zero `FontWeight.Bold`/`ExtraBold`/`Black` outside excluded Splash/Auth files (strict `400 / 500 / 600`).
  - `Route.Chat` transition remains zero-animation (instant open and back) per user request.
  - Zero `git push` / `git tag` / remote deploy without explicit standalone approval.

## 2. Design Architecture Tradeoffs
| Decision | Chosen Approach | Rejected Alternative | Why Chosen |
| :--- | :--- | :--- | :--- |
| Visual System | Unified **Spatial Obsidian / True OLED / Porcelain Daylight** palette anchored on Indigo (`#4F46E5` CTA, `#6366F1` -> `#38BDF8` live aurora) | Old standalone Cobalt `#2563EB` | Harmonizes seamlessly with the new `SplashScreen.kt` and `JarvisAuthTheme.kt` while keeping `>= 5.7:1` contrast and zero purple slop gradients on prose. |
| Surface Model | Chrome vs. Content separation: translucent `floatingChromeGlass` for top bars/composer/pills; crisp opaque `spatialCard` for prose, settings, forms | Heavy blur behind body text | Razor-sharp legibility, `60–120fps` rendering across `HIGH_END`/`MID_RANGE`/`LOW_END`, and zero muddy overdraw. |
| Dashboard Structure | 2-pane adaptive **Command Hub** with Health Hero + `2×2` Bento Status Grid + grouped feature sections | Old 1,610-line monolithic stacked list | Immediate scannability of system readiness, cleaner tablet/foldable ergonomics, smaller composable files. |
| Chat Decomposition | Modular `ui/chat/` (`ChatComponents.kt`, `ChatComposer.kt`, `ChatScreen.kt`) + modular `MarkdownRenderer.kt` | Old 2,091-line single-file `ChatScreen.kt` | Maintainable seams, narrower recomposition scopes, faster streaming frame pacing. |
| Theme Modes | `SYSTEM`, `OLED` (`#000000` canvas + anti-smear lifted cards), `DARK` (`#07090E`), `LIGHT` (`#F8F9FC`) | Dark/Light only | Full parity with `apple-harmonyos-ui` v3.0.0 OLED spec while preserving existing DataStore string storage. |

## 3. Token, Geometry, Typography & Motion Contracts
- **3-Tier Color System (`ui/theme/Color.kt`):**
  - **Tier 1 (`MaxPalette`):** OLED (`#000000`, `#0B0F17`, `#121822`, `#1A2230`, `#242E40`), Obsidian (`#07090E`, `#0F141D`, `#161C27`, `#1F2836`, `#2A3548`), Porcelain (`#F8F9FC`, `#FFFFFF`, `#EEF2F7`, `#E3E9F2`, `#CBD5E1`), Indigo CTA (`#4F46E5` / `#4338CA` / `#818CF8`), Sky (`#38BDF8`), Cyan (`#22D3EE`), Emerald (`#34D399` / `#047857`), Amber (`#FBBF24` / `#92400E`), Crimson (`#F87171` / `#B91C1C`).
  - **Tier 2 (`MaxColors`):** `isDark`, `isOled`, `background`, `surface`, `surfaceRaised`, `surfaceElevated`, `surfaceHighest`, `textPrimary`, `textSecondary`, `textMuted`, `accent`, `onAccent`, `accentText`, `accentSubtle`, `onAccentSubtle`, `borderHairline`, `borderStrong`, `dividerInset`, semantic containers/inks, code syntax tokens, glass rim/fill tokens, `scrim`.
- **Concentric Geometry (`MaxRadii`):** `R_outer = R_inner + P_pad + B_outer` helper, strict `4.dp / 8.dp` spacing grid, `48.dp` minimum touch targets, `680.dp` max reading width.
- **Typography (`ui/theme/Type.kt`):** Regular `400`, Medium `500`, SemiBold `600`, `>= 12.sp` floor, Devanagari-safe line-heights (`>= 1.45x` body), `tnum` tabular numerals on all metrics/counters/sizes/versions.
- **Motion (`ui/theme/MotionSpecs.kt`):** Enter `(0.16, 1, 0.3, 1)`, Exit `(0.4, 0, 1, 1)` (`20–35%` faster), interruptible critically damped springs, `MaxTheme.reducedMotion` instant `snap()`/`0ms` + thermal throttle gate.
- **Zero-Red Alarmism:** Optional OFF states use neutral slate; Active/Verified uses Emerald; actionable cautions (OEM battery kill, metered 5G, legacy cert) use Amber; Crimson is strictly for destructive/error/SOS actions.

## 4. Preserved External & Test Contracts
- `MainActivity.kt` route wiring, `AppUpdateDialog`, `MAXAITheme`, `MaxTheme`, `MaxThemeMode`, `MaxRadii`, `MotionSpecs`.
- `MaxAiAccessibilityService.kt` / `NodeTreeParser.kt` / `VoiceAssistantController.kt` overlay manager classes, `MaxAiStatus`, `HitlOutcome`, and `isAuraVisible`.
- `androidTest` tags & labels:
  - `settings_screen`, `settings_list`, `"MAX AI Settings"`, `"System Status"`, `"Accessibility Service"`, `"Command Library"`, `"MAX AI"`, `"Help and support"`, `"Setup Guide & Help"`, `"Report an Issue"`, `"Prepare Email / Share Report"`, `"Messaging"`, `"Media"`, `"System"`.
  - `disclosure_screen`, `"Prominent Disclosure"`, `"Agree & Continue"`.
  - `chat_screen`, `gemini_setup_screen`, `eval_dashboard_screen`, `local_model_catalog_card`, `app_update_dialog`.
- All `ui/viewmodel/*` public signatures preserved verbatim.
- `app/src/main/res/values/colors.xml`: `obsidian_void = #FF090B12` and `paper_light = #FFF8FAFC` matching `SplashScreen.kt` stages for zero cold-launch flash.

## 5. Failure Modes & Resilience
- Every async screen handles empty, loading (GPU shimmer skeleton), error (`What + Why + Fix` + Retry), and success states cleanly.
- All Compose overlays retain `OverlayLifecycleOwner`, `collectAsStateWithLifecycle()`, defensive `WindowManager` catch blocks, and safe teardown.
- `AuroraEdgeShader` preserves 4-tier `AuraRenderMode` (`RuntimeShader` -> `SweepGradient` -> `Hairline` -> `None`) with `runCatching` compile fallback and zero per-frame allocations.
