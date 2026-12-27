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
     * Measures candidate words and calculates horizontal bounds keyed by LOGICAL index
     * so hit-testing and commitCandidateIndex(logicalIndex) remain invariant.
     * - Active composing / word correction (`!isIdlePrediction`): alternating center-weighted
     *   order `[..., #5, #3, #1, #0, #2, #4, ...]` with `#0` anchored to [anchorCenterX]
     *   (clamped so `#0` never overlaps the left pill when it fits in the viewport).
     * - Idle NWP / sentence starters (`isIdlePrediction`): left-aligned `[#0, #1, #2, ...]`
     *   starting at [candidateViewportLeft] so priority order reads naturally with zero gap.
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
        anchorCenterX: Float = candidateViewportLeft + (candidateViewportWidth / 2f),
        candidateTextWidth: FloatArray? = null,
        formatWord: (String) -> String
    ) {
        val minWidth = 56f * density
        val padding = 20f * density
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
            candidateTextWidth?.set(i, textW)
            candidateItemWidth[i] = (textW + padding).coerceAtLeast(minWidth)
        }

        val vpRight = candidateViewportLeft + candidateViewportWidth
        outBounds.initialScroll = 0f

        if (isIdlePrediction) {
            // Left-aligned sequential order: [0, 1, 2, ..., count-1]
            var curX = candidateViewportLeft
            for (i in 0 until count) {
                candidateVisualOrder[i] = i
                val w = candidateItemWidth[i]
                candidateItemLeft[i] = curX
                candidateItemRight[i] = curX + w
                curX += w
            }
            outBounds.maxScroll = 0f
            outBounds.minScroll = (vpRight - curX).coerceAtMost(0f)
            return
        }

        // Symmetric alternating visual slot order: [..., 5, 3, 1, 0, 2, 4, ...]
        var slot = 0
        var odd = if ((count - 1) % 2 == 1) count - 1 else count - 2
        while (odd >= 1) {
            candidateVisualOrder[slot++] = odd
            odd -= 2
        }
        candidateVisualOrder[slot++] = 0
        var even = 2
        while (even < count) {
            candidateVisualOrder[slot++] = even
            even += 2
        }

        // Anchor logical #0 to physical keyboard center (clamped inside viewport if it fits)
        val viewportCenterX = candidateViewportLeft + (candidateViewportWidth / 2f)
        val w0 = candidateItemWidth[0]
        val minCenter = candidateViewportLeft + (w0 / 2f)
        val maxCenter = vpRight - (w0 / 2f)
        val centerX = if (minCenter <= maxCenter) anchorCenterX.coerceIn(minCenter, maxCenter) else viewportCenterX
        candidateItemLeft[0] = centerX - (w0 / 2f)
        candidateItemRight[0] = candidateItemLeft[0] + w0

        // Place odd candidates (#1, #3, #5, ...) expanding leftward from #0
        var leftCurX = candidateItemLeft[0]
        var leftIdx = 1
        while (leftIdx < count) {
            val w = candidateItemWidth[leftIdx]
            candidateItemRight[leftIdx] = leftCurX
            candidateItemLeft[leftIdx] = leftCurX - w
            leftCurX -= w
            leftIdx += 2
        }

        // Place even candidates (#2, #4, #6, ...) expanding rightward from #0
        var rightCurX = candidateItemRight[0]
        var rightIdx = 2
        while (rightIdx < count) {
            val w = candidateItemWidth[rightIdx]
            candidateItemLeft[rightIdx] = rightCurX
            candidateItemRight[rightIdx] = rightCurX + w
            rightCurX += w
            rightIdx += 2
        }

        val leftmostX = candidateItemLeft[candidateVisualOrder[0]]
        val rightmostX = candidateItemRight[candidateVisualOrder[count - 1]]

        // Positive scroll pans right (reveals clipped left items #3/#5/...); negative pans left (reveals #4/#6/...)
        outBounds.maxScroll = (candidateViewportLeft - leftmostX).coerceAtLeast(0f)
        outBounds.minScroll = (vpRight - rightmostX).coerceAtMost(0f)
    }

    /**
     * Returns true when a candidate cell's centered label overlaps the visible viewport.
     */
    fun isTextVisibleInViewport(
        itemLeft: Float,
        itemRight: Float,
        textWidth: Float,
        scrollOffset: Float,
        viewportLeft: Float,
        viewportRight: Float
    ): Boolean {
        val center = (itemLeft + itemRight) / 2f + scrollOffset
        val halfText = textWidth / 2f
        return (center + halfText) > viewportLeft && (center - halfText) < viewportRight
    }

    /**
     * Hit-tests a candidate touch X coordinate, rejecting ghost taps on blank padding of
     * edge-clipped items whose rendered text is not yet visible in the viewport.
     */
    fun hitTestCandidate(
        touchX: Float,
        scrollOffset: Float,
        count: Int,
        viewportLeft: Float,
        viewportRight: Float,
        candidateItemLeft: FloatArray,
        candidateItemRight: FloatArray,
        candidateTextWidth: FloatArray? = null,
        density: Float = 1f
    ): Int? {
        if (touchX < viewportLeft || touchX > viewportRight) return null
        val adjustedX = touchX - scrollOffset
        val clampedCount = count.coerceAtMost(16)
        for (i in 0 until clampedCount) {
            val left = candidateItemLeft[i]
            val right = candidateItemRight[i]
            if (adjustedX in left..right) {
                val tw = candidateTextWidth?.get(i) ?: 0f
                if (tw > 0f) {
                    val center = (left + right) / 2f + scrollOffset
                    val textLeft = center - (tw / 2f)
                    val textRight = center + (tw / 2f)
                    val visibleOverlap = minOf(textRight, viewportRight) - maxOf(textLeft, viewportLeft)
                    val minRequired = minOf(tw, 6f * density)
                    if (visibleOverlap < minRequired) return null
                }
                return i
            }
        }
        return null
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
