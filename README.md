# MAX AI - Enterprise-Grade On-Device Android Automation Engine

[![Latest Release](https://img.shields.io/github/v/release/smukulsaini369090-hub/JARVIS?style=for-the-badge&color=brightgreen&label=Download%20APK)](https://github.com/smukulsaini369090-hub/JARVIS/releases/latest)
[![Official Web Portal](https://img.shields.io/badge/Web_Portal-jarvis--maxai.vercel.app-4F8BFF?style=for-the-badge&logo=vercel&logoColor=white)](https://jarvis-maxai.vercel.app)
![Kotlin](https://img.shields.io/badge/Kotlin-100%25-blue?style=for-the-badge&logo=kotlin)
![Gemini API](https://img.shields.io/badge/Gemini_API-Supported-orange?style=for-the-badge&logo=google)
![Architecture](https://img.shields.io/badge/Architecture-Clean%2FSRP-brightgreen?style=for-the-badge)
![Privacy](https://img.shields.io/badge/Privacy-Zero_Latency_PII_Masking-red?style=for-the-badge)
![Offline](https://img.shields.io/badge/Offline-Local_Memory-lightgrey?style=for-the-badge)

**MAX AI (JARVIS) is a pervasive, privacy-first Android automation engine that transforms any Android device into an autonomous Robotic Process Automation (RPA) agent.** 
Powered by advanced Prompt Engineering and the Gemini API, it seamlessly parses live UI node trees, applies zero-latency PII redaction, and executes complex multi-step workflows (Chain of Thought) across multiple applications without ever compromising user data.

---

## 📦 Download & Install Latest Android App (`v1.1.3`)

> **Official Download & QR Verification Portal:** **[jarvis-maxai.vercel.app](https://jarvis-maxai.vercel.app)** — pick your device ABI, scan the desktop-to-phone QR code, verify SHA-256 checksums, and follow guided fresh or upgrade steps.

Installable APKs are published in **[GitHub Releases (`v1.1.3`)](https://github.com/smukulsaini369090-hub/JARVIS/releases/latest)** with **per-ABI splits** so modern 64-bit Android phones only download `112.0 MiB` instead of bloated universal binaries. All APKs are signed with **one permanent repository signing key** (`apksigner`, seamless in-place OTA updates from `v1.0.4+`), **16KB page-aligned** (`zipalign -P 16`), contain zero baked-in API keys (`DEFAULT_GEMINI_KEY=""`), and include the **`v1.1.3` Studio DNA UI redesign & Settings launch polish**, **Spatial v2.0 Android frontend**, **dual-theme `JarvisAuthScreen` + Credential Manager Google Sign-In**, **6-Tier AI Failover**, **pre-install signature mismatch guard + Save APK / App Info flow**, **ART Baseline Profiles (`ProfileInstaller`)**, and **32ms SSE stream coalescing** for **Android 10+ (API 29+)**.

| Variant | Application ID | Size | Notes | Download |
| :--- | :--- | :--- | :--- | :--- |
| **ARM64 Release** *(Recommended for 99% of Android phones)* | `com.maxai.assistant` | `112.0 MiB` | Permanent signing key, R8 minified + shrunk, `isDebuggable=false`, ART profile | **[Download `JARVIS-v1.1.3-arm64-v8a-release.apk`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.1.3/JARVIS-v1.1.3-arm64-v8a-release.apk)** |
| **ARMv7 32-bit Release** | `com.maxai.assistant` | `93.8 MiB` | Permanent signing key, R8 minified + shrunk for 32-bit ARM devices | **[Download `JARVIS-v1.1.3-armeabi-v7a-release.apk`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.1.3/JARVIS-v1.1.3-armeabi-v7a-release.apk)** |
| **ARM64 Debug** *(Safest fallback if R8 is untested on your OEM)* | `com.maxai.assistant.debug` | `190.7 MiB` | Signed with the same permanent repository key, `isDebuggable=true`, zero R8 stripping | **[Download `JARVIS-v1.1.3-arm64-v8a-debug.apk`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.1.3/JARVIS-v1.1.3-arm64-v8a-debug.apk)** |
| **Checksums** | — | — | CI-verified SHA-256 checksums for every release asset | **[Download `SHA256SUMS.txt`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.1.3/SHA256SUMS.txt)** |

### Quick Install Steps
1. **Upgrading from `v1.0.3` or earlier?** Because `v1.0.0–v1.0.3` used ephemeral per-build certificates, **uninstall that earlier build once** before installing `v1.1.3`. Starting with `v1.0.4`, every release uses the same permanent certificate so `v1.0.4+` installs seamlessly in-place inside the app.
2. Download the matching APK above onto your Android 10+ device (most modern phones use `arm64-v8a`, or browse the [Releases page](https://github.com/smukulsaini369090-hub/JARVIS/releases)).
3. Allow **Install unknown apps** for your browser or file manager when prompted, then tap **Install**.
4. Open **MAX AI Assistant**, complete onboarding permissions (Accessibility, Overlay, Microphone as needed), and enter your own Gemini API key in **Settings / Onboarding** (BYOK). Future releases notify automatically inside the app with ABI-matched 1-tap SHA-256 verified install.
5. Verify integrity against [`SHA256SUMS.txt`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.1.3/SHA256SUMS.txt) attached to the release.

> Note: If you encounter any OEM-specific R8 issue with `JARVIS-v1.1.3-arm64-v8a-release.apk`, install `JARVIS-v1.1.3-arm64-v8a-debug.apk` instead; both variants carry consistent permanent certificates across future updates.

---

## 🌟 Enterprise-Grade Feature Showcase

Designed to exceed the rigorous standards of elite AI companies, MAX AI implements crucial safety, optimization, and evaluation pipelines natively on-device.

### 🛡️ Zero-Latency PII Masking & Privacy Halts
* **Compiled Regex Engine (`PiiMaskingEngine`)**: Accessibility screen context, Tier 3 secondary cloud fallback prompts/history, and exported diagnostic logs pass through pre-compiled regex redaction covering Credit Cards, UPI VPAs, contextual OTPs, Emails, Phone Numbers, Government IDs, Passwords (`[REDACTED_PASSWORD]`), and API/Bearer secrets. Direct BYOK Gemini chat sends the active user prompt and budgeted context directly over HTTPS using your own Gemini key (see `PrivacyPolicyScreen.kt`).
* **Financial No-Go Zones**: Hardcoded interception halts parsing entirely if sensitive banking packages (e.g., GPay, PayPal, PhonePe, Paytm, BHIM) are detected in the foreground.

### 🛑 Human-In-The-Loop (HITL) Safety Guardrails
* **Action Interception**: All intent payloads generated by the LLM are evaluated locally before execution.
* **Suspended Coroutine UI**: If destructive actions (e.g., "delete", "pay", "send") are detected, the gesture dispatcher halts and launches a Glassmorphic Glass-UI confirmation overlay, safely awaiting explicit user approval.

### 🧪 Dynamic Prompt Versioning & A/B Eval Dashboard
* **Hot-Swappable Prompts**: Toggle between "Version A" (Verbose Chain-of-Thought) and "Version B" (Token-Optimized Schema) at runtime.
* **Real-Time Telemetry**: The A/B Eval Dashboard tracks precise network execution latency (ms) and estimated token overhead per command, demonstrating an obsession with LLM efficiency.

### 🧠 Advanced Contextual Memory System
* **Long-Term Fact Store**: SQLCipher encrypted Room DB (v7) persists multi-session chat transcripts, user habits, relationships (e.g., "Dad = Suresh"), and preferences.
* **Short-Term Sliding Window**: A coroutine-based session manager caches the last 5 conversation turns to seamlessly resolve pronouns and cross-app context.

### ⚡ Agentic Self-Healing UI Automation
* **Resilient Gestures**: If an app updates and a button's `resourceId` changes, MAX AI falls back to a 4-stage Agentic Retry pipeline.
* **Fuzzy Synonym Resolution**: Automatically searches for localized synonyms (e.g., "Send" -> "Submit", "Paper Plane").
* **Cloud AI Repair**: Rebuilds the UI tree and queries the LLM dynamically to locate the new visual anchor for the intended action.

---

## 🏗️ Architecture Flow

```mermaid
graph TD
    A[AccessibilityService] -->|Active Screen Event| B(NodeTreeParser)
    B --> C{PiiMaskingEngine}
    C -->|Halt| Z[ABORT: Financial App]
    C -->|Sanitized Tree| D(ContextManager)
    
    db[(Encrypted Room DB)] -->|Long-Term Facts| D
    
    D -->|Injected Context| E(SystemPromptRegistry)
    E -->|Prompt Version A/B| F((Gemini API))
    
    F -->|Raw JSON Intent| G(MessageParser)
    G --> H{HitlSafetyInterceptor}
    
    H -->|Sensitive Action| I[HitlOverlayManager - Wait for Approval]
    I -->|Allowed| J(GestureExecutor)
    H -->|Safe Action| J
    
    J -->|Dispatch Swipe/Click/Global| A
```

---

## 📋 Complete Capabilities Checklist

<details>
<summary><b>🤖 Core Execution Engine</b></summary>
<br>
<ul>
    <li>Programmatic Coordinate & Node-Based Touch Dispatching</li>
    <li>System Quick Settings Toggle Automation</li>
    <li>YouTube Video Auto-Click & Ad-Bypass</li>
    <li>Camera Shutter Automation</li>
    <li>Smart Form Auto-Fill</li>
</ul>
</details>

<details>
<summary><b>🧠 6-Tier Resilient AI Failover &amp; Prompt Pipeline</b></summary>
<br>
<ul>
    <li>Tier 0 instant on-device direct command routing (zero network)</li>
    <li>Tier 1 &amp; 2 primary + backup Gemini keys with immediate 429 rotation and 401/403 quarantine</li>
    <li>Tier 3 optional OpenAI-compatible backup cloud (Groq / Cerebras / OpenRouter / custom HTTPS) with PII redaction, SSE + plain JSON support, circuit breaker, and reserved deadline budget</li>
    <li>Tier 4 optional SHA-256 verified LiteRT/MediaPipe local model catalog with offline short-circuit, thread-safe mutex lifecycle, and failure quarantine</li>
    <li>Tier 5 honest, actionable recovery errors with exact model provenance badges</li>
    <li>Multi-Step Chain of Thought (CoT) prompting, Shopping Context Analyzer, and Notification AI Classifier</li>
</ul>
</details>

<details>
<summary><b>🛡️ Security & Privacy</b></summary>
<br>
<ul>
    <li>Hardware-Backed AES-256 GCM Key Encryption</li>
    <li>Bring Your Own Key (BYOK) Dashboard with Latency Ping</li>
    <li>Biometric Authentication Manager</li>
    <li>RASP (Runtime Application Self-Protection) Integrations</li>
</ul>
</details>

<details>
<summary><b>✨ UI/UX & Background Triggers</b></summary>
<br>
<ul>
    <li>Draggable Floating Agent Bubble (System Alert Window)</li>
    <li>Native Quick Settings Tile (AI Sparkles Monochrome Icon)</li>
    <li>Instant Speech Interrupt (Tap Pill to Mute TTS)</li>
    <li>Record & Replay Teaching Overlay UI</li>
    <li>Proactive Clipboard Monitoring & Action Chips</li>
</ul>
</details>

---

## 💡 Tech Stack
* **Language**: 100% Kotlin
* **Architecture**: MVI / MVVM / SRP (Clean Architecture)
* **Concurrency**: Kotlin Coroutines & StateFlow
* **Database**: Room (v7) with SQLCipher
* **Dependency Injection**: Dagger Hilt
* **UI**: Jetpack Compose (Material Design 3 & Apple-calibrated Liquid Glass)
* **AI Pipeline**: 6-Tier Failover (Gemini REST/SSE multi-key pool + PII-masked OpenAI-compatible SSE/JSON fallback + optional LiteRT/MediaPipe local catalog)
* **Web Distribution Portal**: Next.js 16 (`16.5.1`) + React 19 + Tailwind CSS v4 on Vercel (`web/`, live at [jarvis-maxai.vercel.app](https://jarvis-maxai.vercel.app))

---

## Architecture & Directory Tree

See [`llms.txt`](llms.txt) for the structured `llmstxt.org` AI-crawler specification and symbol index.

```text
JARVIS/
├── app/
│   ├── build.gradle.kts                  # AGP 9.3.1, Kotlin 2.4.10, SDK 37, CMake 3.22.1, `direct` & `play` flavors, ABI splits
│   └── src/main/
│       ├── AndroidManifest.xml           # Accessibility, NotificationListener, VoiceInteraction, Foreground & Tile services
│       ├── cpp/
│       │   ├── CMakeLists.txt            # Native `jarvis_security` shared library with 16KB page-size alignment
│       │   └── native-lib.cpp            # Fail-closed native JNI security scaffolding (retained for SecurityAuditRegressionTest & 16KB ELF verification)
│       ├── assets/
│       │   ├── command_catalog.json      # Built-in voice/automation command catalog
│       │   └── vosk-model-small-en-in/   # Offline Indian-English Vosk speech recognition acoustic/graph model
│       └── java/com/maxai/jarvis/
│           ├── MaxAiAccessibilityService.kt  # Live UI tree observer, banking/PII short-circuit & gesture execution entry
│           ├── core/security/            # RaspManager, SecurityVault & AES-GCM SecureStorage
│           ├── data/{db,model,remote,repository,security}/ # Room v7 + SQLCipher DB, GeminiRestClient, OpenAiCompatibleClient, AiRepository, AppUpdateRepository & GeminiKeyManager
│           ├── di/                       # Hilt AppModule, DatabaseModule & DistributionPolicy (`direct` vs `play`)
│           ├── service/                  # MaxWakeWordService, MaxVoiceInteractionService, MaxTileService, MaxRecognitionService
│           ├── ui/                       # Compose Material 3 screens, AuroraEdgeShader, EvalDashboard, GeminiSetup & ViewModels
│           └── util/                     # PiiMaskingEngine, HitlSafetyInterceptor, NodeTreeParser, GestureExecutor, VoiceAssistantController
├── web/                                  # Next.js 16 APK download & SHA-256/QR verification portal (jarvis-maxai.vercel.app)
├── config/                               # Detekt static analysis configuration
├── gradle/libs.versions.toml             # Centralized dependency version catalog
├── .github/workflows/                    # `release.yml` (APK + AAB build/signing) & `web-ci.yml`
├── README.md                             # Project overview, download links, OS setup & troubleshooting
├── llms.txt                              # llmstxt.org summary and key-file index
└── .gitignore                            # Excludes local.properties, keystores, .env secrets, builds & caches
```

---

## Prerequisites (Building from Source)

- **Android App (`app/`):**
  - **JDK `21`** (`JAVA_HOME` configured)
  - **Android SDK Platform `37`** (`compileSdk 37`, `targetSdk 37`, `minSdk 29` / Android 10+)
  - **Android Build Tools `36.0.0`**, **CMake `3.22.1`**, and **NDK `28.2.13676358`**
  - Physical Android 10+ device with **USB Debugging** (for Accessibility + Overlay testing) or Android Emulator (`x86_64` / `arm64-v8a`)
- **Web Download Portal (`web/`):**
  - **Node.js `22+`** and `npm`
- **API Keys:** **None required at compile time** (`DEFAULT_GEMINI_KEY=""` in Release builds). Users paste their own Gemini API key inside **Settings / Onboarding** (BYOK), or optionally supply `GEMINI_API_KEY` in Gradle properties for local debug builds only.

---

## Step-by-Step OS Setup Guide

### 1. Android End-User / ADB Setup (No Build Required)
```powershell
# Verify device connection via Android Platform Tools (ADB)
adb devices

# Install matched release APK from GitHub Releases v1.1.3
adb install -r JARVIS-v1.1.3-arm64-v8a-release.apk
```
On Android 13+ after sideloading an APK, if **Accessibility** shows *"Restricted setting"*: open **Settings -> Apps -> MAX AI Assistant -> `⋮` (top-right menu) -> Allow restricted settings**, then enable Accessibility and Display Over Other Apps.

### 2. Windows (PowerShell — Build Android App & Web Portal)
```powershell
git clone https://github.com/smukulsaini369090-hub/JARVIS.git
cd JARVIS

# Point Gradle to your Android SDK (never commit local.properties)
Set-Content -Path local.properties -Value "sdk.dir=C:\\Users\\$env:USERNAME\\AppData\\Local\\Android\\Sdk"

# Run unit tests (Direct + Play flavors) and build per-ABI APKs
.\gradlew.bat :app:testDirectDebugUnitTest :app:testPlayDebugUnitTest :app:assembleDirectDebug

# Optional: Run Next.js Web Release Portal locally
npm --prefix web ci
npm --prefix web run dev
```

### 3. Linux / macOS (Bash / Zsh — Build Android App & Web Portal)
```bash
git clone https://github.com/smukulsaini369090-hub/JARVIS.git
cd JARVIS

# Point Gradle to your Android SDK
# Linux default:  echo "sdk.dir=$HOME/Android/Sdk" > local.properties
# macOS default:  echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

chmod +x ./gradlew
./gradlew :app:testDirectDebugUnitTest :app:testPlayDebugUnitTest :app:assembleDirectDebug

# Optional: Run Next.js Web Release Portal locally
npm --prefix web ci
npm --prefix web run dev
```

---

## Configuration & Usage

- **Product Flavors (`direct` vs `play`):**
  - `direct` (`CAN_SELF_UPDATE=true`): Enables in-app GitHub Release OTA update checks via `AppUpdateRepository` with SHA-256 verification.
  - `play` (`CAN_SELF_UPDATE=false`): Play Store compliant flavor disabling external APK self-updates.
- **API Key Security (`GeminiKeyManager`):** Keys entered by the user in `GeminiSetupScreen` are encrypted via hardware-backed `EncryptedSharedPreferences` / AES-256 GCM. Local `DEFAULT_GEMINI_KEY` injection in `app/build.gradle.kts` applies only to `debug` builds; `release` always compiles `DEFAULT_GEMINI_KEY=""`.
- **Database Encryption (`DatabaseModule` + `DatabaseKeyProvider`):** Room v7 database is encrypted at rest using SQLCipher (`4.21.0`). Legacy v1–v4 upgrades fall back cleanly; v5→v6→v7 migrations are strictly non-destructive.

---

## Troubleshooting

- **"App not installed as package appears to be invalid / conflicts with existing package":** Releases `v1.0.0–v1.0.3` used ephemeral keys; uninstall the old app once, then install `v1.0.4+` cleanly.
- **Gradle NDK / CMake failure (`CMake '3.22.1' was not found`):** Open Android Studio **SDK Manager -> SDK Tools** and install **CMake 3.22.1**, **NDK 28.2.13676358**, and **Android SDK Platform 37**.
- **Accessibility permission toggles off or restricted on Android 13+:** Open System Settings -> Apps -> MAX AI Assistant -> `⋮` -> **Allow restricted settings**, then re-enable **Accessibility Service**.
- **R8 crash on specific OEM ROMs:** Install `JARVIS-v1.1.3-arm64-v8a-debug.apk` (`isDebuggable=true`, un-shrunk) which shares the same permanent release signing compatibility behavior across updates.

---

> *"Built with an obsession for speed, privacy, and architectural purity."* - Mukul Saini