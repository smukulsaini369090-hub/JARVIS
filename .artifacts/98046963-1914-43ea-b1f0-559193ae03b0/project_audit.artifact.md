# Project Health & Stability Audit: MAX AI Assistant

This report identifies critical bugs, resource leaks, and architectural issues that must be fixed to achieve 100% stability and accuracy for the Google Play Store launch.

## 🔴 Critical Stability Risks (Crashes & OOM)

| Issue | Description | Impact |
| :--- | :--- | :--- |
| **LLM Memory Pressure** | The 1.35GB Gemma model stays in RAM indefinitely after initialization. | Causes `OutOfMemoryError` and kills the app or other background processes. |
| **Main Thread Blocking** | AI model initialization and some regex parsing happen on or near the Main thread. | Causes "App Not Responding" (ANR) dialogues and UI lag. |
| **Brittle JSON Parsing** | `MessageParser.kt` uses manual Regex to extract data from AI responses. | If the AI adds extra text or formatting, parsing fails silently. |

## 🟡 Resource & Memory Leaks

| Component | Leak Cause | Remedy |
| :--- | :--- | :--- |
| **Accessibility Service** | `TextRecognizer`, `SpeechRecognizer`, and `TextToSpeech` are not always closed. | Implement explicit `close()`/`destroy()` in `onInterrupt` and `onDestroy`. |
| **Wake Word Service** | Vosk `Model` and `SpeechService` resources are held without careful state tracking. | Ensure resources are released when the service is stopped or restarts. |
| **Context Leak** | `MessageParser` (Singleton) takes `Context` arguments, risking leaks of short-lived contexts. | Always use `applicationContext`. |

## 🟢 Accuracy & UX Improvements

| Area | Problem | Optimization |
| :--- | :--- | :--- |
| **Automation Heuristics** | Random `postDelayed` (1s, 2s) is unreliable on slow/fast devices. | Implement "Retry-until-Found" or `AccessibilityEvent` listeners for UI changes. |
| **Vosk Unpacking** | Model is unpacked from assets on every service start. | Check for existing files before unpacking to save CPU and battery. |
| **Error Feedback** | User often sees "Processing..." but no clear reason if it fails. | Add specific voice/UI feedback for "Memory Full", "Network Error", or "Unknown Command". |

## 🛠️ Proposed Fix Plan (The "100% Stable" Sprint)

1.  **[MEMORY]** Implement an "Auto-Release" timer for the AI Model (e.g., release RAM if idle for 5 mins).
2.  **[RESOURCES]** Full audit of `recycle()`, `close()`, and `destroy()` calls across all services.
3.  **[PARSING]** Integrate `Moshi` for robust AI response parsing in `MessageParser`.
4.  **[UX]** Add a "Smart Wait" logic for UI automation instead of fixed delays.
5.  **[CLEANUP]** Remove dead code, redundant `println/Log` calls, and unused resources.
