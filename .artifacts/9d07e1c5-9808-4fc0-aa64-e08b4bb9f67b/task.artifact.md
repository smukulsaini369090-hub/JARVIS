# Task: Wake Word Fix & Advanced Dictation

- [x] **Phase 1: Wake Word Fix**
    - [x] Update Intent Action in `MaxAiWakeWordService.kt`
    - [x] Update notification branding from "JARVIS" to "MAX AI"
- [x] **Phase 2: Dictation Core**
    - [x] Add `Dictating` state to `MaxAiStatus` in `JarvisOverlayUI.kt`
    - [x] Implement dictation logic in `MaxAiAccessibilityService.kt`
    - [x] Implement `applyPunctuation` helper
- [x] **Phase 3: Intent Detection**
    - [x] Add dictation triggers in `MessageParser.kt`
- [x] **Phase 4: UI Feedback**
    - [x] Update `JarvisOverlayUI.kt` to handle `Dictating` status with visual changes
- [ ] **Phase 5: Verification**
    - [ ] Test Wake Word trigger
    - [ ] Test long-form dictation with punctuation
