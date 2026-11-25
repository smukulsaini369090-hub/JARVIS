# Implementation Plan - Fixing Global Actions and Adding "Send Message"

Fixing issues with "Open Notifications" and "Open Recents" global actions, and implementing a generic "Send message" feature.

## User Review Required

> [!IMPORTANT]
> Some Android skins (MIUI, OxygenOS) have strict background permissions. If global actions fail, the user may need to manually enable "Display pop-up windows while running in the background" for the Jarvis app.

## Proposed Changes

### Accessibility Configuration

#### [MODIFY] [accessibility_service_config.xml](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/res/xml/accessibility_service_config.xml)
- Add `flagRequestFilterKeyEvents` to the accessibility flags.
- Ensure all necessary flags for window retrieval are present.

### Accessibility Service Logic

#### [MODIFY] [JarvisAccessibilityService.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/JarvisAccessibilityService.kt)
- **Global Actions**:
    - Log the return value of `performGlobalAction`.
    - Implement a `dispatchGesture` fallback (simulated swipe down) for "Open Notifications" if `performGlobalAction` fails.
- **"Send Message" Feature**:
    - Add `send_message` to the command processor.
    - Implement `findAndClickSendButton()` using a multi-layered search strategy:
        1. Search by Content Description (e.g., "Send", "Submit").
        2. Search by known Resource IDs for popular messaging apps.
        3. Search by Text (e.g., "Send").
        4. Heuristic search: Look for a clickable `ImageButton` or `Button` in the bottom-right quadrant of the screen.

## Verification Plan

### Automated Tests
- Build the app to ensure there are no compilation errors: `./gradlew :app:assembleDebug`

### Manual Verification
- Verify "Open Notifications" and "Open Recents" commands.
- Test "Send the message" in a messaging app (like a mock chat app or a real one if available on the test device).
