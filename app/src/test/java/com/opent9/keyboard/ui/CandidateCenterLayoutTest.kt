package com.opent9.keyboard.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CandidateCenterLayoutTest {

    private fun makePaint(bold: Boolean = false): Paint =
        KeyboardPaintFactory.createTextPaint(34f, Paint.Align.CENTER, isBold = false, color = Color.WHITE).apply {
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    @Test
    fun testEmptyAndSingleCandidateCenterLayout() {
        val left = FloatArray(16)
        val width = FloatArray(16)
        val right = FloatArray(16)
        val order = IntArray(16)
        val bounds = CandidateMeasurementHelper.ScrollBounds()
        val textPaint = makePaint(false)
        val boldPaint = makePaint(true)

        CandidateMeasurementHelper.recomputeCandidateLayout(
            emptyList(), textPaint, boldPaint, 120f, 880f, 2f,
            left, width, right, order, isIdlePrediction = false, outBounds = bounds
        ) { it }
        assertEquals(0f, bounds.minScroll, 0.01f)
        assertEquals(0f, bounds.maxScroll, 0.01f)
        assertEquals(0f, bounds.initialScroll, 0.01f)

        CandidateMeasurementHelper.recomputeCandidateLayout(
            listOf("halo"), textPaint, boldPaint, 120f, 880f, 2f,
            left, width, right, order, isIdlePrediction = false, outBounds = bounds
        ) { it }
        assertEquals(0, order[0])
        val vpCenter = 120f + 440f
        assertEquals(vpCenter, (left[0] + right[0]) / 2f, 0.01f)
    }

    @Test
    fun testAlternatingVisualOrderAndLogicalBounds() {
        val left = FloatArray(16)
        val width = FloatArray(16)
        val right = FloatArray(16)
        val order = IntArray(16)
        val textW = FloatArray(16)
        val bounds = CandidateMeasurementHelper.ScrollBounds()
        val textPaint = makePaint(false)
        val boldPaint = makePaint(true)
        val vpLeft = 100f
        val vpWidth = 600f
        val vpCenter = vpLeft + vpWidth / 2f

        CandidateMeasurementHelper.recomputeCandidateLayout(
            listOf("satu", "dua"), textPaint, boldPaint, vpLeft, vpWidth, 2f,
            left, width, right, order, isIdlePrediction = false, outBounds = bounds,
            anchorCenterX = vpCenter, candidateTextWidth = textW
        ) { it }
        assertEquals(listOf(1, 0), order.take(2))
        assertEquals(vpCenter, (left[0] + right[0]) / 2f, 0.01f)
        assertEquals(left[0], right[1], 0.01f)

        val five = listOf("nol", "satu", "dua", "tiga", "empat")
        CandidateMeasurementHelper.recomputeCandidateLayout(
            five, textPaint, boldPaint, vpLeft, vpWidth, 2f,
            left, width, right, order, isIdlePrediction = false, outBounds = bounds,
            anchorCenterX = vpCenter, candidateTextWidth = textW
        ) { it }
        assertEquals(listOf(3, 1, 0, 2, 4), order.take(5))
        assertEquals(vpCenter, (left[0] + right[0]) / 2f, 0.01f)
        assertEquals(left[0], right[1], 0.01f)
        assertEquals(left[1], right[3], 0.01f)
        assertEquals(right[0], left[2], 0.01f)
        assertEquals(right[2], left[4], 0.01f)

        val many = (0 until 10).map { "kandidat$it" }
        CandidateMeasurementHelper.recomputeCandidateLayout(
            many, textPaint, boldPaint, vpLeft, vpWidth, 2f,
            left, width, right, order, isIdlePrediction = false, outBounds = bounds,
            anchorCenterX = vpCenter, candidateTextWidth = textW
        ) { it }
        assertEquals(listOf(9, 7, 5, 3, 1, 0, 2, 4, 6, 8), order.take(10))
        assertEquals(vpCenter, (left[0] + right[0]) / 2f, 0.01f)
        assertTrue("Overflowing left candidates must allow positive right scroll", bounds.maxScroll > 0f)
        assertTrue("Overflowing right candidates must allow negative left scroll", bounds.minScroll < 0f)
        assertTrue("Measured text width must be populated", textW[0] > 0f)
    }

    @Test
    fun testAnchorCenterAlignsToKeyboardCenterAndClampsWidePrimary() {
        val left = FloatArray(16)
        val width = FloatArray(16)
        val right = FloatArray(16)
        val order = IntArray(16)
        val bounds = CandidateMeasurementHelper.ScrollBounds()
        val textPaint = makePaint(false)
        val boldPaint = makePaint(true)

        // Viewport starts at 96px (pill width), total keyboard width 800px -> physical center = 400px
        val vpLeft = 96f
        val vpWidth = 704f
        val keyboardCenter = 400f
        CandidateMeasurementHelper.recomputeCandidateLayout(
            listOf("lagi", "gak", "udah", "sudah", "bisa"),
            textPaint, boldPaint, vpLeft, vpWidth, 2f,
            left, width, right, order, isIdlePrediction = false, outBounds = bounds,
            anchorCenterX = keyboardCenter
        ) { it }
        assertEquals(keyboardCenter, (left[0] + right[0]) / 2f, 0.01f)

        // Very wide #0 must clamp so its left edge never clips behind the T9 pill
        CandidateMeasurementHelper.recomputeCandidateLayout(
            listOf("mempertimbangkannya"),
            textPaint, boldPaint, 96f, 500f, 2f,
            left, width, right, order, isIdlePrediction = false, outBounds = bounds,
            anchorCenterX = 120f
        ) { it }
        assertTrue("Wide primary must not overlap left pill", left[0] >= 96f - 0.01f)
    }

    @Test
    fun testIdlePredictionsAreLeftAlignedSequential() {
        val left = FloatArray(16)
        val width = FloatArray(16)
        val right = FloatArray(16)
        val order = IntArray(16)
        val bounds = CandidateMeasurementHelper.ScrollBounds()
        val textPaint = makePaint(false)
        val boldPaint = makePaint(true)
        val vpLeft = 98f
        val vpWidth = 400f

        val idle = listOf("lagi", "gak", "udah", "sudah", "bisa", "aja")
        CandidateMeasurementHelper.recomputeCandidateLayout(
            idle, textPaint, boldPaint, vpLeft, vpWidth, 2f,
            left, width, right, order, isIdlePrediction = true, outBounds = bounds
        ) { it }
        assertEquals(listOf(0, 1, 2, 3, 4, 5), order.take(6))
        assertEquals(vpLeft, left[0], 0.01f)
        assertEquals(right[0], left[1], 0.01f)
        assertEquals(right[1], left[2], 0.01f)
        assertEquals(0f, bounds.maxScroll, 0.01f)
        assertEquals(0f, bounds.initialScroll, 0.01f)
        assertTrue("Overflowing idle list must allow negative left scroll", bounds.minScroll < 0f)
    }

    @Test
    fun testHitTestRejectsGhostTapOnClippedBlankPadding() {
        val left = floatArrayOf(100f, 220f)
        val right = floatArrayOf(220f, 340f)
        val textW = floatArrayOf(60f, 50f) // item 1 text spans [255, 305]
        val vpLeft = 100f
        val vpRight = 250f // Only 30px of item 1's blank left padding enters viewport; text starts at 255

        assertEquals(
            "Visible item 0 must hit cleanly",
            0,
            CandidateMeasurementHelper.hitTestCandidate(150f, 0f, 2, vpLeft, vpRight, left, right, textW, 2f)
        )
        assertEquals(
            "Blank clipped padding of item 1 must not ghost-tap",
            null,
            CandidateMeasurementHelper.hitTestCandidate(235f, 0f, 2, vpLeft, vpRight, left, right, textW, 2f)
        )
        // Once scrolled left by 30px, item 1 text shifts to [225, 275] (25px visible inside viewport)
        assertEquals(
            "Visible clipped text of item 1 must allow tap",
            1,
            CandidateMeasurementHelper.hitTestCandidate(235f, -30f, 2, vpLeft, vpRight, left, right, textW, 2f)
        )
    }

    @Test
    fun testRendererSuppressesStrayDividerForInvisibleRightNeighbor() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = T9KeyboardView(context)
        view.layout(0, 0, 800, 520)
        val dividerPaint = KeyboardPaintFactory.createStrokePaint(2f, Color.GRAY)
        val renderer = SuggestionStripRenderer(
            stripBackgroundPaint = KeyboardPaintFactory.createFillPaint(Color.BLACK),
            pillPaint = KeyboardPaintFactory.createFillPaint(Color.DKGRAY),
            pillTextPaint = makePaint(true),
            candidateTextPaint = makePaint(false),
            candidatePrefixPaint = makePaint(true),
            dividerPaint = dividerPaint,
            keyBackgroundPaint = KeyboardPaintFactory.createFillPaint(Color.BLACK),
            keyBorderPaint = KeyboardPaintFactory.createStrokePaint(1f, Color.GRAY),
            subTextPaint = makePaint(false),
            candidateUnderlinePaint = KeyboardPaintFactory.createStrokePaint(4f, Color.CYAN, roundCap = true)
        )
        val vpLeft = view.keyAtlas.candidateViewportBounds.left
        val vpRight = view.keyAtlas.candidateViewportBounds.right
        // Item 0 completely visible; item 1 starts 20px inside vpRight but centered text is strictly past vpRight
        val left = floatArrayOf(vpLeft, vpRight - 20f)
        val right = floatArrayOf(vpRight - 20f, vpRight + 100f)
        val textW = floatArrayOf(60f, 40f) // item 1 center = vpRight + 40 -> text [vpRight+20, vpRight+60]
        val order = intArrayOf(0, 1)

        val canvas = mockk<Canvas>(relaxed = true)
        renderer.drawSuggestionStrip(
            canvas, view.keyAtlas, 0f, true, listOf("sudah", "bisa"),
            left, right, 2f, isIdlePrediction = true,
            candidateVisualOrder = order, candidateTextWidth = textW
        ) { it }
        // Only the fixed divider between T9 pill and viewport should be drawn (1 call total)
        verify(exactly = 1) { canvas.drawLine(any(), any(), any(), any(), dividerPaint) }
    }

    @Test
    fun testLongLeftCandidateProducesPositiveMaxScrollAndBidirectionalClamp() {
        val left = FloatArray(16)
        val width = FloatArray(16)
        val right = FloatArray(16)
        val order = IntArray(16)
        val bounds = CandidateMeasurementHelper.ScrollBounds()
        val textPaint = makePaint(false)
        val boldPaint = makePaint(true)

        val cands = listOf("ok", "mempertimbangkannyasangatpanjangsekali", "ya")
        CandidateMeasurementHelper.recomputeCandidateLayout(
            cands, textPaint, boldPaint, 100f, 300f, 2f,
            left, width, right, order, isIdlePrediction = false, outBounds = bounds
        ) { it }
        assertTrue("Long #1 at left must produce positive maxScroll", bounds.maxScroll > 0f)

        val listener = mockk<TouchGestureListener>(relaxed = true)
        val tracker = CandidateStripGestureTracker(listener, Handler(Looper.getMainLooper()))
        val atlas = KeyAtlas().apply { computeGeometry(400f, 600f, 2f) }
        tracker.minStripScroll = -120f
        tracker.maxStripScroll = 80f
        tracker.resetScroll(0f)
        tracker.onDown(atlas.candidateViewportBounds.centerX(), atlas, 350L) { 0 }
        tracker.onMove(dx = 200f, distSq = 40000f, touchSlopPx = 10f)
        assertEquals(80f, tracker.stripScrollOffset, 0.01f)
        tracker.onMove(dx = -500f, distSq = 250000f, touchSlopPx = 10f)
        assertEquals(-120f, tracker.stripScrollOffset, 0.01f)
    }

    @Test
    fun testSuggestionStripRendererDrawsUnderlineOnlyForActivePrimary() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = T9KeyboardView(context)
        view.layout(0, 0, 1080, 780)
        val underlinePaint = KeyboardPaintFactory.createStrokePaint(4f, Color.CYAN, roundCap = true)
        val renderer = SuggestionStripRenderer(
            stripBackgroundPaint = KeyboardPaintFactory.createFillPaint(Color.BLACK),
            pillPaint = KeyboardPaintFactory.createFillPaint(Color.DKGRAY),
            pillTextPaint = makePaint(true),
            candidateTextPaint = makePaint(false),
            candidatePrefixPaint = makePaint(true),
            dividerPaint = KeyboardPaintFactory.createStrokePaint(2f, Color.GRAY),
            keyBackgroundPaint = KeyboardPaintFactory.createFillPaint(Color.BLACK),
            keyBorderPaint = KeyboardPaintFactory.createStrokePaint(1f, Color.GRAY),
            subTextPaint = makePaint(false),
            candidateUnderlinePaint = underlinePaint
        )
        val left = floatArrayOf(300f, 150f, 500f)
        val right = floatArrayOf(480f, 300f, 660f)
        val order = intArrayOf(1, 0, 2)

        val activeCanvas = mockk<Canvas>(relaxed = true)
        renderer.drawSuggestionStrip(
            activeCanvas, view.keyAtlas, 0f, true, listOf("halo", "kami", "bisa"),
            left, right, 2f, isIdlePrediction = false, candidateVisualOrder = order
        ) { it }
        verify(exactly = 1) { activeCanvas.drawLine(any(), any(), any(), any(), underlinePaint) }

        val idleCanvas = mockk<Canvas>(relaxed = true)
        renderer.drawSuggestionStrip(
            idleCanvas, view.keyAtlas, 0f, true, listOf("halo", "kami", "bisa"),
            left, right, 2f, isIdlePrediction = true, candidateVisualOrder = order
        ) { it }
        verify(exactly = 0) { idleCanvas.drawLine(any(), any(), any(), any(), underlinePaint) }
    }

    @Test
    fun testScrollOffsetClampedOnResizeAndShiftChange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = T9KeyboardView(context)
        view.layout(0, 0, 1080, 780)
        val many = (0 until 12).map { "panjangsekali$it" }
        view.updateCandidates(many, isIdlePrediction = false)

        val trackerField = T9KeyboardView::class.java.getDeclaredField("gestureTracker").apply { isAccessible = true }
        val tracker = trackerField.get(view) as TouchGestureTracker
        // Simulate user having scrolled far left in portrait
        tracker.resetScroll(-9999f)
        // Trigger resize to landscape width (wider viewport -> tighter minStripScroll)
        view.layout(0, 0, 1920, 480)
        assertTrue(
            "stripScrollOffset must be clamped within [minStripScroll, maxStripScroll]",
            tracker.stripScrollOffset in tracker.minStripScroll..tracker.maxStripScroll
        )

        tracker.resetScroll(9999f)
        view.setShiftState(2)
        assertTrue(
            "stripScrollOffset must be clamped after shift state change",
            tracker.stripScrollOffset in tracker.minStripScroll..tracker.maxStripScroll
        )
    }

    @Test
    fun testUnderlineYKeepsSafeBottomMarginOnCompactStrip() {
        val density = 2f
        val stripBottom = 60f // 30dp compact strip at 2x density
        val descent = 10f
        val baseline = 48f
        val underlineY = SuggestionStripRenderer.computeUnderlineY(baseline, descent, stripBottom, density)
        assertTrue("Underline must sit below baseline", underlineY > baseline)
        assertTrue("Underline must stay inside safe bottom margin", underlineY <= stripBottom - 1.5f * density)
    }
}
