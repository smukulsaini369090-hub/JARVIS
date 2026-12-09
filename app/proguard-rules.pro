# MAX AI Adaptive Security Framework - ProGuard/R8 Rules
# Implementation focused on aggressive obfuscation while maintaining Accessibility Engine stability.

# 1. Obfuscation & Access Optimization (R8-safe)
-repackageclasses ''
-allowaccessmodification

# 2. Prevent Debugging Information
-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable

# 3. Essential Android Entry Points (DO NOT OBFUSCATE)
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Application
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends android.app.backup.BackupAgentHelper
-keep public class * extends android.preference.Preference

# 4. Accessibility Service Stability (CRITICAL)
-keep public class * extends android.accessibilityservice.AccessibilityService {
    public <methods>;
    protected <methods>;
}

# 5. Native/JNI Security Vault (CRITICAL)
-keep class com.maxai.jarvis.core.security.SecurityVault { *; }

# 6. Data Integrity (Keep models for serialization/Room)
-keep class com.maxai.jarvis.data.model.** { *; }
-keep class com.maxai.jarvis.util.AiAction { *; }
-keep class com.maxai.jarvis.util.ConversationTurn { *; }
-keepclassmembers class com.maxai.jarvis.data.model.** { *; }

# 7. Jetpack Security / Crypto
-keep class com.google.crypto.tink.** { *; }
-keep class androidx.security.crypto.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn com.google.api.client.http.**
-dontwarn com.google.api.client.util.**
-dontwarn org.joda.time.**
-dontwarn com.google.errorprone.annotations.**

# 8. SQLCipher 16KB Support (`net.zetetic:sqlcipher-android`)
-keep class net.zetetic.** { *; }
-keepclassmembers class net.zetetic.** { *; }

# 9. Strip Logging (Privacy & Size)
-assumenosideeffects class timber.log.Timber {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
    public static *** w(...);
}

# 10. Hilt / Dagger
-keep class com.maxai.jarvis.**_HiltModules { *; }
-keep class dagger.hilt.internal.** { *; }

# 11. Preserve native library names for loading
-keepclasseswithmembernames class * {
    native <methods>;
}

# 12. Kotlinx Serialization & Navigation 3
-keepattributes *Annotation*, Signature, InnerClasses
-dontwarn kotlinx.serialization.**
-keepclassmembers class ** {
    @kotlinx.serialization.Serializable <fields>;
    @kotlinx.serialization.Serializer *** Companion;
}
-keep interface androidx.navigation3.** { *; }
-keep class com.maxai.jarvis.navigation.** { *; }

# 13. OkHttp & Gson
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-dontwarn okhttp3.**

# 14. MediaPipe, LiteRT, Vosk STT & JNA Native Keep (plus ML Kit ComponentDiscovery)
-keep class com.google.mediapipe.framework.** { *; }
-keep class com.google.mediapipe.tasks.** { *; }
-dontwarn com.google.mediapipe.proto.**
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.Structure { *; }
-keepclassmembers class * implements com.sun.jna.Callback { *; }
-keepclassmembers class * implements com.sun.jna.NativeMapped { *; }
-dontwarn com.sun.jna.**
-dontwarn java.awt.**
-keep class com.google.mlkit.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}
-keep class com.google.ai.edge.litert.** { *; }
-keep class org.tensorflow.lite.** { *; }
-keep class com.google.android.libraries.tensorflow.** { *; }

# 15. Room Database Generated Implementation
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keep class com.maxai.jarvis.data.db.** { *; }

# 16. Coroutines & Flow Reflection
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { *; }

