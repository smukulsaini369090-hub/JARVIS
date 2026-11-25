# Fix: Voice Assistant "Stuck" in Listening state and not responding

The user reported that the app shows the "pill" UI but is not listening to commands. Based on code analysis, the `SpeechRepository` lacks proper permission checks and error recovery, leading to a potential state-lock where the repository believes it is still listening even if the underlying `SpeechRecognizer` failed to start (e.g., due to missing `RECORD_AUDIO` permission).

## Proposed Changes

### [Component: Data Repository]

#### [MODIFY] [SpeechRepository.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/data/repository/SpeechRepository.kt)
- Add a check for `RECORD_AUDIO` permission at the start of `startListening()`.
- Add a check for `SpeechRecognizer.isRecognitionAvailable(context)`.
- Wrap the call to `speechRecognizer?.startListening(intent)` in a `try-catch` block to handle unexpected runtime exceptions.
- Ensure `isCurrentlyListening` is reset to `false` in all failure paths within `startListening()`.
- Notify observers of errors via the `_recognitionError` state flow.

### [Component: Controller]

#### [MODIFY] [VoiceAssistantController.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/VoiceAssistantController.kt)
- Update `startListening()` to verify `RECORD_AUDIO` permission using `systemRepository` before initiating the speech recognition process.
- Transition to `MaxAiStatus.Error("Permission Denied")` if the permission is missing, instead of showing "Listening...".

## Verification Plan

### Automated Verification
- I will attempt to run `gradle_build` to ensure the project still compiles after the changes.

### Manual Verification
- Ask the user to verify if the "pill" now correctly reflects the microphone state.
- If it shows "Permission Denied", the user needs to grant Microphone permission in the app settings.
- If it works, the pill should show "Listening..." and respond to voice.
