# Implementation Plan - Android 16 KB Page Size Compatibility

Fix the "Android 16 KB Alignment" issue to ensure compatibility with Android 15+ devices and Google Play requirements.

## User Review Required

> [!IMPORTANT]
> - **Dependency Updates:** We are updating MediaPipe (Gemma) and Vosk to their latest versions, which are more likely to support 16 KB alignment.
> - **Packaging Change:** We will enable "Legacy Packaging" for native libraries. This ensures they are compressed in the APK, which resolves the 16 KB alignment error but might slightly increase the installed size on the device.

## Proposed Changes

### Version Updates
#### [MODIFY] [libs.versions.toml](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/gradle/libs.versions.toml)
- Update `vosk` from `0.3.45` to `0.3.75`.
- Update `mediapipeTasksGenai` from `0.10.14` to `0.10.35`.

### Build Configuration
#### [MODIFY] [app/build.gradle.kts](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/build.gradle.kts)
- Add the `packaging` block to enable legacy JNI library packaging:
  ```kotlin
  android {
      ...
      packaging {
          jniLibs {
              useLegacyPackaging = true
          }
      }
  }
  ```

## Verification Plan

### Automated Tests
- Run `./gradlew assembleDebug` to ensure the project still builds with the updated dependencies.

### Manual Verification
- Re-run the APK analysis or check for the warning in Android Studio to confirm that the "16 KB Alignment" error is resolved.
