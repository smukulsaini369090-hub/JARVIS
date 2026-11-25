# Project Plan

Fixing persistent 'Open Notifications' and 'Open Recents' issues by implementing gesture fallbacks, and adding a new 'Send Message' command for hands-free messaging.

## Project Brief

# Project Brief: Gesture & Voice Utility MVP

This application provides accessibility enhancements by implementing gesture fallbacks for common system actions and a hands-free messaging feature.

## Features
- **Gesture Fallback Triggers**: Alternative UI elements or simplified gestures to trigger 'Open Notifications' and 'Open Recents' for users experiencing system gesture issues.
- **Hands-Free Messaging**: A "Send Message" voice command that allows users to dictate and send messages without manual input.
- **Accessibility Service Integration**: Utilizes Android's Accessibility Services to perform system-level actions reliably.
- **Adaptive Configuration UI**: A central dashboard to configure fallback sensitivities and voice command settings, optimized for all screen sizes.

## High-Level Technical Stack
- **Kotlin**: Primary programming language for modern Android development.
- **Jetpack Compose**: Declarative UI toolkit for building the app's interface.
- **Jetpack Navigation 3**: State-driven navigation architecture for seamless screen transitions.
- **Compose Material Adaptive**: Provides components and layouts that adapt to phones, tablets, and foldables.
- **Kotlin Coroutines**: Manages asynchronous tasks such as voice processing and background service events.
- **Android Accessibility API**: Enables the app to perform system actions like opening the notification shade or recent apps list.

## Implementation Steps

### Task_15_Implement_Text_Editing: Implement Clear Text, Backspace, and Select All commands in JarvisAccessibilityService.kt.
- **Status:** COMPLETED
- **Updates:** Completed Task_15_Implement_Text_Editing.
- Implemented handleTextEditing() to target focused input fields.
- Added 'Clear Text' logic via ACTION_SET_TEXT.
- Added 'Backspace' logic by removing the last character using ACTION_SET_TEXT (as direct key injection is restricted).
- Added 'Select All' logic via ACTION_SET_SELECTION.
- Integrated commands into processCommand with overlay feedback.
Verification: Project builds successfully. Logic handles text manipulation on focused nodes.
- **Acceptance Criteria:**
  - Clear Text works on focused input field
  - Backspace dispatches KEYCODE_DEL
  - Select All highlights all text in focused field
  - Overlay feedback shows text actions
- **Duration:** N/A

### Task_16_Update_UI_And_Verify_Text: Update the settings UI and verify functionality with critic_agent.
- **Status:** IN_PROGRESS
- **Acceptance Criteria:**
  - Commands listed in settings screen
  - Critic agent verifies text editing actions
- **StartTime:** 2026-07-28 14:18:10 IST

