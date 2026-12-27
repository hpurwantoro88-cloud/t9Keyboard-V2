package com.opent9.keyboard.ui

import android.graphics.Paint

/**
 * Handles candidate text measurement, horizontal bounds calculation,
 * word formatting, and display labels.
 */
object CandidateMeasurementHelper {

    data class ScrollBounds(
        var minScroll: Float = 0f,
        var maxScroll: Float = 0f,
        var initialScroll: Float = 0f
    )

    /**
     * Measures candidate words with logical #0 placed visually at the viewport center
     * (visual order: [#1, #0, #2, #3, ...]), storing bounds keyed by LOGICAL index
     * so hit-testing and commitCandidateIndex(logicalIndex) remain invariant.
     * Zero heap allocations during hot path execution.
     */
    fun recomputeCandidateLayout(
        candidates: List<String>,
        candidateTextPaint: Paint,
        candidatePrefixPaint: Paint,
        candidateViewportLeft: Float,
        candidateViewportWidth: Float,
        density: Float,
        candidateItemLeft: FloatArray,
        candidateItemWidth: FloatArray,
        candidateItemRight: FloatArray,
        candidateVisualOrder: IntArray,
        isIdlePrediction: Boolean,
        outBounds: ScrollBounds,
        formatWord: (String) -> String
    ) {
        val minWidth = 64f * density
        val padding = 24f * density
        val count = candidates.size.coerceAtMost(16)
        if (count == 0) {
            outBounds.minScroll = 0f
            outBounds.maxScroll = 0f
            outBounds.initialScroll = 0f
            return
        }

        // Measure widths keyed by logical index; #0 uses bold paint when highlighted
        for (i in 0 until count) {
            val word = formatWord(candidates[i])
            val paint = if (i == 0 && !isIdlePrediction) candidatePrefixPaint else candidateTextPaint
            val textW = paint.measureText(word)
            candidateItemWidth[i] = (textW + padding).coerceAtLeast(minWidth)
        }

        // Visual slot order: [1, 0, 2, 3, ..., count-1]
        if (count == 1) {
            candidateVisualOrder[0] = 0
        } else {
            candidateVisualOrder[0] = 1
            candidateVisualOrder[1] = 0
            for (i in 2 until count) {
                candidateVisualOrder[i] = i
            }
        }

        // Anchor logical #0 dead-center in the candidate viewport
        val viewportCenterX = candidateViewportLeft + (candidateViewportWidth / 2f)
        val w0 = candidateItemWidth[0]
        candidateItemLeft[0] = viewportCenterX - (w0 / 2f)
        candidateItemRight[0] = candidateItemLeft[0] + w0

        // Place logical #1 immediately to the left of #0
        if (count >= 2) {
            val w1 = candidateItemWidth[1]
            candidateItemRight[1] = candidateItemLeft[0]
            candidateItemLeft[1] = candidateItemRight[1] - w1
        }

        // Place logical #2..count-1 sequentially to the right of #0
        var curX = candidateItemRight[0]
        for (i in 2 until count) {
            val w = candidateItemWidth[i]
            candidateItemLeft[i] = curX
            candidateItemRight[i] = curX + w
            curX += w
        }

        val leftmostX = candidateItemLeft[candidateVisualOrder[0]]
        val rightmostX = candidateItemRight[candidateVisualOrder[count - 1]]
        val vpRight = candidateViewportLeft + candidateViewportWidth

        outBounds.initialScroll = 0f
        // Positive scroll pans right (reveals clipped left item #1); negative pans left (reveals #3+)
        outBounds.maxScroll = (candidateViewportLeft - leftmostX).coerceAtLeast(0f)
        outBounds.minScroll = (vpRight - rightmostX).coerceAtMost(0f)
    }

    /**
     * Backward-compatible overload returning negative-or-zero max scroll for legacy callers.
     */
    fun recomputeCandidateLayout(
        candidates: List<String>,
        candidateTextPaint: Paint,
        candidateViewportLeft: Float,
        candidateViewportWidth: Float,
        density: Float,
        candidateItemLeft: FloatArray,
        candidateItemWidth: FloatArray,
        candidateItemRight: FloatArray,
        formatWord: (String) -> String
    ): Float {
        val visualOrder = IntArray(16)
        val bounds = ScrollBounds()
        recomputeCandidateLayout(
            candidates = candidates,
            candidateTextPaint = candidateTextPaint,
            candidatePrefixPaint = candidateTextPaint,
            candidateViewportLeft = candidateViewportLeft,
            candidateViewportWidth = candidateViewportWidth,
            density = density,
            candidateItemLeft = candidateItemLeft,
            candidateItemWidth = candidateItemWidth,
            candidateItemRight = candidateItemRight,
            candidateVisualOrder = visualOrder,
            isIdlePrediction = false,
            outBounds = bounds,
            formatWord = formatWord
        )
        return bounds.minScroll
    }

    fun formatCandidateWord(
        raw: String,
        isWordCorrectionActive: Boolean,
        shiftState: Int
    ): String {
        if (isWordCorrectionActive) {
            return raw
        }
        return when (shiftState) {
            1 -> raw.replaceFirstChar { it.uppercase() }
            2 -> raw.uppercase()
            else -> if (raw == "I" || raw.startsWith("I'")) raw else raw.lowercase()
        }
    }

    fun getDisplayLabel(
        key: KeyInfo,
        shiftState: Int,
        isCandidatesEmpty: Boolean,
        isIdlePrediction: Boolean = false
    ): String {
        val isUppercase = when (shiftState) {
            2 -> true
            1 -> isCandidatesEmpty || isIdlePrediction
            else -> false
        }
        return if (key.type == KeyType.DIGIT_T9) {
            if (isUppercase) key.upperPrimaryLabel else key.lowerPrimaryLabel
        } else {
            key.primaryLabel
        }
    }
}
