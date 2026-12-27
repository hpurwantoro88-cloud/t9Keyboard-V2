#include <jni.h>
#include <shared_mutex>
#include <string>
#include <android/log.h>
#include "native_config.hpp"
#include "spatial_scoring.hpp"
#include "lexicon_manager.hpp"
#include "dawg_engine.hpp"
#include "ngram_engine.hpp"
#include "trigram_engine.hpp"
#include "multi_tap_engine.hpp"
#include "dynamic_store.hpp"
#include "audio_engine.hpp"

#define LOG_TAG "OpenT9Native"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

NativeConfig g_config;
static SpatialScorer g_scorer;
static LexiconManager g_lexiconManager;
static NgramEngine g_ngramEngine;
static NgramEngine g_secondaryNgramEngine;
static TrigramEngine g_trigramEngine;
static TrigramEngine g_secondaryTrigramEngine;
static DawgEngine g_dawgEngine;
static MultiTapEngine g_multiTapEngine;
static DynamicStore g_dynamicStore;
static AudioEngine g_audioEngine;
static std::shared_mutex g_engineMutex;

static void syncEngineDataLocked() {
    g_ngramEngine.setNgramData(g_lexiconManager.getActiveNgramData(), g_lexiconManager.getActiveNgramSize());
    g_secondaryNgramEngine.setNgramData(g_lexiconManager.getInactiveNgramData(), g_lexiconManager.getInactiveNgramSize());
    g_trigramEngine.setTrigramData(g_lexiconManager.getActiveTrigramData(), g_lexiconManager.getActiveTrigramSize());
    g_secondaryTrigramEngine.setTrigramData(g_lexiconManager.getInactiveTrigramData(), g_lexiconManager.getInactiveTrigramSize());
    g_dawgEngine.setNgramEngine(&g_ngramEngine);
    g_dawgEngine.setSecondaryNgramEngine(&g_secondaryNgramEngine);
    g_dawgEngine.setTrigramEngine(&g_trigramEngine);
    g_dawgEngine.setSecondaryTrigramEngine(&g_secondaryTrigramEngine);
    if (g_lexiconManager.getActiveData()) {
        g_dawgEngine.setLexiconData(g_lexiconManager.getActiveData(), g_lexiconManager.getActiveSize());
        g_dawgEngine.setPrimaryIsIndonesian(std::strcmp(g_lexiconManager.getActiveLanguage(), "ID") == 0);
    }
    if (g_lexiconManager.getInactiveData()) {
        g_dawgEngine.setSecondaryLexiconData(g_lexiconManager.getInactiveData(), g_lexiconManager.getInactiveSize());
        g_dawgEngine.setSecondaryIsIndonesian(std::strcmp(g_lexiconManager.getActiveLanguage(), "ID") != 0);
    }
}

