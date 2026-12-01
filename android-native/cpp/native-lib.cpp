#include <jni.h>
#include <string>

#if defined(__aarch64__)
static const char* kAbiName = "arm64-v8a (64-bit)";
#elif defined(__arm__)
static const char* kAbiName = "armeabi-v7a (32-bit)";
#elif defined(__x86_64__)
static const char* kAbiName = "x86_64 (64-bit)";
#elif defined(__i386__)
static const char* kAbiName = "x86 (32-bit)";
#else
static const char* kAbiName = "unknown";
#endif

extern "C" JNIEXPORT jstring JNICALL
Java_com_app_talkingclock_ClockAlarmPlugin_getNativeAbiInfo(
        JNIEnv* env,
        jobject /* thiz */) {
    std::string msg = std::string("Talking Clock Native ABI: ") + kAbiName;
    return env->NewStringUTF(msg.c_str());
}
