#include <jni.h>
#include <string>

/**
 * Native Security Vault scaffolding.
 * Fails closed until a build-time or provisioning-time hardware-backed secret/signature is bound.
 */

extern "C" JNIEXPORT jstring JNICALL
Java_com_maxai_jarvis_core_security_SecurityVault_getSecureKey(JNIEnv* env, jobject /* this */) {
    return env->NewStringUTF("");
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_maxai_jarvis_core_security_SecurityVault_checkSignature(JNIEnv* env, jobject /* this */, jstring signature) {
    if (signature == nullptr) return JNI_FALSE;

    const char* native_sig = env->GetStringUTFChars(signature, nullptr);
    if (native_sig == nullptr) {
        return JNI_FALSE;
    }

    std::string current_sig(native_sig);
    env->ReleaseStringUTFChars(signature, native_sig);

    // Fail closed: no hardcoded placeholder signature embedded in binary.
    (void)current_sig;
    return JNI_FALSE;
}