extern "C" {

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeSyncConfig(
    JNIEnv* env, jobject thiz,
    jfloat sigma, jint longPressMs, jint multiTapMs,
    jboolean autoSpace, jboolean slangBoost, jint decayDays) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    g_config.touch_variance_sigma = sigma;
    g_config.long_press_timeout_ms = longPressMs;
    g_config.multi_tap_timeout_ms = multiTapMs;
    g_config.auto_space_enabled = autoSpace ? 1 : 0;
    g_config.slang_boost_enabled = slangBoost ? 1 : 0;
    g_config.decay_half_life_days = decayDays;
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeSyncAudioConfig(
    JNIEnv* env, jobject thiz,
    jboolean enabled, jfloat volume, jint style) {
    {
        std::unique_lock<std::shared_mutex> lock(g_engineMutex);
        g_config.audio_enabled = enabled ? 1 : 0;
        g_config.audio_volume = volume;
        g_config.audio_style = style;
    }
    if (!enabled) {
        g_audioEngine.stop();
    }
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeStartAudio(
    JNIEnv* env, jobject thiz) {
    bool audioEnabled = false;
    {
        std::shared_lock<std::shared_mutex> lock(g_engineMutex);
        audioEnabled = (g_config.audio_enabled != 0);
    }
    if (audioEnabled) {
        g_audioEngine.start();
    }
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeStopAudio(
    JNIEnv* env, jobject thiz) {
    g_audioEngine.stop();
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeStopAudioIfIdle(
    JNIEnv* env, jobject thiz) {
    return g_audioEngine.stopIfIdle() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeInit(
    JNIEnv* env, jobject thiz, jstring dbPath) {
    const char* path = env->GetStringUTFChars(dbPath, nullptr);
    bool ok = g_dynamicStore.init(path);
    LOGI("nativeInit: dbPath=%s, ok=%d", path ? path : "null", ok ? 1 : 0);
    env->ReleaseStringUTFChars(dbPath, path);
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    g_dawgEngine.setDynamicStore(&g_dynamicStore);
    g_dawgEngine.setNgramEngine(&g_ngramEngine);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeLoadLexiconFd(
    JNIEnv* env, jobject thiz, jstring langCode, jint fd, jlong offset, jlong length) {
    const char* lang = env->GetStringUTFChars(langCode, nullptr);
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    bool ok = g_lexiconManager.loadFromFd(lang, fd, static_cast<off_t>(offset), static_cast<size_t>(length));
    if (ok) {
        syncEngineDataLocked();
    }
    env->ReleaseStringUTFChars(langCode, lang);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeLoadNgramFd(
    JNIEnv* env, jobject thiz, jstring langCode, jint fd, jlong offset, jlong length) {
    const char* lang = env->GetStringUTFChars(langCode, nullptr);
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    bool ok = g_lexiconManager.loadNgramFromFd(lang, fd, static_cast<off_t>(offset), static_cast<size_t>(length));
    if (ok) {
        syncEngineDataLocked();
    }
    env->ReleaseStringUTFChars(langCode, lang);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeLoadTrigramFd(
    JNIEnv* env, jobject thiz, jstring langCode, jint fd, jlong offset, jlong length) {
    const char* lang = env->GetStringUTFChars(langCode, nullptr);
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    bool ok = g_lexiconManager.loadTrigramFromFd(lang, fd, static_cast<off_t>(offset), static_cast<size_t>(length));
    if (ok) {
        syncEngineDataLocked();
    }
    env->ReleaseStringUTFChars(langCode, lang);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeSwitchLanguage(
    JNIEnv* env, jobject thiz, jstring langCode) {
    const char* lang = env->GetStringUTFChars(langCode, nullptr);
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    bool ok = g_lexiconManager.switchLanguage(lang);
    if (ok) {
        syncEngineDataLocked();
    }
    env->ReleaseStringUTFChars(langCode, lang);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeGetActiveLanguage(
    JNIEnv* env, jobject thiz) {
    std::shared_lock<std::shared_mutex> lock(g_engineMutex);
    return env->NewStringUTF(g_lexiconManager.getActiveLanguage());
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeUpdateKeyGeometry(
    JNIEnv* env, jobject thiz, jint digit, jfloat cx, jfloat cy) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    g_scorer.updateKeyGeometry(digit, cx, cy);
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeRecordCommittedCandidate(
    JNIEnv* env, jobject thiz, jint index) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    g_dawgEngine.recordCommittedCandidate(index, g_scorer);
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativePushStroke(
    JNIEnv* env, jobject thiz, jint digit, jfloat touchX, jfloat touchY) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    return g_dawgEngine.pushStroke(digit, touchX, touchY, g_scorer, g_config) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativePopStroke(
    JNIEnv* env, jobject thiz) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    return g_dawgEngine.popStroke() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeResetT9(
    JNIEnv* env, jobject thiz) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    g_dawgEngine.reset();
}

JNIEXPORT jint JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeGetCandidates(
    JNIEnv* env, jobject thiz, jobject directByteBuffer, jint maxBytes) {
    if (!directByteBuffer) return 0;
    uint8_t* buf = static_cast<uint8_t*>(env->GetDirectBufferAddress(directByteBuffer));
    if (!buf) return 0;
    std::shared_lock<std::shared_mutex> lock(g_engineMutex);
    return g_dawgEngine.serializeCandidates(buf, maxBytes);
}

JNIEXPORT jint JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeMultiTapKeyPress(
    JNIEnv* env, jobject thiz, jint digit, jlong timestampMs, jint shiftState, jobject directByteBuffer) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    bool committedPrev = false;
    char committedChar = 0;
    char cycleChar = g_multiTapEngine.onKeyPress(
        digit, static_cast<uint64_t>(timestampMs),
        static_cast<ShiftStateEnum>(shiftState),
        &committedPrev, &committedChar);

    if (directByteBuffer) {
        uint8_t* buf = static_cast<uint8_t*>(env->GetDirectBufferAddress(directByteBuffer));
        if (buf) {
            buf[0] = committedPrev ? 1 : 0;
            buf[1] = static_cast<uint8_t>(committedChar);
            buf[2] = static_cast<uint8_t>(cycleChar);
        }
    }
    return static_cast<jint>(cycleChar);
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeMultiTapTimeout(
    JNIEnv* env, jobject thiz, jlong timestampMs, jint timeoutMs, jobject directByteBuffer) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    char committed = 0;
    bool timedOut = g_multiTapEngine.checkTimeout(
        static_cast<uint64_t>(timestampMs),
        static_cast<uint32_t>(timeoutMs),
        &committed);

    if (timedOut && directByteBuffer) {
        uint8_t* buf = static_cast<uint8_t*>(env->GetDirectBufferAddress(directByteBuffer));
        if (buf) {
            buf[0] = static_cast<uint8_t>(committed);
        }
    }
    return timedOut ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jchar JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeMultiTapCommit(
    JNIEnv* env, jobject thiz) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    return static_cast<jchar>(g_multiTapEngine.commitActive());
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeMultiTapReset(
    JNIEnv* env, jobject thiz) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    g_multiTapEngine.reset();
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativePlayClick(
    JNIEnv* env, jobject thiz, jint style, jfloat volume) {
    g_audioEngine.playClick(static_cast<SoundStyle>(style), volume);
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeRecordUsage(
    JNIEnv* env, jobject thiz, jstring word, jlong nowSec) {
    if (!word) return;
    const char* str = env->GetStringUTFChars(word, nullptr);
    bool ok = g_dynamicStore.recordUsage(str, static_cast<uint64_t>(nowSec), 1);
    LOGI("recordUsage: word=%s, nowSec=%llu, ok=%d", str ? str : "null", static_cast<unsigned long long>(nowSec), ok ? 1 : 0);
    env->ReleaseStringUTFChars(word, str);
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeRecordUsageWeighted(
    JNIEnv* env, jobject thiz, jstring word, jlong nowSec, jint weight) {
    if (!word) return;
    const char* str = env->GetStringUTFChars(word, nullptr);
    uint32_t safeWeight = weight > 0 ? static_cast<uint32_t>(weight) : 1u;
    bool ok = g_dynamicStore.recordUsage(str, static_cast<uint64_t>(nowSec), safeWeight);
    LOGI("recordUsageWeighted: word=%s, nowSec=%llu, weight=%u, ok=%d",
         str ? str : "null", static_cast<unsigned long long>(nowSec), safeWeight, ok ? 1 : 0);
    env->ReleaseStringUTFChars(word, str);
}

JNIEXPORT jint JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeGetWordUsageCount(
    JNIEnv* env, jobject thiz, jstring word) {
    if (!word) return 0;
    const char* str = env->GetStringUTFChars(word, nullptr);
    uint32_t count = g_dynamicStore.getHitCount(str);
    env->ReleaseStringUTFChars(word, str);
    return static_cast<jint>(count);
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeRemoveWord(
    JNIEnv* env, jobject thiz, jstring word) {
    if (!word) return JNI_FALSE;
    const char* str = env->GetStringUTFChars(word, nullptr);
    bool ok = g_dynamicStore.removeWord(str);
    env->ReleaseStringUTFChars(word, str);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeAddWord(
    JNIEnv* env, jobject thiz, jstring word, jint freq, jlong nowSec) {
    if (!word) return JNI_FALSE;
    const char* str = env->GetStringUTFChars(word, nullptr);
    uint32_t safeFreq = freq > 0 ? static_cast<uint32_t>(freq) : 100u;
    bool ok = g_dynamicStore.addWord(str, safeFreq, static_cast<uint64_t>(nowSec));
    env->ReleaseStringUTFChars(word, str);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeGetUserDictionaryWords(
    JNIEnv* env, jobject thiz, jobject directByteBuffer, jint maxBytes) {
    if (!directByteBuffer || maxBytes < 4) return 0;
    uint8_t* buf = static_cast<uint8_t*>(env->GetDirectBufferAddress(directByteBuffer));
    if (!buf) return 0;
    return g_dynamicStore.serializeAllWords(buf, maxBytes);
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeResetUserDictionary(
    JNIEnv* env, jobject thiz) {
    g_dynamicStore.reset();
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeIsWordDeleted(
    JNIEnv* env, jobject thiz, jstring word) {
    if (!word) return JNI_FALSE;
    const char* str = env->GetStringUTFChars(word, nullptr);
    bool del = g_dynamicStore.isDeleted(str);
    env->ReleaseStringUTFChars(word, str);
    return del ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeFlushDynamicStore(
    JNIEnv* env, jobject thiz) {
    return g_dynamicStore.flushIfDirty() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeSetContextWord(
    JNIEnv* env, jobject thiz, jstring prevWord) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    if (!prevWord) {
        g_dawgEngine.setContextWord(nullptr);
        return;
    }
    const char* str = env->GetStringUTFChars(prevWord, nullptr);
    g_dawgEngine.setContextWord(str);
    env->ReleaseStringUTFChars(prevWord, str);
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeSetContextWords(
    JNIEnv* env, jobject thiz, jstring prev2Word, jstring prev1Word) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    const char* p2 = prev2Word ? env->GetStringUTFChars(prev2Word, nullptr) : nullptr;
    const char* p1 = prev1Word ? env->GetStringUTFChars(prev1Word, nullptr) : nullptr;
    g_dawgEngine.setContextWords(p2, p1);
    if (prev2Word) env->ReleaseStringUTFChars(prev2Word, p2);
    if (prev1Word) env->ReleaseStringUTFChars(prev1Word, p1);
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeNotifyCommittedWordLanguage(
    JNIEnv* env, jobject thiz, jstring word, jboolean isSentenceEnd) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    const char* w = word ? env->GetStringUTFChars(word, nullptr) : nullptr;
    g_dawgEngine.updateLanguagePriorFromCommit(w, isSentenceEnd == JNI_TRUE);
    if (word) env->ReleaseStringUTFChars(word, w);
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeRecordBigram(
    JNIEnv* env, jobject thiz, jstring prevWord, jstring nextWord, jlong nowSec) {
    if (!prevWord || !nextWord) return;
    const char* p = env->GetStringUTFChars(prevWord, nullptr);
    const char* n = env->GetStringUTFChars(nextWord, nullptr);
    g_dynamicStore.recordBigram(p, n, static_cast<uint64_t>(nowSec));
    env->ReleaseStringUTFChars(prevWord, p);
    env->ReleaseStringUTFChars(nextWord, n);
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeRecordTrigram(
    JNIEnv* env, jobject thiz, jstring prev2Word, jstring prev1Word, jstring nextWord, jlong nowSec) {
    if (!prev2Word || !prev1Word || !nextWord) return;
    const char* p2 = env->GetStringUTFChars(prev2Word, nullptr);
    const char* p1 = env->GetStringUTFChars(prev1Word, nullptr);
    const char* n = env->GetStringUTFChars(nextWord, nullptr);
    g_dynamicStore.recordTrigram(p2, p1, n, static_cast<uint64_t>(nowSec));
    env->ReleaseStringUTFChars(prev2Word, p2);
    env->ReleaseStringUTFChars(prev1Word, p1);
    env->ReleaseStringUTFChars(nextWord, n);
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeRecordExplicitPick(
    JNIEnv* env, jobject thiz, jstring word, jlong nowSec) {
    if (!word) return;
    const char* w = env->GetStringUTFChars(word, nullptr);
    g_dynamicStore.recordExplicitPick(w, static_cast<uint64_t>(nowSec));
    env->ReleaseStringUTFChars(word, w);
}

JNIEXPORT jint JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeGetNextWordCandidates(
    JNIEnv* env, jobject thiz, jstring prevWord, jobject directByteBuffer, jint maxBytes) {
    if (!prevWord || !directByteBuffer) return 0;
    uint8_t* buf = static_cast<uint8_t*>(env->GetDirectBufferAddress(directByteBuffer));
    if (!buf) return 0;
    const char* p = env->GetStringUTFChars(prevWord, nullptr);
    std::shared_lock<std::shared_mutex> lock(g_engineMutex);
    int written = g_dawgEngine.serializeNextWordCandidates(p, g_config, buf, maxBytes);
    env->ReleaseStringUTFChars(prevWord, p);
    return written;
}

JNIEXPORT jint JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeGetNextWordCandidates2(
    JNIEnv* env, jobject thiz, jstring prev2Word, jstring prev1Word, jobject directByteBuffer, jint maxBytes) {
    if (!prev1Word || !directByteBuffer) return 0;
    uint8_t* buf = static_cast<uint8_t*>(env->GetDirectBufferAddress(directByteBuffer));
    if (!buf) return 0;
    const char* p2 = prev2Word ? env->GetStringUTFChars(prev2Word, nullptr) : nullptr;
    const char* p1 = env->GetStringUTFChars(prev1Word, nullptr);
    std::shared_lock<std::shared_mutex> lock(g_engineMutex);
    int written = g_dawgEngine.serializeNextWordCandidates(p2, p1, g_config, buf, maxBytes);
    if (prev2Word) env->ReleaseStringUTFChars(prev2Word, p2);
    env->ReleaseStringUTFChars(prev1Word, p1);
    return written;
}

JNIEXPORT void JNICALL
Java_com_opent9_keyboard_jni_NativeEngineBridge_nativeSyncBilingualMode(
    JNIEnv* env, jobject thiz, jboolean enabled) {
    std::unique_lock<std::shared_mutex> lock(g_engineMutex);
    g_config.bilingual_enabled = enabled ? 1 : 0;
}

} // extern "C"
