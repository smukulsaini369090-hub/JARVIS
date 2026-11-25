# Exhaustive Full-App Test Generation Plan

Based on the autonomous codebase discovery, this plan outlines the strategy for achieving 100% test coverage for the current state of the JARVIS application.

## User Review Required

> [!IMPORTANT]
> Some tests involve system-level interactions (Accessibility, Notifications, UI Automator). These tests require a device or emulator with specific configurations:
> - Accessibility Service must be manually enabled for some UI Automator tests if they aren't fully self-contained.
> - Google Play Services should be available for ML Kit Vision features.
> - The tests will use `uiAutomation.executeShellCommand` to grant permissions and simulate system events.

## Proposed Changes

The goal is to provide a complete test suite covering logic, UI, and system integration.

### Component 1: Unit Tests (Business Logic)

Exhaustive tests for the "brain" and utility layers.

#### [NEW] [LogicTest.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/test/java/com/maxai/jarvis/LogicTest.kt)
- **Target Extraction**: Test `extractTarget` with complex Hinglish/English patterns (e.g., "Mummy ko call karo", "Send message to Daddy on WhatsApp").
- **Message Parsing**: Verify `MessageParser` regex rules for Messaging, System Control, Navigation, and Dictation.
- **Punctuation Logic**: Test `applyPunctuation` for dictation mode (e.g., "hello comma how are you question mark").
- **Contact Search Logic**: Mock `ContactManager` scenarios.

### Component 2: UI Tests (Compose & Navigation)

Ensuring the UI flow is robust.

#### [NEW] [OnboardingFlowTest.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/androidTest/java/com/maxai/jarvis/OnboardingFlowTest.kt)
- Full flow from `SplashScreen` -> `DisclosureScreen` (Agree/Exit) -> `SignupScreen` -> `LoginScreen` -> `MainContent`.
- Test validation logic in Signup (password match, email format).

#### [MODIFY] [JarvisUiTest.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/androidTest/java/com/maxai/jarvis/JarvisUiTest.kt)
- Expand to cover all feature toggles in `AdaptiveSettingsScreen`.
- Verify persistence in `PreferenceManager` after toggling.
- Test deep navigation into `Help` and `ReportIssue`.

### Component 3: Integration & System Tests (Exhaustive)

Verifying cross-app automation and system-level monitoring.

#### [MODIFY] [AccessibilityActionTest.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/androidTest/java/com/maxai/jarvis/AccessibilityActionTest.kt)
- **System Controls**: Add tests for Volume (Up/Down) and Brightness (Max/Min).
- **Navigation**: Add tests for Back and Recents UI interaction.
- **Media**: Add tests for Play/Pause command broadcasts.
- **Dictation**: Add tests for starting/stopping dictation mode.

#### [MODIFY] [NotificationServiceTest.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/androidTest/java/com/maxai/jarvis/NotificationServiceTest.kt)
- **Reply mechanism**: Verify the service handles reply intents without crashing.
- **Summary**: Verify the summary command triggers the speech engine.

#### [NEW] [ContextEngineTest.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/test/java/com/maxai/jarvis/ContextEngineTest.kt)
- Test proactive logic: Low battery suggestions, heat warnings, and night-time routines.

#### [NEW] [SystemMonitorTest.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/test/java/com/maxai/jarvis/SystemMonitorTest.kt)
- Test battery and charging state reporting logic.

## Verification Plan

### Automated Tests
- Run all unit tests: `./gradlew :app:testDebugUnitTest`
- Run all instrumented tests: `./gradlew :app:connectedDebugAndroidTest`

### Manual Verification
- Deploy to an emulator/device and trigger voice commands to ensure the service reacts as expected in a real-world scenario.
