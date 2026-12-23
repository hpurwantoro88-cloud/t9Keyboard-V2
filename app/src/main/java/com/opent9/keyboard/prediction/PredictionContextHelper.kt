package com.opent9.keyboard.prediction

import android.view.inputmethod.InputConnection

/**
 * Extracts preceding word context from the active InputConnection for
 * Idle Next-Word Prediction and contextual T9 disambiguation.
 */
object PredictionContextHelper {

    data class ContextInfo(
        val prevWord: String?,
        val hasTrailingSpace: Boolean,
        val isSentenceStart: Boolean,
        val prev2Word: String? = null
    )

    fun extractContext(ic: InputConnection?): ContextInfo {
        if (ic == null) {
            return ContextInfo(prevWord = null, hasTrailingSpace = false, isSentenceStart = true)
        }
        val textBefore = try {
            ic.getTextBeforeCursor(64, 0)?.toString() ?: ""
        } catch (_: Exception) {
            ""
        }
        return extractFromText(textBefore)
    }

    fun extractFromText(textBeforeCursor: String): ContextInfo {
        if (textBeforeCursor.isEmpty()) {
            return ContextInfo(prevWord = null, hasTrailingSpace = false, isSentenceStart = true)
        }

        val lastChar = textBeforeCursor.last()
        if (!lastChar.isWhitespace()) {
            return ContextInfo(prevWord = null, hasTrailingSpace = false, isSentenceStart = false)
        }

        var end = textBeforeCursor.length - 1
        while (end >= 0 && textBeforeCursor[end].isWhitespace()) {
            end--
        }
        if (end < 0) {
            return ContextInfo(prevWord = null, hasTrailingSpace = true, isSentenceStart = true)
        }

        var punctIdx = end
        while (punctIdx >= 0 && textBeforeCursor[punctIdx] in CLOSING_DELIMITERS) {
            punctIdx--
        }
        if (punctIdx >= 0) {
            val punctChar = textBeforeCursor[punctIdx]
            if (punctChar == '.' || punctChar == '!' || punctChar == '?') {
                return ContextInfo(prevWord = null, hasTrailingSpace = true, isSentenceStart = true)
            }
        }

        var start = end
        while (start >= 0 && !textBeforeCursor[start].isWhitespace()) {
            start--
        }
        val rawToken = textBeforeCursor.substring(start + 1, end + 1)
        val cleaned = cleanWordToken(rawToken)
        if (cleaned.isEmpty()) {
            return ContextInfo(prevWord = null, hasTrailingSpace = true, isSentenceStart = false)
        }

        var end2 = start
        while (end2 >= 0 && textBeforeCursor[end2].isWhitespace()) {
            end2--
        }
        val prev2Cleaned = if (end2 >= 0) {
            var p2 = end2
            while (p2 >= 0 && textBeforeCursor[p2] in CLOSING_DELIMITERS) {
                p2--
            }
            if (p2 >= 0 && (textBeforeCursor[p2] == '.' || textBeforeCursor[p2] == '!' || textBeforeCursor[p2] == '?')) {
                null
            } else {
                var start2 = end2
                while (start2 >= 0 && !textBeforeCursor[start2].isWhitespace()) {
                    start2--
                }
                cleanWordToken(textBeforeCursor.substring(start2 + 1, end2 + 1)).ifEmpty { null }
            }
        } else {
            null
        }

        return ContextInfo(prevWord = cleaned, hasTrailingSpace = true, isSentenceStart = false, prev2Word = prev2Cleaned)
    }

    private fun cleanWordToken(token: String): String {
        var s = 0
        var e = token.length - 1
        while (s <= e && !token[s].isLetter()) s++
        while (e >= s && !token[e].isLetter()) e--
        if (s > e) return ""

        val core = token.substring(s, e + 1)
        if (core.any { it.isDigit() }) return ""
        return core
    }

    private val CLOSING_DELIMITERS = charArrayOf('"', '\'', '”', '’', ')', ']', '}')
}
