package com.opent9.keyboard.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.inputmethod.EditorInfo

/**
 * Dedicated renderer for Page 4 Emoji Picker:
 * - Top 8-tab bar with dimmed inactive icons, pill highlight, glow indicator, and divider
 * - Scrollable packed grid (6x4 portrait, 10x3 landscape; 2-col span & auto-shrink for wide kaomoji)
 * - Slim vertical scrollbar thumb and cached top/bottom fade gradients
 * - 5-button bordered bottom control bar (ABC, ?123, vector Space, vector Del, vector Enter)
 *
 * Guarantees zero heap allocations during steady-state draw frames.
 */
class EmojiPageRenderer(
    private val pillPaint: Paint,
    private val keyPressedPaint: Paint,
    private val keyBackgroundPaint: Paint,
    private val subTextPaint: Paint,
    private val emojiGlyphPaint: Paint,
    private val emoticonTextPaint: Paint,
    private val emojiTabTextPaint: Paint,
    private val indicatorGlowPaint: Paint? = null,
    private val stripBackgroundPaint: Paint = keyBackgroundPaint,
    private val actionKeyPaint: Paint = keyBackgroundPaint,
    private val keyBorderPaint: Paint? = null,
    private val dividerPaint: Paint? = null,
    private val iconPaint: Paint? = null,
    private val iconFillPaint: Paint? = null,
    private val backgroundColorProvider: (() -> Int)? = null,
    private val scratchRect: RectF = RectF(),
    private val iconPath: Path = Path()
) {

    private val ctrlTextPaint = Paint(subTextPaint).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val scrollbarTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val scrollbarThumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private var cachedFadeBgColor: Int = Color.TRANSPARENT
    private var cachedFadeGridTop: Float = -1f
    private var cachedFadeGridBottom: Float = -1f
    private var cachedFadeHeight: Float = -1f
    private var topFadeShader: LinearGradient? = null
    private var bottomFadeShader: LinearGradient? = null

    private fun ensureFadeShaders(bgColor: Int, gridTop: Float, gridBottom: Float, fadeHeight: Float) {
        if (cachedFadeBgColor == bgColor &&
            cachedFadeGridTop == gridTop &&
            cachedFadeGridBottom == gridBottom &&
            cachedFadeHeight == fadeHeight &&
            topFadeShader != null &&
            bottomFadeShader != null
        ) {
            return
        }
        val transparent = Color.argb(0, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor))
        topFadeShader = LinearGradient(0f, gridTop, 0f, gridTop + fadeHeight, bgColor, transparent, Shader.TileMode.CLAMP)
        bottomFadeShader = LinearGradient(0f, gridBottom - fadeHeight, 0f, gridBottom, transparent, bgColor, Shader.TileMode.CLAMP)
        cachedFadeBgColor = bgColor
        cachedFadeGridTop = gridTop
        cachedFadeGridBottom = gridBottom
        cachedFadeHeight = fadeHeight
    }

    fun invalidateCaches() {
        topFadeShader = null
        bottomFadeShader = null
    }

    /**
     * Renders the complete Page 4 Emoji page.
     */
    fun drawEmojiPage(
        canvas: Canvas,
        emojiAtlas: EmojiAtlas,
        emojiScrollOffset: Float,
        activeTabIndex: Int?,
        activeGridIndex: Int?,
        activeControlIndex: Int?,
        density: Float,
        imeAction: Int = EditorInfo.IME_ACTION_UNSPECIFIED
    ) {
        val offsetX = emojiAtlas.currentOffsetX
        val totalWidth = emojiAtlas.currentTotalWidth.takeIf { it > 0f }
            ?: (emojiAtlas.gridContentWidth + emojiAtlas.scrollbarReserveWidth)
        val tabHeight = emojiAtlas.tabHeight
        val gridTop = emojiAtlas.gridTop
        val gridBottom = emojiAtlas.gridBottom
        val ctrlTop = gridBottom
        val ctrlHeight = emojiAtlas.ctrlHeight
        val bgColor = backgroundColorProvider?.invoke() ?: Color.TRANSPARENT

        // 1. Top Category Tab Bar (strip backdrop + bottom divider + inset pills + dimmed inactive tabs)
        scratchRect.set(offsetX, 0f, offsetX + totalWidth, tabHeight)
        canvas.drawRect(scratchRect, stripBackgroundPaint)

        val tabCount = emojiAtlas.categories.size
        val tabMarginH = 2f * density
        val tabMarginV = 3f * density
        val savedTabAlpha = emojiTabTextPaint.alpha
        val savedEmoticonAlpha = emoticonTextPaint.alpha

        for (i in 0 until tabCount) {
            val bounds = emojiAtlas.categoryTabBounds[i]
            val isSelected = i == emojiAtlas.activeCategoryIndex
            scratchRect.set(
                bounds.left + tabMarginH,
                bounds.top + tabMarginV,
                bounds.right - tabMarginH,
                bounds.bottom - tabMarginV
            )
            if (isSelected) {
                canvas.drawRoundRect(scratchRect, 8f * density, 8f * density, pillPaint)
                if (indicatorGlowPaint != null) {
                    val barHalfW = minOf(12f * density, scratchRect.width() * 0.32f)
                    val barH = 2.5f * density
                    val barTop = scratchRect.bottom - barH - (1.5f * density)
                    canvas.drawRoundRect(
                        scratchRect.centerX() - barHalfW,
                        barTop,
                        scratchRect.centerX() + barHalfW,
                        barTop + barH,
                        1.5f * density,
                        1.5f * density,
                        indicatorGlowPaint
                    )
                }
            } else if (i == activeTabIndex) {
                canvas.drawRoundRect(scratchRect, 8f * density, 8f * density, keyPressedPaint)
            }

            val tabIcon = emojiAtlas.categoryTabIcons[i]
            val isAsciiTab = emojiAtlas.isTextEmoticon(tabIcon)
            val tabPaint = if (isAsciiTab) emoticonTextPaint else emojiTabTextPaint
            tabPaint.alpha = if (isSelected) 255 else 115
            val textY = bounds.centerY() - ((tabPaint.descent() + tabPaint.ascent()) / 2f)
            canvas.drawText(tabIcon, bounds.centerX(), textY, tabPaint)
        }
        emojiTabTextPaint.alpha = savedTabAlpha
        emoticonTextPaint.alpha = savedEmoticonAlpha

        dividerPaint?.let {
            canvas.drawLine(offsetX, tabHeight, offsetX + totalWidth, tabHeight, it)
        }

        // 2. Active Category Packed Scrollable Grid
        val scrollY = emojiScrollOffset
        val rowHeight = emojiAtlas.gridRowHeight
        val colWidth = emojiAtlas.gridColWidth
        val gridContentW = emojiAtlas.gridContentWidth
        val activeEmojis = emojiAtlas.getActiveEmojiList()
        val maxScroll = emojiAtlas.computeMaxScroll(emojiAtlas.activeCategoryIndex)

        canvas.save()
        canvas.clipRect(offsetX, gridTop, offsetX + gridContentW, gridBottom)

        val totalRows = emojiAtlas.getVisualRowCount(emojiAtlas.activeCategoryIndex)
        if (rowHeight > 0f && totalRows > 0) {
            val startRow = maxOf(0, ((-scrollY) / rowHeight).toInt())
            val endRow = minOf(totalRows - 1, ((-scrollY + emojiAtlas.visibleGridHeight) / rowHeight).toInt() + 1)
            val originalEmoticonSize = emoticonTextPaint.textSize
            val minEmoticonSize = 9f * density
            val cellPaddingH = 3f * density

            for (r in startRow..endRow) {
                val rStart = emojiAtlas.getRowStart(r)
                val rEnd = emojiAtlas.getRowEnd(r)
                val top = gridTop + (r * rowHeight) + scrollY
                val bottom = top + rowHeight

                for (idx in rStart until rEnd) {
                    if (idx !in activeEmojis.indices) continue
                    val col = emojiAtlas.getPackedCol(idx)
                    val span = emojiAtlas.getPackedSpan(idx)
                    val left = offsetX + (col * colWidth)
                    val right = left + (span * colWidth)

                    if (idx == activeGridIndex) {
                        scratchRect.set(
                            left + 2f * density,
                            top + 2f * density,
                            right - 2f * density,
                            bottom - 2f * density
                        )
                        canvas.drawRoundRect(scratchRect, 8f * density, 8f * density, keyPressedPaint)
                    }

                    val emojiStr = activeEmojis[idx]
                    val isText = emojiAtlas.isTextEmoticon(emojiStr)
                    val itemPaint = if (isText) emoticonTextPaint else emojiGlyphPaint

                    if (isText) {
                        val maxTextWidth = ((right - left) - (cellPaddingH * 2f)).coerceAtLeast(10f)
                        val measured = itemPaint.measureText(emojiStr)
                        if (measured > maxTextWidth && measured > 0f) {
                            itemPaint.textSize = (originalEmoticonSize * (maxTextWidth / measured)).coerceAtLeast(minEmoticonSize)
                        } else {
                            itemPaint.textSize = originalEmoticonSize
                        }
                    }

                    val textY = top + (rowHeight / 2f) - ((itemPaint.descent() + itemPaint.ascent()) / 2f)
                    if (isText) {
                        canvas.save()
                        canvas.clipRect(left + 1f * density, top, right - 1f * density, bottom)
                        canvas.drawText(emojiStr, (left + right) / 2f, textY, itemPaint)
                        canvas.restore()
                    } else {
                        canvas.drawText(emojiStr, (left + right) / 2f, textY, itemPaint)
                    }
                }
            }
            emoticonTextPaint.textSize = originalEmoticonSize
        }

        // Cached top/bottom fade gradients when scrollable content extends past viewport
        val fadeHeight = minOf(14f * density, emojiAtlas.visibleGridHeight * 0.2f)
        if (bgColor != Color.TRANSPARENT && fadeHeight > 1f && maxScroll < -1f) {
            ensureFadeShaders(bgColor, gridTop, gridBottom, fadeHeight)
            if (scrollY < -1f) {
                fadePaint.shader = topFadeShader
                canvas.drawRect(offsetX, gridTop, offsetX + gridContentW, gridTop + fadeHeight, fadePaint)
            }
            if (scrollY > maxScroll + 1f) {
                fadePaint.shader = bottomFadeShader
                canvas.drawRect(offsetX, gridBottom - fadeHeight, offsetX + gridContentW, gridBottom, fadePaint)
            }
            fadePaint.shader = null
        }

        canvas.restore()

        // Slim vertical scrollbar track & thumb
        if (maxScroll < -1f && emojiAtlas.scrollbarReserveWidth > 0f) {
            val totalContentHeight = totalRows * rowHeight
            if (totalContentHeight > 0f) {
                val trackW = 2.8f * density
                val trackPadV = 5f * density
                val trackLeft = offsetX + gridContentW + ((emojiAtlas.scrollbarReserveWidth - trackW) / 2f)
                val trackTop = gridTop + trackPadV
                val trackBottom = gridBottom - trackPadV
                val trackH = (trackBottom - trackTop).coerceAtLeast(1f)

                val baseColor = emojiGlyphPaint.color
                val r = Color.red(baseColor)
                val g = Color.green(baseColor)
                val b = Color.blue(baseColor)
                scrollbarTrackPaint.color = Color.argb(18, r, g, b)
                scrollbarThumbPaint.color = Color.argb(82, r, g, b)

                val radius = trackW / 2f
                scratchRect.set(trackLeft, trackTop, trackLeft + trackW, trackBottom)
                canvas.drawRoundRect(scratchRect, radius, radius, scrollbarTrackPaint)

                val viewportRatio = (emojiAtlas.visibleGridHeight / totalContentHeight).coerceIn(0.12f, 1f)
                val thumbH = maxOf(18f * density, trackH * viewportRatio)
                val progress = ((-scrollY) / (-maxScroll)).coerceIn(0f, 1f)
                val thumbTop = trackTop + progress * (trackH - thumbH)
                scratchRect.set(trackLeft, thumbTop, trackLeft + trackW, thumbTop + thumbH)
                canvas.drawRoundRect(scratchRect, radius, radius, scrollbarThumbPaint)
            }
        }

        // 3. Bottom Control Bar (strip backdrop + top divider + 5 bordered inset buttons)
        scratchRect.set(offsetX, ctrlTop, offsetX + totalWidth, ctrlTop + ctrlHeight)
        canvas.drawRect(scratchRect, stripBackgroundPaint)
        dividerPaint?.let {
            canvas.drawLine(offsetX, ctrlTop, offsetX + totalWidth, ctrlTop, it)
        }

        ctrlTextPaint.color = emojiGlyphPaint.color
        ctrlTextPaint.textSize = (12.5f * density).coerceAtMost(ctrlHeight * 0.42f)

        val ctrlMarginH = 2.5f * density
        val ctrlMarginV = 3.5f * density
        val cornerRadius = 8f * density
        val ctrlRow = emojiAtlas.controlRowBounds

        for (i in 0 until EmojiAtlas.CTRL_COUNT) {
            val bounds = ctrlRow[i]
            if (bounds.isEmpty) continue
            scratchRect.set(
                bounds.left + ctrlMarginH,
                bounds.top + ctrlMarginV,
                bounds.right - ctrlMarginH,
                bounds.bottom - ctrlMarginV
            )
            val isPressed = i == activeControlIndex
            val bgPaint = when {
                isPressed -> keyPressedPaint
                i == EmojiAtlas.CTRL_SPACE -> keyBackgroundPaint
                else -> actionKeyPaint
            }
            canvas.drawRoundRect(scratchRect, cornerRadius, cornerRadius, bgPaint)
            keyBorderPaint?.let {
                canvas.drawRoundRect(scratchRect, cornerRadius, cornerRadius, it)
            }

            val cx = scratchRect.centerX()
            val cy = scratchRect.centerY()
            val minDim = minOf(scratchRect.width(), scratchRect.height())

            when (i) {
                EmojiAtlas.CTRL_ABC -> {
                    val textY = cy - ((ctrlTextPaint.descent() + ctrlTextPaint.ascent()) / 2f)
                    canvas.drawText("ABC", cx, textY, ctrlTextPaint)
                }
                EmojiAtlas.CTRL_SYMBOLS -> {
                    val textY = cy - ((ctrlTextPaint.descent() + ctrlTextPaint.ascent()) / 2f)
                    canvas.drawText("?123", cx, textY, ctrlTextPaint)
                }
                EmojiAtlas.CTRL_SPACE -> {
                    if (iconPaint != null) {
                        KeyboardVectorIcons.drawPage1SpaceIcon(canvas, cx, cy, density, minDim * 1.15f, iconPath, iconPaint)
                    } else {
                        val textY = cy - ((ctrlTextPaint.descent() + ctrlTextPaint.ascent()) / 2f)
                        canvas.drawText("␣", cx, textY, ctrlTextPaint)
                    }
                }
                EmojiAtlas.CTRL_DEL -> {
                    if (iconPaint != null) {
                        KeyboardVectorIcons.drawDelIcon(canvas, cx, cy, density, minDim * 1.15f, iconPath, iconPaint)
                    } else {
                        val textY = cy - ((ctrlTextPaint.descent() + ctrlTextPaint.ascent()) / 2f)
                        canvas.drawText("⌫", cx, textY, ctrlTextPaint)
                    }
                }
                EmojiAtlas.CTRL_ENTER -> {
                    if (iconPaint != null && iconFillPaint != null) {
                        KeyboardVectorIcons.drawEnterIcon(canvas, cx, cy, density, imeAction, minDim * 1.1f, iconPath, iconPaint, iconFillPaint)
                    } else {
                        val textY = cy - ((ctrlTextPaint.descent() + ctrlTextPaint.ascent()) / 2f)
                        canvas.drawText("↵", cx, textY, ctrlTextPaint)
                    }
                }
            }
        }
    }
}
