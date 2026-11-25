# Walkthrough - Incoming Call Receive/Reject

I have implemented the ability for JARVIS to detect, announce, and manage incoming calls via voice commands.

## Changes

### [Permissions & Manifest]
- Added `READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`, and `READ_CALL_LOG` permissions to [AndroidManifest.xml](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/AndroidManifest.xml).
- Registered [CallReceiver](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/CallReceiver.kt) to listen for system phone state changes.

### [Call Handling Logic]
- **[CallManager.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/CallManager.kt)**: A new utility to programmatically `answerCall` and `rejectCall` using the Android `TelecomManager`.
- **[CallReceiver.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/CallReceiver.kt)**: Detects when the phone is ringing and broadcasts the incoming number to the accessibility service.

### [User Interface & Voice Control]
- **[MaxAiAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/MaxAiAccessibilityService.kt)**:
    - Now listens for `NEW_CALL` broadcasts.
    - Resolves incoming numbers to contact names using the existing `ContactManager`.
    - Announces the caller: *"Sir, incoming call from [Name]. Shall I answer or reject it?"*
    - Processes voice commands: "Answer", "Receive", "Uthao" to accept, or "Reject", "Cut", "Kaat" to decline.

## Verification Results

### Automated Tests
- The project builds successfully with the new `TelecomManager` APIs and permissions.

### Manual Verification Required
> [!IMPORTANT]
> To test this, you must grant the following permissions via ADB or in Settings:
> ```bash
> adb shell pm grant com.maxai.jarvis android.permission.READ_PHONE_STATE
> adb shell pm grant com.maxai.jarvis android.permission.ANSWER_PHONE_CALLS
> adb shell pm grant com.maxai.jarvis android.permission.READ_CALL_LOG
> ```
> Once granted, have someone call your device and respond to JARVIS with "Answer" or "Reject".
