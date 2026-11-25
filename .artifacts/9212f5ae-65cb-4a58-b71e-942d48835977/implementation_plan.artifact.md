# Fix Commands Not Executing and Background Crashes

This plan addresses the `NoSuchMethodError` crashing the app in the background, fixes the "Commands not executing" issue caused by flawed proactive suggestion logic, and ensures Vision-X can be toggled from the settings UI.

## Proposed Changes

### Stability & Crashes

#### [MODIFY] [libs.versions.toml](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/gradle/libs.versions.toml)
- Update `googleDatatransport` version to `3.3.0` (more compatible with current ML Kit/MediaPipe dependencies).
- Add `google-datatransport-api` and `google-datatransport-backend-cct` to the version catalog.

#### [MODIFY] [build.gradle.kts (app)](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/build.gradle.kts)
- Update `resolutionStrategy` to force all three DataTransport libraries (`api`, `runtime`, `backend-cct`) to version `3.3.0`. This prevents `NoSuchMethodError` by ensuring all components are on the same compatible version.

### Command Execution (Step 2)

#### [MODIFY] [MaxAiAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiAccessibilityService.kt)
- **Fix Proactive Suggestions**: Move `ContextEngine.getProactiveSuggestion` out of `forceStartListening`. Suggestions should not intercept every wake word trigger.
- **Improved Pending Action Handling**: Change `handlePendingAction` to return a `Boolean` (`true` if consumed, `false` if the input should be treated as a new command).
- **Fall-through Logic**: In `processCommand`, if `handlePendingAction` returns `false`, proceed to normal command processing instead of returning early.

### Vision-X (Step 3)

#### [MODIFY] [MaxAiAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiAccessibilityService.kt)
- **Preference Observer**: Add a coroutine in `onServiceConnected` to collect `preferenceManager.visionXEnabled`.
- **Auto-Start/Stop**: Automatically call `startVisionControl()` or `stopVisionControl()` when the user toggles the switch in the UI.

## Verification Plan

### Automated Tests
- Run `./gradlew assembleDebug` to verify build.
- Monitor Logcat for `NoSuchMethodError` after app launch.

### Manual Verification
- **Command Test**: Say "Hey MAX", then "open YouTube". Verify it opens YouTube instead of saying "Understood, sir".
- **Vision-X Test**: Toggle "Vision-X" in settings. Verify the camera starts (camera icon in status bar) and `VisionXEngine` logs appear.
- **Suggestion Test**: Manually trigger a low battery state (if possible) and verify JARVIS suggests power saving *proactively* (not interrupting a command).
