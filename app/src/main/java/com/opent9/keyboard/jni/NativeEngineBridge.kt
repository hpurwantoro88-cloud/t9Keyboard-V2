package com.opent9.keyboard.jni

import java.nio.ByteBuffer

object NativeEngineBridge {

    var isNativeLoaded = false
        private set

    init {
        try {
            System.loadLibrary("opent9")
            isNativeLoaded = true
        } catch (_: UnsatisfiedLinkError) {
            isNativeLoaded = false
        }
    }

    // Pre-allocated direct memory buffers (zero JVM heap churn in hot typing loop)
    private val candidateBuffer: ByteBuffer = ByteBuffer.allocateDirect(2048)
    private val multiTapBuffer: ByteBuffer = ByteBuffer.allocateDirect(16)

    // Reusable UTF-8 candidate scratch buffer
    private val scratchBytes = ByteArray(256)

    external fun nativeInit(dbPath: String): Boolean
    external fun nativeSyncConfig(
        sigma: Float,
        longPressMs: Int,
        multiTapMs: Int,
        autoSpace: Boolean,
        slangBoost: Boolean,
        decayDays: Int
    )
    external fun nativeLoadLexiconFd(langCode: String, fd: Int, offset: Long, length: Long): Boolean
    external fun nativeLoadNgramFd(langCode: String, fd: Int, offset: Long, length: Long): Boolean
    external fun nativeLoadTrigramFd(langCode: String, fd: Int, offset: Long, length: Long): Boolean
    external fun nativeSwitchLanguage(langCode: String): Boolean
    external fun nativeGetActiveLanguage(): String
    external fun nativeUpdateKeyGeometry(digit: Int, cx: Float, cy: Float)
    external fun nativeRecordCommittedCandidate(index: Int)

    external fun nativePushStroke(digit: Int, touchX: Float, touchY: Float): Boolean
    external fun nativePopStroke(): Boolean
    external fun nativeResetT9()
    external fun nativeGetCandidates(buffer: ByteBuffer, maxBytes: Int): Int

    external fun nativeMultiTapKeyPress(digit: Int, timestampMs: Long, shiftState: Int, buffer: ByteBuffer): Int
    external fun nativeMultiTapTimeout(timestampMs: Long, timeoutMs: Int, buffer: ByteBuffer): Boolean
    external fun nativeMultiTapCommit(): Char
    external fun nativeMultiTapReset()

    external fun nativePlayClick(style: Int, volume: Float)
    external fun nativeSyncAudioConfig(enabled: Boolean, volume: Float, style: Int)
    external fun nativeStartAudio()
    external fun nativeStopAudio()
    external fun nativeStopAudioIfIdle(): Boolean
    external fun nativeRecordUsage(word: String, nowSec: Long)
    external fun nativeRecordUsageWeighted(word: String, nowSec: Long, weight: Int)
    external fun nativeGetWordUsageCount(word: String): Int
    external fun nativeRemoveWord(word: String): Boolean
    external fun nativeAddWord(word: String, freq: Int, nowSec: Long): Boolean
    external fun nativeGetUserDictionaryWords(buffer: ByteBuffer, maxBytes: Int): Int
    external fun nativeResetUserDictionary()
    external fun nativeIsWordDeleted(word: String): Boolean
    external fun nativeFlushDynamicStore(): Boolean
    external fun nativeSetContextWord(prevWord: String?)
    external fun nativeSetContextWords(prev2Word: String?, prev1Word: String?)
    external fun nativeNotifyCommittedWordLanguage(word: String?, isSentenceEnd: Boolean)
    external fun nativeRecordBigram(prevWord: String, nextWord: String, nowSec: Long)
    external fun nativeRecordTrigram(prev2Word: String, prev1Word: String, nextWord: String, nowSec: Long)
    external fun nativeRecordExplicitPick(word: String, nowSec: Long)
    external fun nativeGetNextWordCandidates(prevWord: String, buffer: ByteBuffer, maxBytes: Int): Int
    external fun nativeGetNextWordCandidates2(prev2Word: String?, prev1Word: String, buffer: ByteBuffer, maxBytes: Int): Int
    external fun nativeSyncBilingualMode(enabled: Boolean)

