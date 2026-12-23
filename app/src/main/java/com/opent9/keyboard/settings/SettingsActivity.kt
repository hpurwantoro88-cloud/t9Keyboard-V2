package com.opent9.keyboard.settings

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import com.opent9.keyboard.R
import com.opent9.keyboard.jni.NativeEngineBridge
import com.opent9.keyboard.prediction.LearnedWordsRepository
import com.opent9.keyboard.ui.KeyboardFeedbackManager

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val themePref = prefs.getString("app_theme", "system") ?: "system"
        applyNightMode(themePref)

        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(android.R.id.content, SettingsFragment())
                .commit()
        }
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    companion object {
        fun applyNightMode(themeMode: String) {
            val mode = when (themeMode.lowercase()) {
                "light" -> AppCompatDelegate.MODE_NIGHT_NO
                "dark" -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
            AppCompatDelegate.setDefaultNightMode(mode)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}

class SettingsFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)

        val ctx = requireContext()
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val feedbackManager = KeyboardFeedbackManager(ctx) { null }

        findPreference<Preference>("app_theme")?.setOnPreferenceChangeListener { _, newValue ->
            val modeStr = newValue as? String ?: "system"
            SettingsActivity.applyNightMode(modeStr)
            true
        }

        findPreference<Preference>("haptic_enabled")?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as? Boolean ?: true
            if (enabled) {
                val intensity = prefs.getInt("vibration_intensity", 25).toLong()
                feedbackManager.playHapticPreview(intensity)
            }
            true
        }

        findPreference<Preference>("vibration_intensity")?.setOnPreferenceChangeListener { _, newValue ->
            val intensity = (newValue as? Number)?.toLong() ?: 25L
            feedbackManager.playHapticPreview(intensity)
            true
        }

        findPreference<Preference>("audio_enabled")?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as? Boolean ?: true
            val volume = (prefs.getInt("audio_volume", 60) / 100f).coerceIn(0f, 1f)
            val style = (prefs.getString("audio_style", "0") ?: "0").toIntOrNull() ?: 0
            applyAudioPreferenceChange(enabled, volume, style, feedbackManager)
            true
        }

        findPreference<Preference>("audio_volume")?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = prefs.getBoolean("audio_enabled", true)
            val volPct = (newValue as? Number)?.toInt() ?: 60
            val volume = (volPct / 100f).coerceIn(0f, 1f)
            val style = (prefs.getString("audio_style", "0") ?: "0").toIntOrNull() ?: 0
            applyAudioPreferenceChange(enabled, volume, style, feedbackManager)
            true
        }

        findPreference<Preference>("audio_style")?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = prefs.getBoolean("audio_enabled", true)
            val style = (newValue as? String)?.toIntOrNull() ?: 0
            val volume = (prefs.getInt("audio_volume", 60) / 100f).coerceIn(0f, 1f)
            applyAudioPreferenceChange(enabled, volume, style, feedbackManager)
            true
        }

        findPreference<Preference>("rearrange_keyboard_layout")?.setOnPreferenceClickListener {
            val intent = android.content.Intent(requireContext(), RearrangeLayoutActivity::class.java)
            startActivity(intent)
            true
        }

        findPreference<Preference>("manage_user_dictionary")?.setOnPreferenceClickListener {
            val intent = android.content.Intent(requireContext(), UserDictionaryActivity::class.java)
            startActivity(intent)
            true
        }

        findPreference<Preference>("reset_user_dictionary")?.setOnPreferenceClickListener {
            context?.let { ctx ->
                AlertDialog.Builder(ctx)
                    .setTitle(R.string.reset_dict_dialog_title)
                    .setMessage(R.string.reset_dict_dialog_message)
                    .setPositiveButton(R.string.btn_reset) { _, _ ->
                        LearnedWordsRepository(ctx).clearAll()
                        Toast.makeText(ctx, R.string.toast_dict_cleared, Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton(R.string.dialog_cancel, null)
                    .show()
            }
            true
        }
    }

    override fun onStop() {
        super.onStop()
        NativeEngineBridge.stopAudioIfImeHiddenAsync()
    }

    companion object {
        internal fun applyAudioPreferenceChange(
            enabled: Boolean,
            volume: Float,
            style: Int,
            feedbackManager: KeyboardFeedbackManager,
            runAsync: Boolean = NativeEngineBridge.isNativeLoaded,
            syncConfig: (Boolean, Float, Int) -> Unit = NativeEngineBridge::syncAudioConfig,
            startAudio: () -> Unit = NativeEngineBridge::startAudio,
            stopAudioIfHidden: () -> Unit = NativeEngineBridge::stopAudioIfImeHidden
        ) {
            val safeVolume = volume.coerceIn(0f, 1f)
            val action = {
                syncConfig(enabled, safeVolume, style)
                if (enabled && safeVolume > 0f) {
                    startAudio()
                    feedbackManager.playAudioPreview(style, safeVolume, respectRingerMode = false)
                } else if (!enabled) {
                    stopAudioIfHidden()
                }
            }
            if (runAsync) {
                NativeEngineBridge.runAudioOpAsync(action)
            } else {
                action()
            }
        }
    }
}
