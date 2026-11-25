# Implementation Plan - "Test Vision" & AI Stability Improvements

Implement a verification mechanism for "Screen Vision" (OCR) and enhance the AI engine's reliability to prevent crashes during complex command processing.

## User Review Required

> [!NOTE]
> - **Test Vision:** A new button in Settings will let you verify if JARVIS can correctly read your screen. It will show a list of detected text snippets to confirm accuracy.
> - **Crash Prevention:** Moving AI reasoning to a lower-priority background thread and adding memory monitoring to ensure the app stays alive during heavy thinking.

## Proposed Changes

### UI & Testing
#### [MODIFY] [AdaptiveSettingsScreen.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/ui/AdaptiveSettingsScreen.kt)
- In `ScreenVisionDownloadCard`, if `isDownloaded` is true, show a **"Test Vision"** button.
- Clicking the button sends a broadcast `com.maxai.jarvis.TEST_OCR` to the Accessibility Service.

### Accessibility Service (OCR Logic)
#### [MODIFY] [JarvisAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/JarvisAccessibilityService.kt)
- Register `com.maxai.jarvis.TEST_OCR` action in the intent filter.
- Update `notificationReceiver` to handle `TEST_OCR`:
    1. Take a screenshot.
    2. Run OCR using `textRecognizer`.
    3. Aggregate all detected text blocks.
    4. Speak a summary (e.g., "I can see X items on screen, including...") and show a Log/Toast for verification.
- Fix `clickWithOCR` to ensure the `HardwareBuffer` is always closed properly in all paths (success/failure) to prevent memory leaks.

### AI Stability
#### [MODIFY] [MessageParser.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/MessageParser.kt)
- Add a 10-second timeout for LLM inference.
- Catch `OutOfMemoryError` specifically to allow graceful fallback to regex/ML Kit if the model is too heavy for current RAM.

## Verification Plan

### Automated Tests
- Build and run (`app:assembleDebug`).

### Manual Verification
1. Open JARVIS Settings.
2. Click **"Test Vision"**.
3. JARVIS should announce what it sees on the screen (e.g., "I see JARVIS Settings, Supported Commands, etc.").
4. Test a complex command that previously crashed to ensure stability.