    private val fallbackDeletedWords = HashSet<String>()
    private val fallbackUsageCounts = HashMap<String, Int>()
    private val fallbackCustomWords = LinkedHashMap<String, Int>()
    private val fallbackBigrams = HashMap<String, LinkedHashMap<String, Int>>()
    private val fallbackTrigrams = HashMap<String, LinkedHashMap<String, Int>>()
    private val userDictBuffer: ByteBuffer = ByteBuffer.allocateDirect(64 * 1024)

    data class UserDictionaryEntry(val word: String, val baseFreq: Int)

    fun initEngine(dbPath: String): Boolean {
        if (!isNativeLoaded) return true
        return nativeInit(dbPath)
    }

    fun syncConfig(
        sigma: Float,
        longPressMs: Int,
        multiTapMs: Int,
        autoSpace: Boolean,
        slangBoost: Boolean,
        decayDays: Int
    ) {
        if (!isNativeLoaded) return
        nativeSyncConfig(sigma, longPressMs, multiTapMs, autoSpace, slangBoost, decayDays)
    }

    fun syncAudioConfig(enabled: Boolean, volume: Float, style: Int) {
        if (!isNativeLoaded) return
        nativeSyncAudioConfig(enabled, volume, style)
    }

    @Volatile
    var isImeWindowVisible: Boolean = false
        private set

    fun setImeWindowVisible(visible: Boolean) {
        isImeWindowVisible = visible
    }

