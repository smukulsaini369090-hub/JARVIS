# Fix: "Listening..." status shown but Microphone not activated

The user reported that the app shows "Listening..." but the microphone is not actually activated. This is likely due to missing `RECORD_AUDIO` permission or a failure in the `SpeechRecognizer` initialization/start process, which currently transitions the UI to the "Listening" state regardless of success. Additionally, the Settings UI is missing a toggle for Microphone permission.

## Proposed Changes

### [Component: Data & Repository]

#### [MODIFY] [SystemRepository.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/data/repository/SystemRepository.kt)
- Add `hasMicrophonePermission()` using `ServiceUtils.hasRecordAudioPermission(context)`.

### [Component: UI & ViewModel]

#### [MODIFY] [SettingsViewModel.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/ui/viewmodel/SettingsViewModel.kt)
- Update `SystemStatus` data class to include `hasMicrophonePermission`.
- Update the polling logic to include the microphone permission check.

#### [MODIFY] [AdaptiveSettingsScreen.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/ui/AdaptiveSettingsScreen.kt)
- Add a `PermissionToggle` for "Microphone Permission" in the "System Permissions" section.
- Handle clicking the toggle to request permission or open App Settings if already denied.

### [Component: Background Service]

#### [MODIFY] [MaxAiAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiAccessibilityService.kt)
- Update `startListening()` to check for `RECORD_AUDIO` permission before attempting to start the `SpeechRepository`.
- If permission is missing, update the status to a new state `MaxAiStatus.Error("Permission Required")` or similar, instead of blindly showing "Listening...".
- Update the speech error observer to stop retrying `startListening()` indefinitely if the error is due to missing permissions (`SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS`).

#### [MODIFY] [MaxAiStatus.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/overlay/MaxAiStatus.kt)
- Add an `Error` status type to handle permission or initialization failures gracefully.

## Verification Plan

### Automated Tests
- Create a unit test for `MaxAiAccessibilityService` (or use existing ones) to verify that `startListening()` does not transition to "Listening" status when permission is missing.
- Verify `SystemRepository` correctly reports permission status.

### Manual Verification
1. Open the app settings and revoke Microphone permission.
2. Observe the pill at the top; it should show an error message or "Permission Required" instead of "Listening...".
3. Open the JARVIS Settings screen and verify that the "Microphone Permission" toggle is visible and shows as "Disabled".
4. Toggle it to grant permission and verify that JARVIS starts listening again and the status bar shows the microphone indicator (green dot).
