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

## 📦 Download & Install Latest Android App (`v1.0.6`)

> **Official Download & QR Verification Portal:** **[jarvis-maxai.vercel.app](https://jarvis-maxai.vercel.app)** — pick your device ABI, scan the desktop-to-phone QR code, verify SHA-256 checksums, and follow guided fresh or upgrade steps.

Installable APKs are published in **[GitHub Releases (`v1.0.6`)](https://github.com/smukulsaini369090-hub/JARVIS/releases/latest)** with **per-ABI splits** so modern 64-bit Android phones only download `111.6 MiB` instead of `451 MiB`. All APKs are signed with **one permanent repository signing key** (`apksigner`, seamless in-place OTA updates from `v1.0.4+`), **16KB page-aligned** (`zipalign -P 16`), contain zero baked-in API keys (`DEFAULT_GEMINI_KEY=""`), and include **pre-install signature mismatch guard + Save APK / App Info flow**, **zero-lag Compose + ART Baseline Profiles (`ProfileInstaller`)**, **Apple iOS-calibrated spring parallax transitions**, **32ms SSE stream coalescing**, and **self-healing Direct Gemini REST API (`gemini-3.5-flash-lite` + dynamic `/v1beta/models` failover)** for **Android 10+ (API 29+)**.

| Variant | Application ID | Size | Notes | Download |
| :--- | :--- | :--- | :--- | :--- |
| **ARM64 Release** *(Recommended for 99% of Android phones)* | `com.maxai.assistant` | `111.6 MiB` | Permanent signing key, R8 minified + shrunk, `isDebuggable=false`, ART profile | **[Download `JARVIS-v1.0.6-arm64-v8a-release.apk`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.6/JARVIS-v1.0.6-arm64-v8a-release.apk)** |
| **ARMv7 32-bit Release** | `com.maxai.assistant` | `93.4 MiB` | Permanent signing key, R8 minified + shrunk for 32-bit ARM devices | **[Download `JARVIS-v1.0.6-armeabi-v7a-release.apk`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.6/JARVIS-v1.0.6-armeabi-v7a-release.apk)** |
| **ARM64 Debug** *(Safest fallback if R8 is untested on your OEM)* | `com.maxai.assistant.debug` | `195.2 MiB` | Signed with the same permanent repository key, `isDebuggable=true`, zero R8 stripping | **[Download `JARVIS-v1.0.6-arm64-v8a-debug.apk`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.6/JARVIS-v1.0.6-arm64-v8a-debug.apk)** |
| **Checksums** | — | — | CI-verified SHA-256 checksums for every release asset | **[Download `SHA256SUMS.txt`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.6/SHA256SUMS.txt)** |

### Quick Install Steps
1. **Upgrading from `v1.0.3` or earlier?** Because `v1.0.0–v1.0.3` used ephemeral per-build certificates, **uninstall that earlier build once** before installing `v1.0.6`. Starting with `v1.0.4`, every release uses the same permanent certificate so `v1.0.6+` installs seamlessly in-place inside the app.
2. Download the matching APK above onto your Android 10+ device (most modern phones use `arm64-v8a`, or browse the [Releases page](https://github.com/smukulsaini369090-hub/JARVIS/releases)).
3. Allow **Install unknown apps** for your browser or file manager when prompted, then tap **Install**.
4. Open **MAX AI Assistant**, complete onboarding permissions (Accessibility, Overlay, Microphone as needed), and enter your own Gemini API key in **Settings / Onboarding** (BYOK). Future releases notify automatically inside the app with ABI-matched 1-tap SHA-256 verified install.
5. Verify integrity against [`SHA256SUMS.txt`](https://github.com/smukulsaini369090-hub/JARVIS/releases/download/v1.0.6/SHA256SUMS.txt) attached to the release.

> Note: If you encounter any OEM-specific R8 issue with `JARVIS-v1.0.6-arm64-v8a-release.apk`, install `JARVIS-v1.0.6-arm64-v8a-debug.apk` instead; both variants carry consistent permanent certificates across future updates.

---

## 🌟 Enterprise-Grade Feature Showcase

Designed to exceed the rigorous standards of elite AI companies, MAX AI implements crucial safety, optimization, and evaluation pipelines natively on-device.

### 🛡️ Zero-Latency PII Masking & Privacy Halts
* **Compiled Regex Engine**: Runs on the main Accessibility thread without jank. Instantly detects and masks Credit Cards, Emails, Phone Numbers, and Passwords (`[REDACTED_PASSWORD]`) before payloads reach the LLM.
* **Financial No-Go Zones**: Hardcoded interception halts parsing entirely if sensitive banking packages (e.g., GPay, PayPal) are detected in the foreground.

### 🛑 Human-In-The-Loop (HITL) Safety Guardrails
* **Action Interception**: All intent payloads generated by the LLM are evaluated locally before execution.
* **Suspended Coroutine UI**: If destructive actions (e.g., "delete", "pay", "send") are detected, the gesture dispatcher halts and launches a Glassmorphic Glass-UI confirmation overlay, safely awaiting explicit user approval.

### 🧪 Dynamic Prompt Versioning & A/B Eval Dashboard
* **Hot-Swappable Prompts**: Toggle between "Version A" (Verbose Chain-of-Thought) and "Version B" (Token-Optimized Schema) at runtime.
* **Real-Time Telemetry**: The A/B Eval Dashboard tracks precise network execution latency (ms) and estimated token overhead per command, demonstrating an obsession with LLM efficiency.

### 🧠 Advanced Contextual Memory System
* **Long-Term Fact Store**: SQLCipher encrypted Room DB (v5) persists user habits, relationships (e.g., "Dad = Suresh"), and preferences.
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
<summary><b>🧠 Prompt Engineering & LLM Pipeline</b></summary>
<br>
<ul>
    <li>Multi-Model Auto-Fallback Pipeline (13 Ranked Gemini Models)</li>
    <li>Multi-Step Chain of Thought (CoT) Prompting</li>
    <li>Conversational Chat Auto-Wrapper</li>
    <li>Shopping Context Analyzer (Find better deals based on screen)</li>
    <li>Notification AI Classifier</li>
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
* **Database**: Room (v5) with SQLCipher
* **Dependency Injection**: Dagger Hilt
* **UI**: Jetpack Compose (Material Design 3 & Glassmorphism)
* **AI Provider**: Google Generative AI (Gemini Flash/Pro Series)
* **Web Distribution Portal**: Next.js 16 (App Router) + Tailwind CSS v4 on Vercel (`web/`, live at [jarvis-maxai.vercel.app](https://jarvis-maxai.vercel.app))

---

> *"Built with an obsession for speed, privacy, and architectural purity."* - Mukul Saini