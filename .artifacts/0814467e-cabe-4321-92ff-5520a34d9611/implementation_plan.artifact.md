# Implementation Plan - Read Aloud Notifications, AEC & Voice Print

This plan covers three main areas requested by the user:
1.  **Read Aloud Notifications:** Auditory feedback for messages and calls.
2.  **Acoustic Echo Cancellation (AEC):** Improved microphone recognition while audio is playing.
3.  **Voice Print Authentication:** Owner-only responsiveness.

## User Review Required

> [!IMPORTANT]
> **Acoustic Echo Cancellation (AEC)** relies on hardware support. If the device's hardware does not support AEC, we will use software filters (Noise Suppressor) as a fallback, but the performance might be slightly lower than hardware-accelerated AEC.

> [!WARNING]
> **Voice Print Authentication** requires an initial enrollment process ("Voice Calibration") to be completed by the user in Settings.

## Proposed Changes

### Configuration and Persistence

#### [MODIFY] [PreferenceManager.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/PreferenceManager.kt)
- Add `READ_ALOUD_NOTIFICATIONS` key.
- Add `VOICE_ENROLLMENT_EMBEDDING` key (to store the user's voice print as a JSON string).
- Add methods to get/set these values.

### User Interface

#### [MODIFY] [AdaptiveSettingsScreen.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/ui/AdaptiveSettingsScreen.kt)
- Add "Read Aloud Notifications" toggle.
- Update `VoiceCalibrationDialog` to perform real enrollment using `VoiceBiometricEngine`.

### Notification Processing

#### [MODIFY] [MaxAiNotificationService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiNotificationService.kt)
- If `READ_ALOUD_NOTIFICATIONS` is enabled:
    - Broadcast incoming call notifications from dialer apps.
    - Read aloud incoming messages (WhatsApp, etc.).
- **Fix**: Use unified package prefix `com.maxai.jarvis.*`.

### Wake Word & Audio Engine (AEC & Voice Print)

#### [MODIFY] [MaxAiWakeWordService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiWakeWordService.kt)
- **AEC Implementation**:
    - Replace Vosk's `SpeechService` with a manual `AudioRecord` loop.
    - Enable `AcousticEchoCanceler` and `NoiseSuppressor` on the `AudioRecord` instance.
- **Voice Print Implementation**:
    - Maintain a rolling buffer of the last 2 seconds of audio.
    - When Vosk detects a wake word, pass the buffer to `VoiceBiometricEngine`.
    - Compare with the enrolled embedding in `PreferenceManager`.
    - Only trigger the wake word broadcast if the similarity score exceeds the threshold.
- **Fix**: Use unified package prefix `com.maxai.jarvis.*`.

### Utilities & Helpers

#### [MODIFY] [MaxAiAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiAccessibilityService.kt)
- Update `IntentFilter` to use unified package prefix `com.maxai.jarvis.*`.

#### [MODIFY] [ModelDownloader.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/ModelDownloader.kt)
- Add support for `ModelType.VOICE_BIO` in `getModelFile` and `isModelDownloaded`.

## Verification Plan

### Automated Tests
- Verify builds.
- Unit tests for `VoiceBiometricEngine` similarity calculations.

### Manual Verification
- **Read Aloud**: Send WhatsApp messages and calls, verify JARVIS speaks them.
- **AEC**: Play loud music on the phone and say "Max AI", verify it triggers.
- **Voice Print**: Enroll voice, then try to trigger with owner voice vs. background TV/other person's voice.
