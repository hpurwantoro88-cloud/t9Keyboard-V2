package com.opent9.keyboard.prediction

import com.opent9.keyboard.jni.NativeEngineBridge

/**
 * Provides lightweight conversational sentence-starter suggestions for empty fields
 * or right after sentence-ending punctuation ('.', '!', '?'), filtered against the
 * user blacklist.
 */
object SentenceStarters {

    private val indonesianStarters = listOf(
        "aku", "saya", "iya", "oke", "halo", "lagi", "tolong", "terima",
        "maaf", "boleh", "nanti", "jadi"
    )

    private val englishStarters = listOf(
        "I", "I'm", "yes", "no", "hello", "hey", "thanks", "please",
        "we", "can", "let", "sorry"
    )

    fun getStarters(languageCode: String): List<String> {
        val base = when (languageCode.uppercase()) {
            "ID" -> indonesianStarters
            else -> englishStarters
        }
        return base.filterNot { word ->
            NativeEngineBridge.isWordDeleted(EnglishOrthography.toCanonical(word))
        }
    }
}
