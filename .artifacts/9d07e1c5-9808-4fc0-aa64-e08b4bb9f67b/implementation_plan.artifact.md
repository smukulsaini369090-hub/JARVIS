# Implementation Plan - Wake Word Fix & Advanced Dictation

This plan fixes the Wake Word trigger communication and implements a high-performance "Hands-Free Dictation" mode for long-form typing.

## User Review Required

> [!IMPORTANT]
> **Dictation Punctuation:** I will implement keyword-based punctuation (e.g., saying "comma" inserts ","). Automatic AI punctuation is heavy on battery, so this hybrid approach is faster and more reliable.
> **Notification Branding:** Changing all remaining "JARVIS" references to "MAX AI" as requested.

## Proposed Changes

### 1. Wake Word Fix (Urgent)

#### [MODIFY] [MaxAiWakeWordService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiWakeWordService.kt)
- Fix Broadcast Intent Action to match Accessibility Service (`com.maxai.maxai.WAKE_WORD_DETECTED`).
- Update "JARVIS Error" notification text to "MAX AI Error".

### 2. Advanced Speech-to-Text (Dictation)

#### [MODIFY] [MaxAiAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiAccessibilityService.kt)
- **Dictation Mode:** Add `isDictationMode` state.
- **Continuous Listening:** When in dictation mode, automatically restart recognition after every segment without needing the wake word.
- **Punctuation Logic:** Implement `applyPunctuation(text: String)` to replace keywords:
    - "comma" -> ","
    - "full stop" / "period" -> "."
    - "question mark" -> "?"
    - "new line" -> "\n"
- **Real-time Typing:** Append recognized text to the currently focused input field.
- **Exit Command:** Stop dictation when user says "Stop dictation" or "Bus kaafi hai".

#### [MODIFY] [MessageParser.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/MessageParser.kt)
- Add intent detection for "Start dictation" / "Notes likho" / "Type karna shuru karo".

### 3. UI Feedback

#### [MODIFY] [JarvisOverlayUI.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/overlay/JarvisOverlayUI.kt)
- Add `MaxAiStatus.Dictating` state.
- Change wave color to **Green** or **Blue-Green** when in Dictation mode to give visual feedback that JARVIS is continuously typing.

## Verification Plan

### Automated Tests
- Test `applyPunctuation` logic with strings containing "comma" and "full stop".

### Manual Verification
- **Wake Word:** Say "Hey Max" and verify the overlay pulsates and listens.
- **Dictation:**
    1. Open WhatsApp or a Note app.
    2. Say "Start dictation".
    3. Speak a long paragraph: "Hello comma how are you question mark I am fine full stop".
    4. Verify the text is typed as "Hello, how are you? I am fine."
    5. Say "Stop dictation" and verify it returns to normal wake-word mode.
