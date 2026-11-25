# Implementation Plan - Fix Sherpa-ONNX Dependency and Integration

This plan addresses the build error `Could Not Resolve com.k2fsa.sherpa.onnx:sherpa-onnx:1.13.4` by correcting the Maven coordinates and aligning the source code with the official Sherpa-ONNX Android library.

## User Review Required

> [!IMPORTANT]
> The existing code in `SherpaSttManager.kt` was using a community wrapper (`com.bihe0832.android`). I will be migrating it to the official `com.k2fsa.sherpa.onnx` library. This is the recommended approach for the latest features and stability.

## Proposed Changes

### Build Configuration

#### [MODIFY] [libs.versions.toml](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/gradle/libs.versions.toml)
- Update `sherpa-onnx` version to `1.13.4`.
- Correct the library coordinates to `group = "com.k2fsa.sherpa.onnx"` and `name = "sherpa-onnx-android"`.

#### [MODIFY] [build.gradle.kts](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/build.gradle.kts)
- Replace the hardcoded dependency `implementation("com.k2fsa.sherpa.onnx:sherpa-onnx:1.13.4")` with the version catalog alias `libs.sherpa.onnx`.

### Source Code

#### [MODIFY] [SherpaSttManager.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/util/SherpaSttManager.kt)
- Update imports from `com.bihe0832.android.lib.sherpa.onnx` to `com.k2fsa.sherpa.onnx`.
- Adjust the `init` and `transcribe` methods to match the official API (e.g., usage of `OfflineRecognizerConfig` and `getResult`).

## Verification Plan

### Automated Tests
- Run `./gradlew :app:assembleDebug` to ensure the project builds successfully and dependencies are resolved.
- Use `analyze_file` on `SherpaSttManager.kt` to check for any remaining compilation errors.

### Manual Verification
- The user should verify that offline recognition still works as expected after the library update.
