# Implementation Plan - Offline Bilingual Voice Support

Implement truly offline, English-Hindi bilingual voice command support using **SenseVoiceSmall** with **Sherpa-ONNX** for speech recognition and the existing **Gemma 2b** for intent parsing.

## User Review Required

> [!IMPORTANT]
> **Model Size**: The SenseVoiceSmall model is approximately 200MB. Users will need to download this model for offline functionality to work. We will add a download card in the settings screen.

> [!NOTE]
> **Hardware Requirements**: Running both an offline STT model and a 2B LLM requires a device with at least 4GB of RAM (Mid-Tier as per `CompatibilityManager`).

## Proposed Changes

### [STT Layer - Sherpa-ONNX]

#### [MODIFY] [libs.versions.toml](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/gradle/libs.versions.toml) & [build.gradle.kts](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/build.gradle.kts)
- Add `com.k2fsa.sherpa.onnx:sherpa-onnx` dependency.

#### [NEW] [SherpaSttManager.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/SherpaSttManager.kt)
- Create a manager to initialize the Sherpa-ONNX engine with SenseVoiceSmall.
- Implement streaming transcription for English and Hindi.
- Handle language identification automatically.

### [Model Management]

#### [MODIFY] [ModelDownloader.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/util/ModelDownloader.kt)
- Add support for downloading the `SenseVoiceSmall` ONNX model from Hugging Face.
- Update `isModelDownloaded` to check for both Gemma and SenseVoice models.

### [Integration]

#### [MODIFY] [MaxAiAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/MaxAiAccessibilityService.kt)
- Add logic to use `SherpaSttManager` for command recognition when "Offline Mode" is enabled.
- Fallback to `SpeechRecognizer` if the model is not downloaded.

### [UI / Settings]

#### [MODIFY] [AdaptiveSettingsScreen.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/ui/AdaptiveSettingsScreen.kt)
- Add an **Offline AI Brain** card.
- Show download progress for the SenseVoice model.
- Add a toggle for "Prefer Offline Recognition".

## Verification Plan

### Automated Tests
- Verify `SherpaSttManager` initialization doesn't crash on mid-tier devices.
- Test `MessageParser` with simulated Hinglish output from SenseVoiceSmall.

### Manual Verification
- Deploy to a device.
- Download the Offline AI Brain.
- Turn off Wi-Fi/Mobile Data.
- Speak commands in English ("Turn on flashlight") and Hindi ("Flashlight chala do").
- Verify JARVIS recognizes and executes the commands.