    private val audioExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "OpenT9-Audio").apply { isDaemon = true }
    }

    fun runAudioOpAsync(block: () -> Unit) {
        if (isNativeLoaded) {
            audioExecutor.execute(block)
        } else {
            block()
        }
    }

    fun startAudio() {
        if (!isNativeLoaded) return
        nativeStartAudio()
    }

    fun startAudioAsync() {
        runAudioOpAsync { startAudio() }
    }

    fun stopAudio() {
        if (!isNativeLoaded) return
        nativeStopAudio()
    }

    fun stopAudioAsync() {
        runAudioOpAsync { stopAudio() }
    }

    fun stopAudioIfImeHidden() {
        if (!isImeWindowVisible) {
            stopAudio()
        }
    }

    fun stopAudioIfImeHiddenAsync() {
        runAudioOpAsync { stopAudioIfImeHidden() }
    }

    fun stopAudioIfIdle(): Boolean {
        if (!isNativeLoaded) return false
        return nativeStopAudioIfIdle()
    }

    fun stopAudioIfIdleAsync() {
        runAudioOpAsync { stopAudioIfIdle() }
    }

    fun loadLexiconFd(langCode: String, fd: Int, offset: Long, length: Long): Boolean {
        if (!isNativeLoaded) return true
        return nativeLoadLexiconFd(langCode, fd, offset, length)
    }

    fun loadNgramFd(langCode: String, fd: Int, offset: Long, length: Long): Boolean {
        if (!isNativeLoaded) return true
        return nativeLoadNgramFd(langCode, fd, offset, length)
    }

    fun loadTrigramFd(langCode: String, fd: Int, offset: Long, length: Long): Boolean {
        if (!isNativeLoaded) return true
        return nativeLoadTrigramFd(langCode, fd, offset, length)
    }

    private var fallbackLanguage = "ID"

    fun switchLanguage(langCode: String): Boolean {
        fallbackLanguage = langCode
        if (!isNativeLoaded) return true
        return nativeSwitchLanguage(langCode)
    }

    fun getActiveLanguage(): String {
        if (!isNativeLoaded) return fallbackLanguage
        return nativeGetActiveLanguage()
    }

    fun updateKeyGeometry(digit: Int, cx: Float, cy: Float) {
        if (!isNativeLoaded) return
        nativeUpdateKeyGeometry(digit, cx, cy)
    }

    fun recordCommittedCandidate(index: Int) {
        if (!isNativeLoaded || index < 0) return
        nativeRecordCommittedCandidate(index)
    }

    fun pushStroke(digit: Int, touchX: Float, touchY: Float): Boolean {
        if (!isNativeLoaded) return true
        return nativePushStroke(digit, touchX, touchY)
    }

    fun popStroke(): Boolean {
        if (!isNativeLoaded) return true
        return nativePopStroke()
    }

    fun resetT9() {
        if (!isNativeLoaded) return
        nativeResetT9()
    }

    private val fallbackSequences = mapOf(
        1 to ".,?!'@#1",
        2 to "abc2",
        3 to "def3",
        4 to "ghi4",
        5 to "jkl5",
        6 to "mno6",
        7 to "pqrs7",
        8 to "tuv8",
        9 to "wxyz9",
        0 to " 0\n"
    )
    private var fallbackActiveDigit = -1
    private var fallbackCycleIndex = 0
    private var fallbackLastPressTime = 0L
    private var fallbackCurrentChar = 0.toChar()

    fun multiTapReset() {
        if (!isNativeLoaded) {
            fallbackActiveDigit = -1
            fallbackCycleIndex = 0
            fallbackLastPressTime = 0L
            fallbackCurrentChar = 0.toChar()
            return
        }
        nativeMultiTapReset()
    }

    fun multiTapCommit(): Char {
        if (!isNativeLoaded) {
            if (fallbackActiveDigit == -1) return 0.toChar()
            val committed = fallbackCurrentChar
            multiTapReset()
            return committed
        }
        return nativeMultiTapCommit()
    }

    fun playClick(style: Int, volume: Float) {
        if (!isNativeLoaded) return
        nativePlayClick(style, volume)
    }

    fun recordUsage(word: String, nowSec: Long, weight: Int = 1) {
        val safeWeight = weight.coerceIn(1, 10)
        val lower = word.lowercase()
        fallbackUsageCounts[lower] = (fallbackUsageCounts[lower] ?: 0) + safeWeight
        if (!isNativeLoaded) return
        if (safeWeight == 1) {
            nativeRecordUsage(lower, nowSec)
        } else {
            nativeRecordUsageWeighted(lower, nowSec, safeWeight)
        }
    }

    fun getWordUsageCount(word: String): Int {
        val lower = word.lowercase()
        if (!isNativeLoaded) {
            return fallbackUsageCounts[lower] ?: 0
        }
        return nativeGetWordUsageCount(lower)
    }

    fun removeWord(word: String): Boolean {
        val lower = word.lowercase()
        fallbackDeletedWords.add(lower)
        fallbackCustomWords.remove(lower)
        if (!isNativeLoaded) return true
        return nativeRemoveWord(word)
    }

    fun addUserWord(word: String, freq: Int = 500, nowSec: Long = System.currentTimeMillis() / 1000L): Boolean {
        val canonical = word.trim().lowercase()
        if (canonical.isEmpty()) return false
        val safeFreq = freq.coerceAtLeast(1)
        fallbackDeletedWords.remove(canonical)
        fallbackCustomWords[canonical] = safeFreq
        if (!isNativeLoaded) return true
        return nativeAddWord(canonical, safeFreq, nowSec)
    }

    fun getUserDictionaryWords(): List<UserDictionaryEntry> {
        if (!isNativeLoaded) {
            return fallbackCustomWords.entries
                .map { UserDictionaryEntry(it.key, it.value) }
                .sortedBy { it.word }
        }
        synchronized(userDictBuffer) {
            userDictBuffer.clear()
            val bytesWritten = nativeGetUserDictionaryWords(userDictBuffer, userDictBuffer.capacity())
            return parseUserDictionaryBuffer(userDictBuffer, bytesWritten)
        }
    }

    internal fun parseUserDictionaryBuffer(buffer: ByteBuffer, bytesWritten: Int): List<UserDictionaryEntry> {
        if (bytesWritten < 4 || bytesWritten > buffer.capacity()) return emptyList()
        buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN)
        buffer.position(0)
        val count = buffer.int
        if (count <= 0) return emptyList()
        val result = ArrayList<UserDictionaryEntry>(count.coerceAtMost(4096))
        for (i in 0 until count) {
            if (buffer.position() >= bytesWritten) break
            val len = buffer.get().toInt() and 0xFF
            if (buffer.position() + len + 4 > bytesWritten) break
            val target = if (len <= scratchBytes.size) scratchBytes else ByteArray(len)
            buffer.get(target, 0, len)
            val freq = buffer.int
            result.add(UserDictionaryEntry(String(target, 0, len, Charsets.UTF_8), freq))
        }
        return result.sortedBy { it.word }
    }

    fun isWordDeleted(word: String): Boolean {
        val lower = word.lowercase()
        if (fallbackDeletedWords.contains(lower)) return true
        if (!isNativeLoaded) return false
        return nativeIsWordDeleted(lower)
    }

    fun resetUserDictionary() {
        fallbackDeletedWords.clear()
        fallbackUsageCounts.clear()
        fallbackCustomWords.clear()
        fallbackBigrams.clear()
        fallbackTrigrams.clear()
        if (!isNativeLoaded) return
        nativeResetUserDictionary()
    }

    fun flushDynamicStore(): Boolean {
        if (!isNativeLoaded) return true
        return nativeFlushDynamicStore()
    }

    @Volatile
    var isBilingualEnabled: Boolean = false
        private set

    fun syncBilingualMode(enabled: Boolean) {
        isBilingualEnabled = enabled
        if (!isNativeLoaded) return
        nativeSyncBilingualMode(enabled)
    }

    fun setContextWord(prevWord: String?) {
        if (!isNativeLoaded) return
        nativeSetContextWord(prevWord)
    }

    fun setContextWords(prev2Word: String?, prev1Word: String?) {
        if (!isNativeLoaded) return
        nativeSetContextWords(prev2Word, prev1Word)
    }

    fun notifyCommittedWordLanguage(word: String?, isSentenceEnd: Boolean) {
        if (!isNativeLoaded) return
        nativeNotifyCommittedWordLanguage(word, isSentenceEnd)
    }

    fun recordBigram(prevWord: String, nextWord: String, nowSec: Long) {
        val prevCanon = prevWord.lowercase().replace("'", "").replace("-", "")
        if (prevCanon.isNotEmpty() && nextWord.isNotEmpty()) {
            val map = fallbackBigrams.getOrPut(prevCanon) { LinkedHashMap() }
            map[nextWord] = (map[nextWord] ?: 0) + 1
        }
        if (!isNativeLoaded) return
        nativeRecordBigram(prevWord, nextWord, nowSec)
    }

    fun recordTrigram(prev2Word: String, prev1Word: String, nextWord: String, nowSec: Long) {
        val p2 = prev2Word.lowercase().replace("'", "").replace("-", "")
        val p1 = prev1Word.lowercase().replace("'", "").replace("-", "")
        if (p2.isNotEmpty() && p1.isNotEmpty() && nextWord.isNotEmpty()) {
            val map = fallbackTrigrams.getOrPut("$p2\u001f$p1") { LinkedHashMap() }
            map[nextWord] = (map[nextWord] ?: 0) + 1
        }
        if (!isNativeLoaded) return
        nativeRecordTrigram(prev2Word, prev1Word, nextWord, nowSec)
    }

    fun recordExplicitPick(word: String, nowSec: Long) {
        if (word.isBlank() || !isNativeLoaded) return
        nativeRecordExplicitPick(word, nowSec)
    }

    fun getNextWordCandidates(prevWord: String): List<String> = getNextWordCandidates(null, prevWord)

    fun getNextWordCandidates(prev2Word: String?, prev1Word: String): List<String> {
        if (prev1Word.isBlank()) return emptyList()
        if (!isNativeLoaded) {
            val merged = LinkedHashMap<String, Int>()
            if (!prev2Word.isNullOrBlank()) {
                val p2 = prev2Word.lowercase().replace("'", "").replace("-", "")
                val p1 = prev1Word.lowercase().replace("'", "").replace("-", "")
                fallbackTrigrams["$p2\u001f$p1"]?.forEach { (w, cnt) ->
                    merged[w] = (merged[w] ?: 0) + cnt * 3
                }
            }
            val prevCanon = prev1Word.lowercase().replace("'", "").replace("-", "")
            fallbackBigrams[prevCanon]?.forEach { (w, cnt) ->
                merged[w] = (merged[w] ?: 0) + cnt
            }
            if (merged.isEmpty()) return emptyList()
            return merged.entries
                .sortedByDescending { it.value }
                .map { it.key }
                .filterNot { isWordDeleted(it.lowercase().replace("'", "")) }
                .take(16)
        }
        synchronized(candidateBuffer) {
            candidateBuffer.clear()
            val bytesWritten = if (prev2Word.isNullOrBlank()) {
                nativeGetNextWordCandidates(prev1Word, candidateBuffer, candidateBuffer.capacity())
            } else {
                nativeGetNextWordCandidates2(prev2Word, prev1Word, candidateBuffer, candidateBuffer.capacity())
            }
            return parseCandidatesFromBuffer(candidateBuffer, bytesWritten)
        }
    }

    fun getCandidates(): List<String> {
        if (!isNativeLoaded) return emptyList()
        synchronized(candidateBuffer) {
            candidateBuffer.clear()
            val bytesWritten = nativeGetCandidates(candidateBuffer, candidateBuffer.capacity())
            return parseCandidatesFromBuffer(candidateBuffer, bytesWritten)
        }
    }

    internal fun parseCandidatesFromBuffer(buffer: ByteBuffer, bytesWritten: Int): List<String> {
        if (bytesWritten <= 0 || bytesWritten > buffer.capacity()) return emptyList()

        buffer.position(0)
        val count = buffer.get().toInt() and 0xFF
        if (count == 0) return emptyList()

        val results = ArrayList<String>(count)
        for (i in 0 until count) {
            if (buffer.position() >= bytesWritten) break
            val len = buffer.get().toInt() and 0xFF
            if (buffer.position() + len > bytesWritten) break
            val target = if (len <= scratchBytes.size) scratchBytes else ByteArray(len)
            buffer.get(target, 0, len)
            results.add(String(target, 0, len, Charsets.UTF_8))
        }
        return results
    }

    data class MultiTapResult(val committedPrev: Boolean, val committedChar: Char, val activeChar: Char)

    fun handleMultiTapPress(digit: Int, timestampMs: Long, shiftState: Int): MultiTapResult {
        if (!isNativeLoaded) {
            val seq = fallbackSequences[digit] ?: return MultiTapResult(false, 0.toChar(), (digit + '0'.code).toChar())
            var committedPrev = false
            var committedChar = 0.toChar()

            var effectiveShift = shiftState
            if (fallbackActiveDigit != -1 && fallbackActiveDigit != digit) {
                committedPrev = true
                committedChar = fallbackCurrentChar
                fallbackActiveDigit = digit
                fallbackCycleIndex = 0
                if (effectiveShift == 1) {
                    effectiveShift = 0
                }
            } else if (fallbackActiveDigit == digit) {
                fallbackCycleIndex = (fallbackCycleIndex + 1) % seq.length
            } else {
                fallbackActiveDigit = digit
                fallbackCycleIndex = 0
            }

            fallbackLastPressTime = timestampMs
            val baseChar = seq[fallbackCycleIndex]
            fallbackCurrentChar = if ((effectiveShift == 1 || effectiveShift == 2) && baseChar.isLowerCase()) {
                baseChar.uppercaseChar()
            } else {
                baseChar
            }
            return MultiTapResult(committedPrev, committedChar, fallbackCurrentChar)
        }
        synchronized(multiTapBuffer) {
            multiTapBuffer.clear()
            nativeMultiTapKeyPress(digit, timestampMs, shiftState, multiTapBuffer)
            multiTapBuffer.position(0)
            val committedPrev = multiTapBuffer.get().toInt() == 1
            val committedChar = multiTapBuffer.get().toInt().toChar()
            val activeChar = multiTapBuffer.get().toInt().toChar()
            return MultiTapResult(committedPrev, committedChar, activeChar)
        }
    }

    fun handleMultiTapTimeout(timestampMs: Long, timeoutMs: Int): Char? {
        if (!isNativeLoaded) {
            if (fallbackActiveDigit != -1 && (timestampMs - fallbackLastPressTime) >= timeoutMs) {
                val committed = fallbackCurrentChar
                multiTapReset()
                return committed
            }
            return null
        }
        synchronized(multiTapBuffer) {
            multiTapBuffer.clear()
            val timedOut = nativeMultiTapTimeout(timestampMs, timeoutMs, multiTapBuffer)
            if (timedOut) {
                multiTapBuffer.position(0)
                return multiTapBuffer.get().toInt().toChar()
            }
            return null
        }
    }
}
