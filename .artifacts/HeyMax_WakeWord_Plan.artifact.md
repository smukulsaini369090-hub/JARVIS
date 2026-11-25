# [NEW] Implementation Plan: Local Wake Word Detection ("Hey MAX")

Integrating a local, always-on wake word engine to allow JARVIS to be activated hands-free, even when the screen is off.

## User Review Required

> [!IMPORTANT]
> - **Battery Impact:** Always-on microphone listening will have a noticeable impact on battery life. We will implement a Foreground Service and optimize the audio loop to minimize this.
> - **Microphone Conflict:** Only one app/service can use the microphone at a time. The Wake Word Service will automatically yield the microphone when you are actively talking to JARVIS or in a call.
> - **Permissions:** The user will need to grant "Record Audio" and "Post Notifications" permissions, and allow the app to run in the background (Disable battery optimization).

## Proposed Changes

### [Component] Audio & Voice Engine

#### [MODIFY] [libs.versions.toml](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/gradle/libs.versions.toml)
- Add Vosk dependency: `org.alphacephei:vosk-android:0.3.47`.

#### [MODIFY] [build.gradle.kts](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/build.gradle.kts)
- Add Vosk implementation.

#### [NEW] [WakeWordEngine.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/WakeWordEngine.kt)
- Initialize Vosk `Model`.
- Process `ShortArray` audio buffers from `AudioCaptureManager`.
- Use a `Recognizer` with a grammar limited to "hey max" for high accuracy and low latency.

#### [NEW] [WakeWordService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/WakeWordService.kt)
- A `LifecycleService` running as a `FOREGROUND_SERVICE` with type `microphone`.
- Manages `AudioCaptureManager` and `WakeWordEngine`.
- Broadcasts `com.maxai.jarvis.WAKE_WORD_DETECTED` when triggered.
- Listens for `com.maxai.jarvis.MIC_OCCUPIED` to pause listening.

#### [MODIFY] [SpeechRepository.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/data/repository/SpeechRepository.kt)
- Broadcast `MIC_OCCUPIED` when `SpeechRecognizer` starts.
- Broadcast `MIC_RELEASED` when recognition ends or fails.

### [Component] Service Orchestration

#### [MODIFY] [MaxAiAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiAccessibilityService.kt)
- Implement the `WAKE_WORD_DETECTED` case in the `notificationReceiver`.
- Action: Trigger `processCommand("max ai")` or directly open the voice overlay.
- Wake the screen using `PowerManager` if it's off.

#### [MODIFY] [AndroidManifest.xml](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/AndroidManifest.xml)
- Add `WakeWordService` declaration.
- Add `android.permission.FOREGROUND_SERVICE_MICROPHONE`.

## Verification Plan

### Automated Tests
- Unit test for `WakeWordEngine` to ensure it correctly parses "hey max" from a mock audio stream.

### Manual Verification
1. Start the app and enable "Hands-free Mode".
2. Say "Hey MAX" while the app is in the background.
3. Verify that the JARVIS overlay appears and starts listening.
4. Turn off the screen and say "Hey MAX".
5. Verify that the screen wakes up and the assistant activates.
6. Verify that the service pauses when the main Speech Recognizer is active.
