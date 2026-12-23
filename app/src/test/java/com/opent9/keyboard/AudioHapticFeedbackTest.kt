package com.opent9.keyboard

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.opent9.keyboard.settings.SettingsObserver
import com.opent9.keyboard.ui.FlickDirection
import com.opent9.keyboard.ui.T9KeyboardView
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AudioHapticFeedbackTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun testAudioFeedbackToggleAndSettings() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val observer = SettingsObserver(context)
        observer.start()

        // Default state
        assertTrue(observer.isAudioEnabled())
        assertEquals(0.6f, observer.getAudioVolume(), 0.01f)
        assertEquals(0, observer.getAudioStyle())

        // Toggle OFF
        prefs.edit().putBoolean("audio_enabled", false).apply()
        assertFalse(observer.isAudioEnabled())

        // Change volume and style
        prefs.edit()
            .putBoolean("audio_enabled", true)
            .putInt("audio_volume", 90)
            .putString("audio_style", "2") // Minimalist Click
            .apply()

        assertTrue(observer.isAudioEnabled())
        assertEquals(0.9f, observer.getAudioVolume(), 0.01f)
        assertEquals(2, observer.getAudioStyle())

        observer.stop()
    }

    @Test
    fun testHapticFeedbackToggleAndIntensity() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val observer = SettingsObserver(context)
        observer.start()

        // Default state
        assertTrue(observer.isHapticEnabled())
        assertEquals(25L, observer.getVibrationIntensity())

        // Toggle OFF
        prefs.edit().putBoolean("haptic_enabled", false).apply()
        assertFalse(observer.isHapticEnabled())

        // Change intensity slider (5ms to 100ms)
        prefs.edit()
            .putBoolean("haptic_enabled", true)
            .putInt("vibration_intensity", 80)
            .apply()

        assertTrue(observer.isHapticEnabled())
        assertEquals(80L, observer.getVibrationIntensity())

        observer.stop()
    }

    @Test
    fun testPlayClickFeedbackDoesNotThrowWhenDisabled() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit()
            .putBoolean("audio_enabled", false)
            .putBoolean("haptic_enabled", false)
            .apply()

        val observer = SettingsObserver(context)
        observer.start()

        val view = T9KeyboardView(context)
        view.settingsObserver = observer

        // Calling playClickFeedback when both are disabled should execute cleanly without exception
        try {
            view.playClickFeedback()
        } catch (e: Exception) {
            fail("playClickFeedback should not throw when feedback is disabled: ${e.message}")
        }

        observer.stop()
    }

    @Test
    fun testPlayClickFeedbackDoesNotThrowWhenEnabled() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit()
            .putBoolean("audio_enabled", true)
            .putInt("audio_volume", 75)
            .putString("audio_style", "1")
            .putBoolean("haptic_enabled", true)
            .putInt("vibration_intensity", 45)
            .apply()

        val observer = SettingsObserver(context)
        observer.start()

        val view = T9KeyboardView(context)
        view.settingsObserver = observer

        try {
            view.playClickFeedback()
        } catch (e: Exception) {
            fail("playClickFeedback should not throw when feedback is enabled: ${e.message}")
        }

        observer.stop()
    }

    @Test
    fun testFeedbackInvokedOnTouchGestureCallbacks() {
        val observer = SettingsObserver(context)
        observer.start()

        var clickFeedbackCalls = 0
        val view = object : T9KeyboardView(context) {
            override fun playClickFeedback() {
                super.playClickFeedback()
                clickFeedbackCalls++
            }
        }
        view.settingsObserver = observer
        view.layout(0, 0, 1080, 780)

        val sampleKey = view.keyAtlas.keys[0]

        // 1. onKeyTap
        clickFeedbackCalls = 0
        view.onKeyTap(sampleKey, sampleKey.centerX, sampleKey.centerY)
        assertEquals(1, clickFeedbackCalls)

        // 2. onKeyFlick
        clickFeedbackCalls = 0
        view.onKeyFlick(sampleKey, FlickDirection.UP)
        assertEquals(1, clickFeedbackCalls)

        // 3. onKeyLongPress
        clickFeedbackCalls = 0
        view.onKeyLongPress(sampleKey)
        assertEquals(1, clickFeedbackCalls)

        // 4. onSpaceScrub
        clickFeedbackCalls = 0
        view.onSpaceScrub(1)
        assertEquals(1, clickFeedbackCalls)

        // 5. onPillTap
        clickFeedbackCalls = 0
        view.onPillTap()
        assertEquals(1, clickFeedbackCalls)

        // 6. onCandidateTap
        clickFeedbackCalls = 0
        view.onCandidateTap(0)
        assertEquals(1, clickFeedbackCalls)

        observer.stop()
    }

    @Test
    fun testNativeEngineBridgeUtf8CandidateDecoding() {
        val words = listOf("don’t", "café", "selamat")
        val buf = java.nio.ByteBuffer.allocateDirect(256)
        buf.put(words.size.toByte())
        for (w in words) {
            val bytes = w.toByteArray(Charsets.UTF_8)
            buf.put(bytes.size.toByte())
            buf.put(bytes)
        }
        val bytesWritten = buf.position()
        val parsed = com.opent9.keyboard.jni.NativeEngineBridge.parseCandidatesFromBuffer(buf, bytesWritten)
        assertEquals(words, parsed)
    }

    @Test
    fun testAudioAndHapticLivePreviewAndRingerModeGuard() {
        val mockAudioManager = io.mockk.mockk<android.media.AudioManager>(relaxed = true)
        val wrappedContext = object : android.content.ContextWrapper(context) {
            override fun getSystemService(name: String): Any? {
                return if (name == Context.AUDIO_SERVICE) mockAudioManager else super.getSystemService(name)
            }
        }
        val observer = SettingsObserver(context)
        observer.start()
        val fm = com.opent9.keyboard.ui.KeyboardFeedbackManager(wrappedContext) { observer }

        // Silent mode suppresses sound when respectRingerMode=true
        io.mockk.every { mockAudioManager.ringerMode } returns android.media.AudioManager.RINGER_MODE_SILENT
        fm.playAudioPreview(1, 0.5f, respectRingerMode = true)
        io.mockk.verify(exactly = 0) { mockAudioManager.playSoundEffect(any(), any<Float>()) }

        // Preview bypasses silent guard when respectRingerMode=false
        fm.playAudioPreview(0, 0.8f, respectRingerMode = false)
        io.mockk.verify(exactly = 1) { mockAudioManager.playSoundEffect(android.media.AudioManager.FX_KEY_CLICK, 0.8f) }

        // Normal ringer mode allows click feedback sound
        io.mockk.every { mockAudioManager.ringerMode } returns android.media.AudioManager.RINGER_MODE_NORMAL
        fm.playAudioPreview(2, 0.6f, respectRingerMode = true)
        io.mockk.verify(exactly = 1) { mockAudioManager.playSoundEffect(android.media.AudioManager.FX_KEY_CLICK, 0.6f) }

        // Zero volume never plays sound
        fm.playAudioPreview(0, 0f, respectRingerMode = false)
        io.mockk.verify(exactly = 2) { mockAudioManager.playSoundEffect(any(), any<Float>()) }

        // Silent mode suppresses playClickFeedback() audio
        io.mockk.every { mockAudioManager.ringerMode } returns android.media.AudioManager.RINGER_MODE_SILENT
        fm.playClickFeedback()
        io.mockk.verify(exactly = 2) { mockAudioManager.playSoundEffect(any(), any<Float>()) }

        fm.playHapticPreview(35L)
        observer.stop()
    }

    @Test
    fun testSettingsAudioPreferenceChangeGuards() {
        val mockAudioManager = io.mockk.mockk<android.media.AudioManager>(relaxed = true)
        io.mockk.every { mockAudioManager.ringerMode } returns android.media.AudioManager.RINGER_MODE_NORMAL
        val wrappedContext = object : android.content.ContextWrapper(context) {
            override fun getSystemService(name: String): Any? {
                return if (name == Context.AUDIO_SERVICE) mockAudioManager else super.getSystemService(name)
            }
        }
        val fm = com.opent9.keyboard.ui.KeyboardFeedbackManager(wrappedContext) { null }

        var syncedEnabled: Boolean? = null
        var syncedVolume: Float? = null
        var startCalls = 0
        var stopCalls = 0

        // Volume = 0f must sync config but NOT start audio or play preview
        com.opent9.keyboard.settings.SettingsFragment.applyAudioPreferenceChange(
            enabled = true,
            volume = 0f,
            style = 1,
            feedbackManager = fm,
            runAsync = false,
            syncConfig = { e, v, _ -> syncedEnabled = e; syncedVolume = v },
            startAudio = { startCalls++ },
            stopAudioIfHidden = { stopCalls++ }
        )
        assertEquals(true, syncedEnabled)
        assertEquals(0f, syncedVolume ?: -1f, 0.0001f)
        assertEquals(0, startCalls)
        assertEquals(0, stopCalls)
        io.mockk.verify(exactly = 0) { mockAudioManager.playSoundEffect(any(), any<Float>()) }

        // Enabled = false must NOT start audio or play preview, and calls stopAudioIfHidden
        com.opent9.keyboard.settings.SettingsFragment.applyAudioPreferenceChange(
            enabled = false,
            volume = 0.8f,
            style = 2,
            feedbackManager = fm,
            runAsync = false,
            syncConfig = { e, v, _ -> syncedEnabled = e; syncedVolume = v },
            startAudio = { startCalls++ },
            stopAudioIfHidden = { stopCalls++ }
        )
        assertEquals(false, syncedEnabled)
        assertEquals(0.8f, syncedVolume ?: -1f, 0.0001f)
        assertEquals(0, startCalls)
        assertEquals(1, stopCalls)
        io.mockk.verify(exactly = 0) { mockAudioManager.playSoundEffect(any(), any<Float>()) }

        // Enabled = true with positive volume starts audio and plays preview
        com.opent9.keyboard.settings.SettingsFragment.applyAudioPreferenceChange(
            enabled = true,
            volume = 0.5f,
            style = 0,
            feedbackManager = fm,
            runAsync = false,
            syncConfig = { e, v, _ -> syncedEnabled = e; syncedVolume = v },
            startAudio = { startCalls++ },
            stopAudioIfHidden = { stopCalls++ }
        )
        assertEquals(true, syncedEnabled)
        assertEquals(0.5f, syncedVolume ?: -1f, 0.0001f)
        assertEquals(1, startCalls)
        assertEquals(1, stopCalls)
        io.mockk.verify(exactly = 1) { mockAudioManager.playSoundEffect(android.media.AudioManager.FX_KEY_CLICK, 0.5f) }
    }

    @Test
    fun testImeWindowVisibilityFlag() {
        com.opent9.keyboard.jni.NativeEngineBridge.setImeWindowVisible(true)
        assertTrue(com.opent9.keyboard.jni.NativeEngineBridge.isImeWindowVisible)
        com.opent9.keyboard.jni.NativeEngineBridge.stopAudioIfImeHidden()

        com.opent9.keyboard.jni.NativeEngineBridge.setImeWindowVisible(false)
        assertFalse(com.opent9.keyboard.jni.NativeEngineBridge.isImeWindowVisible)
        com.opent9.keyboard.jni.NativeEngineBridge.stopAudioIfImeHidden()
    }
}
