# Security Audit & Threat Modeling: MAX AI (JARVIS)

This document provides a comprehensive security analysis of the MAX AI Android application, identifying vulnerabilities and providing a roadmap for enterprise-grade hardening.

## 1. Threat Modeling

### Threat Actors
| Actor | Motivation | Capability |
| :--- | :--- | :--- |
| **Malicious Apps** | Data theft (clipboard, screen), unauthorized control. | High (can exploit exported components). |
| **Physical Attacker** | Accessing personal data, notes, and system controls. | Physical access to device. |
| **Reverse Engineers** | Intellectual property theft, finding API vulnerabilities. | High (Static & Dynamic analysis). |
| **Network Attacker** | Intercepting AI traffic, Man-in-the-Middle. | Medium (intercepting cleartext or weak TLS). |

### Security Gaps (Vulnerabilities)

> [!CAUTION]
> **High Risk: Insecure Data Storage**
> - **Room Database:** `maxai_db` is stored in plaintext. This contains `User` details, `Note` content, and `Knowledge` base data. If a device is rooted or physical storage is accessed, all user data is exposed.
> - **DataStore:** Personal details like `USER_ADDRESS` and even a placeholder for `USER_PASSWORD` are stored in unencrypted `SharedPreferences`/`DataStore`.

> [!WARNING]
> **Medium Risk: Component Exposure**
> - **Exported Services:** `MaxAiAccessibilityService` and `MaxAiNotificationService` are exported. While they require system permissions, the custom `BroadcastReceiver` inside `MaxAiAccessibilityService` is registered with `RECEIVER_EXPORTED` on Android 13+, allowing **any app** to trigger actions like `EXECUTE_COMMAND`.
> - **Implicit Intent Spoofing:** Broadcasts like `com.maxai.jarvis.SPEAK` can be sent by malicious apps to make the assistant say arbitrary text.

> [!IMPORTANT]
> **Medium Risk: Build & Obfuscation**
> - **Optimization Disabled:** The release build configuration has `optimization { enable = false }`. This leaves the code completely unobfuscated, making it easy for attackers to understand and modify the app's logic.
> - **Logging:** Sensitive debug logs (containing scraped screen content and clipboard data) are present and might be active in release builds.

---

## 2. Architecture Review

### Current Architecture
- **UI:** Jetpack Compose (Modern, generally secure against common UI attacks).
- **Service:** High-privilege Accessibility Service (Powerful but risky).
- **Data:** Room DB and DataStore (Insecure in current state).
- **Network:** Retrofit/OkHttp (Generally secure if TLS is enforced).

### Recommended Hardening Roadmap

1.  **Storage:** Implement **SQLCipher** for Room and use **EncryptedSharedPreferences** for all sensitive DataStore/Preferences.
2.  **Communication:** Secure all custom Broadcasts with **Signature-level Permissions** to ensure only your app can trigger its own services.
3.  **Build:** Enable **R8 Obfuscation** and Minification. Strip all logs in release builds using ProGuard rules.
4.  **Auth:** Integrate **Biometric Authentication** for sensitive operations (SOS, viewing notes).
5.  **Environment:** Remove any potential hardcoded secrets and use a secure `BuildConfig` generation process.

---
