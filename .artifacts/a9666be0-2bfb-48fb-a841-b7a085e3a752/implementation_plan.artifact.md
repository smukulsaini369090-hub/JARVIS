# JARVIS/MAX AI: L10 Architect Protocol - Elite Deep Hardening

This plan executes the "Elite Deep Hardening" pass to ensure 100% stability and sub-16ms responsiveness for production launch.

## User Review Required

> [!WARNING]
> This phase involves migrating core STT/TTS logic into the `SpeechRepository` and implementing global defensive wrappers for UI interactions. This will change the execution flow of voice commands to be more centralized and mutex-protected.

## Proposed Changes

### 1. Terminal Node Safety
- [MODIFY] [AccessibilityRepository](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/data/repository/AccessibilityRepository.kt):
    - Implement `safePerformAction` and `safeGetFocus` extension functions for `AccessibilityNodeInfo`.
    - These wrappers will handle `DeadObjectException`, `IllegalStateException`, and `NullPointerException` project-wide.
- [MODIFY] [MaxAiAccessibilityService](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiAccessibilityService.kt): Use the new safe wrappers for all clicks, scrolls, and text entries.

### 2. Audio & Mic Synchronization
- [MODIFY] [SpeechRepository](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/data/repository/SpeechRepository.kt):
    - Implement a `MicMutex` to ensure the Wake Word service and Command Recognizer never collide.
    - Fully migrate TTS/STT state management (isSpeaking, results) into the repository.
- [MODIFY] [MaxAiAccessibilityService](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiAccessibilityService.kt): Remove internal `SpeechRecognizer` and `TextToSpeech` instances; delegate entirely to `SpeechRepository`.

### 3. Resource & Performance Throttling
- [MODIFY] [VisionEngine](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/VisionEngine.kt):
    - Implement an "OCR Throttle" (min 2000ms between full screen scans) to prevent CPU spikes.
- [MODIFY] [JarvisApp](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/JarvisApp.kt):
    - Enhance `onTrimMemory` to proactively notify `AiRepository` and `SpeechRepository` to release cold resources.

### 4. Advanced Stability
- [MODIFY] [MaxAiWakeWordService](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiWakeWordService.kt):
    - Implement an "Audio Capture Watchdog" that restarts the mic if the system silences the background recording.

## Verification Plan

### Automated Tests
- Run updated unit tests in `AiRepositoryTest` and `SpeechRepositoryTest`.

### Manual Verification
- **Rapid UI Stress**: Repeatedly swipe and open apps while JARVIS is executing an "Automation" chain. Verify zero crashes.
- **Mic Hand-off**: Detect "Max AI" while music is playing. Verify that the ducking works and the recognizer captures the command without "Mic Busy" errors.
- **Memory Pressure**: Trigger `TRIM_MEMORY_RUNNING_CRITICAL` via ADB and verify that the GenAI model unloads and reloads seamlessly.
