# Elite Security Framework: MAX AI (JARVIS)

This document details the advanced, multi-layered security architecture implemented for MAX AI to protect against reverse engineering, tampering, and hooking.

## 1. Native C++ (NDK) Vault
Sensitive logic and cryptographic key management are isolated in a native `.so` library. This is significantly harder to decompile compared to Java/Kotlin bytecode.

- **Source:** [native-lib.cpp](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/cpp/native-lib.cpp)
- **Interface:** [SecurityVault.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/core/security/SecurityVault.kt)
- **Features:**
    - Runtime key obfuscation.
    - Native signature verification (concept).

## 2. Environment-Aware RASP (Runtime Protection)
A comprehensive runtime security engine detects compromised environments while remaining developer-friendly.

- **Module:** [RaspManager.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/core/security/RaspManager.kt)
- **Detections:** Root, Emulators, Frida (Hooking), Debuggers.
- **Developer Bypass:** These checks are automatically bypassed in `DEBUG` builds to ensure seamless development and testing.

## 3. Aggressive Obfuscation & Hardening
The release build uses extreme R8 optimizations to hinder static analysis.

- **Config:** [proguard-rules.pro](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/proguard-rules.pro)
- **Protections:**
    - Repackaging and access modification.
    - Overload aggressive naming.
    - Stripping of all Timber/Log messages.
    - Maintenance of Accessibility Service stability via targeted `keep` rules.

## 4. Encrypted Local Storage (Jetpack Security)
Sensitive developer data is abstracted through a clean Repository pattern, utilizing `EncryptedSharedPreferences` for hardware-backed security.

- **Class:** [SecureStorage.kt](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/java/com/maxai/jarvis/core/security/SecureStorage.kt)

## 5. Network & System Hardening
- **HTTPS Enforcement:** [network_security_config.xml](file:///C:/Users/smuku/AndroidStudioProjects/JARVIS/app/src/main/res/xml/network_security_config.xml)
- **Signature Permissions:** All internal broadcasts require `signature` protection level.

---
### Verification Summary
- [x] **NDK Build:** Integrated via CMake and verified via Gradle Sync.
- [x] **Clean Isolation:** All security logic resides in `com.maxai.jarvis.core.security`.
- [x] **Reactive Security:** `MainActivity` triggers environmental alerts if compromised.
