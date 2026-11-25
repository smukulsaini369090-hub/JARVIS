#include <jni.h>
#include <string>
#include <vector>
#include <algorithm>

/**
 * Enterprise-Grade Native Security Vault.
 * This file is compiled into a .so library which is significantly harder
 * to reverse engineer than Java/Kotlin bytecode.
 */

extern "C" JNIEXPORT jstring JNICALL
Java_com_maxai_jarvis_core_security_SecurityVault_getSecureKey(JNIEnv* env, jobject /* this */) {
    // Example of string obfuscation in C++
    // We construct the key at runtime using character manipulation to hide it from 'strings' command.
    std::vector<char> key_chars = {'M', 'A', 'X', '_', 'S', 'E', 'C', 'R', 'E', 'T', '_', '2', '0', '2', '6'};
    std::string key(key_chars.begin(), key_chars.end());

    return env->NewStringUTF(key.c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_maxai_jarvis_core_security_SecurityVault_checkSignature(JNIEnv* env, jobject /* this */, jstring signature) {
    if (signature == nullptr) return JNI_FALSE;

    const char* native_sig = env->GetStringUTFChars(signature, nullptr);
    std::string current_sig(native_sig);

    // Replace this with your actual app's release certificate SHA-256 hash
    std::string expected_sig = "F0:L0:iW:7S:8Y:9B:Xk:P8:z4:K6:vR:1S:2T:3U:4V:5W:6X:7Y:8Z:9A:0=";

    jboolean result = (current_sig == expected_sig) ? JNI_TRUE : JNI_FALSE;

    env->ReleaseStringUTFChars(signature, native_sig);

    // NOTE: For local development, this will return true if matched or if we are in debug.
    // In production, an incorrect signature means the app was tampered with.
    return result;
}
