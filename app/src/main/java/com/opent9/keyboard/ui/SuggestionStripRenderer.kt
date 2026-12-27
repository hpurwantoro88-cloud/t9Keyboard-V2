package com.opent9.keyboard.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/**
 * Dedicated renderer for suggestion strips (Page 0 T9/ABC candidates) and symbol layer tabs (Page 2).
 * Ensures zero heap allocations during onDraw rendering cycles.
 */
class SuggestionStripRenderer(
    private val stripBackgroundPaint: Paint,
    private val pillPaint: Paint,
    private val pillTextPaint: Paint,
    private val candidateTextPaint: Paint,
    private val candidatePrefixPaint: Paint,
    private val dividerPaint: Paint,
    private val keyBackgroundPaint: Paint,
    private val keyBorderPaint: Paint,
    private val subTextPaint: Paint,
    private val candidateUnderlinePaint: Paint? = null,
    private val scratchRect: RectF = RectF()
) {

    /**
     * Draws the candidate suggestions strip and mode toggle pill (T9 / ABC).
     * Active composing / word correction uses alternating center-weighted visual slots
     * ([..., #3, #1, #0, #2, #4, ...]) with bold + crisp underline on #0;
     * idle predictions render left-aligned ([#0, #1, #2, ...]) without highlight.
     */
    fun drawSuggestionStrip(
        canvas: Canvas,
        keyAtlas: KeyAtlas,
        scrollOffset: Float,
        isT9Mode: Boolean,
        candidates: List<String>,
        candidateItemLeft: FloatArray,
        candidateItemRight: FloatArray,
        density: Float,
        isIdlePrediction: Boolean = false,
        candidateVisualOrder: IntArray? = null,
        candidateTextWidth: FloatArray? = null,
        formatWord: (String) -> String
    ) {
        canvas.drawRect(keyAtlas.stripBounds, stripBackgroundPaint)

        // Fixed Left Pill (12% width)
        val pillMargin = 4f * density
        val pillRadius = 4f * density
        scratchRect.set(
            keyAtlas.pillBounds.left + pillMargin,
            keyAtlas.pillBounds.top + pillMargin,
            keyAtlas.pillBounds.right - pillMargin,
            keyAtlas.pillBounds.bottom - pillMargin
        )
        canvas.drawRoundRect(scratchRect, pillRadius, pillRadius, pillPaint)
        val pillLabel = if (isT9Mode) "T9" else "ABC"
        val pillTextY = keyAtlas.pillBounds.centerY() - ((pillTextPaint.descent() + pillTextPaint.ascent()) / 2f)
        canvas.drawText(pillLabel, keyAtlas.pillBounds.centerX(), pillTextY, pillTextPaint)

        // Divider between pill and viewport
        canvas.drawLine(
            keyAtlas.candidateViewportBounds.left, keyAtlas.stripBounds.top + (2f * density),
            keyAtlas.candidateViewportBounds.left, keyAtlas.stripBounds.bottom - (2f * density),
            dividerPaint
        )

        // Candidate Viewport (88% width) with clip & bidirectional scroll
        canvas.save()
        canvas.clipRect(keyAtlas.candidateViewportBounds)
        canvas.translate(scrollOffset, 0f)

        val candCount = candidates.size.coerceAtMost(16)
        val isCompactStrip = keyAtlas.stripHeight <= 34f * density
        val textY = keyAtlas.stripBounds.centerY() - ((candidateTextPaint.descent() + candidateTextPaint.ascent()) / 2f)
        val primaryTextY = if (isCompactStrip) textY - (0.75f * density) else textY
        val vpLeft = keyAtlas.candidateViewportBounds.left
        val vpRight = keyAtlas.candidateViewportBounds.right

        for (slot in 0 until candCount) {
            val i = candidateVisualOrder?.get(slot) ?: slot
            val left = candidateItemLeft[i]
            val right = candidateItemRight[i]
            val cellCenterX = (left + right) / 2f
            val word = formatWord(candidates[i])

            val isPrimaryActive = (i == 0 && !isIdlePrediction)
            val paint = if (isPrimaryActive) candidatePrefixPaint else candidateTextPaint
            val drawY = if (isPrimaryActive) primaryTextY else textY
            val textX = if (paint.textAlign == Paint.Align.CENTER) cellCenterX else left + 12f * density
            canvas.drawText(word, textX, drawY, paint)

            val measuredW = candidateTextWidth?.get(i)?.takeIf { it > 0f }
            if (isPrimaryActive) {
                val textW = measuredW ?: paint.measureText(word)
                val lineLeft = if (paint.textAlign == Paint.Align.CENTER) cellCenterX - (textW / 2f) else textX
                val underlineY = computeUnderlineY(drawY, paint.descent(), keyAtlas.stripBounds.bottom, density)
                val uPaint = candidateUnderlinePaint ?: dividerPaint
                canvas.drawLine(lineLeft, underlineY, lineLeft + textW, underlineY, uPaint)
            }

            // Draw divider strictly between adjacent visual slots whose labels intersect the viewport
            if (slot < candCount - 1) {
                val drawDivider = if (candidateTextWidth != null) {
                    val curW = candidateTextWidth[i]
                    val nextIdx = candidateVisualOrder?.get(slot + 1) ?: (slot + 1)
                    val nextW = candidateTextWidth[nextIdx]
                    val curVisible = curW <= 0f || CandidateMeasurementHelper.isTextVisibleInViewport(
                        left, right, curW, scrollOffset, vpLeft, vpRight
                    )
                    val nextVisible = nextW <= 0f || CandidateMeasurementHelper.isTextVisibleInViewport(
                        candidateItemLeft[nextIdx], candidateItemRight[nextIdx], nextW,
                        scrollOffset, vpLeft, vpRight
                    )
                    curVisible && nextVisible
                } else {
                    true
                }
                if (drawDivider) {
                    canvas.drawLine(
                        right,
                        keyAtlas.stripBounds.top + (2.67f * density),
                        right,
                        keyAtlas.stripBounds.bottom - (2.67f * density),
                        dividerPaint
                    )
                }
            }
        }
        canvas.restore()
    }

    companion object {
        internal fun computeUnderlineY(
            baselineY: Float,
            descent: Float,
            stripBottom: Float,
            density: Float
        ): Float {
            val rawY = baselineY + (descent * 0.65f).coerceAtLeast(1.5f * density)
            val safeBottom = stripBottom - (1.5f * density)
            return rawY.coerceAtMost(safeBottom)
        }
    }
}
