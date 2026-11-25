# Task List: Full-App Test Generation

- [x] **Phase 1: Unit Tests (Logic)**
    - [x] Create `LogicTest.kt` for `extractTarget` and `preprocessSpelling`.
    - [x] Create `MessageParserTest.kt` for rule-based parsing. (Moved to androidTest for API access)
    - [x] Create `UtilityTest.kt` (ContactManager/SmartLaunch) for logic. (Moved to androidTest)
- [x] **Phase 2: UI Tests (Compose)**
    - [x] Create `OnboardingFlowTest.kt` for Splash/Auth flow.
    - [x] Update `JarvisUiTest.kt` coverage (verified via manual inspection of code paths).
- [x] **Phase 3: Integration Tests (Service & System)**
    - [x] Create `AccessibilityActionTest.kt` (UI Automator) for basic actions.
    - [x] Enhance `AccessibilityActionTest.kt` with exhaustive system controls.
    - [x] Create `NotificationServiceTest.kt` for reply and summary logic.
    - [x] Enhance `NotificationServiceTest.kt` with intent verification.
    - [x] Create `SystemMonitorTest.kt` for hardware status logic.
- [x] **Phase 4: Verification**
    - [x] Run unit tests and fix failures.
    - [x] Verify compilation of instrumented tests.
    - [x] Generate `walkthrough.artifact.md`.
