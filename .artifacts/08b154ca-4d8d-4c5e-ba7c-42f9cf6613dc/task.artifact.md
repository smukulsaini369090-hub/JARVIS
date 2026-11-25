# Task: Fix Microphone Activation and De-sync issues

- [ ] Add `Error` status to `MaxAiStatus` in `JarvisOverlayUI.kt`
- [ ] Add microphone permission check to `ServiceUtils.kt`
- [ ] Add microphone permission check to `SystemRepository.kt`
- [ ] Update `SettingsViewModel.kt` to include microphone permission status
- [ ] Update `AdaptiveSettingsScreen.kt` with Microphone permission toggle
- [ ] Update `MaxAiAccessibilityService.kt` to check permissions before listening
- [ ] Update `MaxAiAccessibilityService.kt` error handling for `RECORD_AUDIO`
- [ ] Verify changes with manual/automated tests
