# JARVIS Transformation: Task List

## Batch 1: Infrastructure & DI [x]
- [x] Add Hilt and Timber dependencies to `libs.versions.toml`
- [x] Configure `build.gradle.kts` with Hilt plugins and deps
- [x] Create `JarvisApp` and register in `AndroidManifest.xml`
- [x] Run Gradle Sync and initial build check

## Batch 2: Data & Domain Layer [x]
- [x] Create `AccessibilityRepository`
- [x] Create `SpeechRepository` (TTS/STT abstraction)
- [x] Create `AiRepository` (LLM & Parser abstraction)
- [x] Create `SystemRepository` (Hardware toggles)

## Batch 3: Core Service Refactor [x]
- [x] Migrate `MaxAiAccessibilityService` to Hilt
- [x] Decompose logic into use cases/managers
- [x] Refactor state management to sealed interfaces

## Batch 7: Elite Deep Hardening [x]
- [x] Centralize `safePerformAction` in `AccessibilityRepository`
- [x] Fully migrate STT/TTS logic to `SpeechRepository`
- [x] Implement `MicMutex` for service-level synchronization
- [x] Add OCR throttling in `VisionEngine`
- [x] Implement Audio Capture Watchdog in `MaxAiWakeWordService`
