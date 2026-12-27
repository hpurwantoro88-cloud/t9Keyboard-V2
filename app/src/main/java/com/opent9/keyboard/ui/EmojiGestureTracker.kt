package com.opent9.keyboard.ui

import android.content.Context
import android.os.Handler
import android.view.MotionEvent
import android.view.VelocityTracker
import android.widget.OverScroller
import kotlin.math.abs

/**
 * Tracks touch gestures on Page 4 (Emoji Page): tab selection, grid vertical scrolling
 * with OverScroller fling momentum and per-tab scroll persistence, control buttons
 * (ABC, ?123, Space, Del repeat/flick, Enter), and horizontal tab swipe navigation.
 */
class EmojiGestureTracker(
    private val listener: TouchGestureListener,
    private val handler: Handler
) {
    var isEmojiPageTouch = false
        private set
    var emojiScrollOffset = 0f
        private set
    private var emojiStartScrollY = 0f
    var isEmojiScrolling = false
        private set
    var activeEmojiTabIndex: Int? = null
        private set
    var activeEmojiGridIndex: Int? = null
        private set
    var activeEmojiControlIndex: Int? = null
        private set
    var isIncognitoMode: Boolean = false

    private val tabScrollOffsets = FloatArray(16)
    private var currentScrollTab = EmojiAtlas.DEFAULT_ACTIVE_TAB
    private var scroller: OverScroller? = null
    private var velocityTracker: VelocityTracker? = null

    private var touchDownControlIndex: Int? = null
    private var touchDownTime: Long = 0L
    private var repeatDeleteFired = false
    private val repeatDeleteHandler = RepeatDeleteHandler(listener, handler)

    private val emojiRepeatTickRunnable = object : Runnable {
        override fun run() {
            if (isEmojiPageTouch && activeEmojiControlIndex == EmojiAtlas.CTRL_DEL) {
                repeatDeleteHandler.onRepeatTick(touchDownTime, this)
            }
        }
    }

    private val emojiLongPressDelRunnable = Runnable {
        if (isEmojiPageTouch && activeEmojiControlIndex == EmojiAtlas.CTRL_DEL) {
            repeatDeleteFired = true
            repeatDeleteHandler.onLongPressDel(emojiRepeatTickRunnable)
        }
    }

    fun attachContext(context: Context) {
        if (scroller == null) {
            scroller = OverScroller(context)
        }
    }

    fun onDown(
        x: Float,
        y: Float,
        emojiAtlas: EmojiAtlas,
        longPressTimeoutMs: Long,
        downTimeMs: Long = System.currentTimeMillis(),
        event: MotionEvent? = null
    ) {
        scroller?.forceFinished(true)
        velocityTracker?.recycle()
        velocityTracker = if (event != null) {
            VelocityTracker.obtain().apply { addMovement(event) }
        } else null

        currentScrollTab = emojiAtlas.activeCategoryIndex.coerceIn(0, tabScrollOffsets.lastIndex)
        isEmojiPageTouch = true
        isEmojiScrolling = false
        repeatDeleteFired = false
        touchDownTime = downTimeMs
        emojiStartScrollY = emojiScrollOffset
        val tabIdx = emojiAtlas.findCategoryTabAt(x, y)
        val gridIdx = emojiAtlas.findEmojiIndexAt(x, y, emojiScrollOffset)
        val ctrlIdx = emojiAtlas.findControlIndexAt(x, y)
        touchDownControlIndex = ctrlIdx
        activeEmojiTabIndex = tabIdx
        activeEmojiGridIndex = gridIdx
        activeEmojiControlIndex = ctrlIdx
        listener.onEmojiTouchStateChanged(tabIdx, gridIdx, ctrlIdx)

        if (ctrlIdx == EmojiAtlas.CTRL_DEL) { // DEL button on emoji page
            repeatDeleteHandler.cancel(emojiLongPressDelRunnable, emojiRepeatTickRunnable)
            handler.postDelayed(emojiLongPressDelRunnable, longPressTimeoutMs)
        }
    }

    fun onMove(
        touchDownY: Float,
        dx: Float,
        dy: Float,
        distSq: Float,
        touchSlopPx: Float,
        flickDistanceMinPx: Float,
        emojiAtlas: EmojiAtlas,
        flickTriggered: Boolean,
        onFlickTriggered: (Boolean) -> Unit,
        event: MotionEvent? = null
    ) {
        if (!isEmojiPageTouch) return
        if (event != null) {
            velocityTracker?.addMovement(event)
        }
        val absDx = abs(dx)
        val absDy = abs(dy)

        if (distSq >= touchSlopPx * touchSlopPx) {
            repeatDeleteHandler.cancel(emojiLongPressDelRunnable, emojiRepeatTickRunnable)
            activeEmojiTabIndex = null
            activeEmojiGridIndex = null
            activeEmojiControlIndex = null
            listener.onEmojiTouchStateChanged(null, null, null)

            if (touchDownControlIndex == EmojiAtlas.CTRL_DEL) {
                if (!repeatDeleteFired && !flickTriggered && distSq >= flickDistanceMinPx * flickDistanceMinPx) {
                    val direction = FlickDisambiguator.disambiguateFlick(dx, dy)
                    if (direction != FlickDirection.RIGHT) {
                        onFlickTriggered(true)
                        listener.onEmojiDelFlick(direction)
                    }
                }
                return
            }

            val inGridArea = touchDownY >= emojiAtlas.gridTop && touchDownY < emojiAtlas.gridBottom
            if (inGridArea && (isEmojiScrolling || absDy >= absDx * 0.65f)) {
                isEmojiScrolling = true
                val maxScroll = emojiAtlas.computeMaxScroll(emojiAtlas.activeCategoryIndex)
                val newOffset = (emojiStartScrollY + dy).coerceIn(maxScroll, 0f)
                emojiScrollOffset = newOffset
                tabScrollOffsets[emojiAtlas.activeCategoryIndex.coerceIn(0, tabScrollOffsets.lastIndex)] = newOffset
                listener.onStripScroll(newOffset)
            } else if (!isEmojiScrolling && !flickTriggered && absDx >= flickDistanceMinPx * 1.4f && absDx > absDy * 1.6f) {
                onFlickTriggered(true)
                val direction = if (dx < 0) FlickDirection.LEFT else FlickDirection.RIGHT
                listener.onEmojiPageSwipe(direction)
            }
        }
    }

    fun onUp(
        dx: Float,
        dy: Float,
        distSq: Float,
        touchSlopPx: Float,
        flickDistanceMinPx: Float,
        flickTriggered: Boolean,
        emojiAtlas: EmojiAtlas,
        event: MotionEvent? = null
    ) {
        if (!isEmojiPageTouch) return
        if (event != null) {
            velocityTracker?.addMovement(event)
        }
        repeatDeleteHandler.cancel(emojiLongPressDelRunnable, emojiRepeatTickRunnable)
        val tabIdx = activeEmojiTabIndex
        val gridIdx = activeEmojiGridIndex
        val ctrlIdx = activeEmojiControlIndex
        val downCtrlIdx = touchDownControlIndex
        val wasScrolling = isEmojiScrolling
        val vt = velocityTracker
        velocityTracker = null

        isEmojiPageTouch = false
        isEmojiScrolling = false
        touchDownControlIndex = null
        activeEmojiTabIndex = null
        activeEmojiGridIndex = null
        activeEmojiControlIndex = null
        listener.onEmojiTouchStateChanged(null, null, null)

        if (wasScrolling && vt != null) {
            vt.computeCurrentVelocity(1000)
            val velY = vt.yVelocity
            val maxScroll = emojiAtlas.computeMaxScroll(emojiAtlas.activeCategoryIndex)
            if (maxScroll < 0f && abs(velY) > 180f) {
                scroller?.fling(
                    0, emojiScrollOffset.toInt(),
                    0, velY.toInt(),
                    0, 0,
                    maxScroll.toInt(), 0
                )
                listener.onStripScroll(emojiScrollOffset)
            }
        } else if (!wasScrolling && !flickTriggered && !repeatDeleteFired) {
            if (distSq < touchSlopPx * touchSlopPx) {
                if (tabIdx != null) {
                    listener.onEmojiCategoryTap(tabIdx)
                } else if (gridIdx != null) {
                    val activeEmojis = emojiAtlas.getActiveEmojiList()
                    if (gridIdx in activeEmojis.indices) {
                        val emojiStr = activeEmojis[gridIdx]
                        if (!isIncognitoMode) {
                            emojiAtlas.recordRecentEmoji(emojiStr)
                        }
                        listener.onEmojiTap(emojiStr)
                    }
                } else if (ctrlIdx != null) {
                    listener.onEmojiControlTap(ctrlIdx)
                }
            } else if (downCtrlIdx == EmojiAtlas.CTRL_DEL && distSq >= flickDistanceMinPx * flickDistanceMinPx) {
                val direction = FlickDisambiguator.disambiguateFlick(dx, dy)
                if (direction != FlickDirection.RIGHT) {
                    listener.onEmojiDelFlick(direction)
                } else {
                    listener.onEmojiControlTap(EmojiAtlas.CTRL_DEL)
                }
            } else if (distSq >= flickDistanceMinPx * 1.4f * (flickDistanceMinPx * 1.4f) && abs(dx) > abs(dy) * 1.6f) {
                val direction = if (dx < 0) FlickDirection.LEFT else FlickDirection.RIGHT
                listener.onEmojiPageSwipe(direction)
            }
        }
        vt?.recycle()
        repeatDeleteFired = false
    }

    /**
     * Advances OverScroller fling animation; returns true while scrolling continues.
     */
    fun computeScrollStep(emojiAtlas: EmojiAtlas): Boolean {
        val activeScroller = scroller ?: return false
        if (!activeScroller.computeScrollOffset()) return false
        val maxScroll = emojiAtlas.computeMaxScroll(emojiAtlas.activeCategoryIndex)
        val clamped = activeScroller.currY.toFloat().coerceIn(maxScroll, 0f)
        emojiScrollOffset = clamped
        tabScrollOffsets[emojiAtlas.activeCategoryIndex.coerceIn(0, tabScrollOffsets.lastIndex)] = clamped
        return true
    }

    fun restoreTabScroll(tabIndex: Int, emojiAtlas: EmojiAtlas) {
        scroller?.forceFinished(true)
        val safeCurrent = currentScrollTab.coerceIn(0, tabScrollOffsets.lastIndex)
        tabScrollOffsets[safeCurrent] = emojiScrollOffset
        val safeNext = tabIndex.coerceIn(0, tabScrollOffsets.lastIndex)
        currentScrollTab = safeNext
        val maxScroll = emojiAtlas.computeMaxScroll(safeNext)
        emojiScrollOffset = tabScrollOffsets[safeNext].coerceIn(maxScroll, 0f)
        isEmojiScrolling = false
    }

    fun resetEmojiScroll() {
        scroller?.forceFinished(true)
        emojiScrollOffset = 0f
        isEmojiScrolling = false
        tabScrollOffsets.fill(0f)
    }

    fun cancel() {
        repeatDeleteHandler.cancel(emojiLongPressDelRunnable, emojiRepeatTickRunnable)
        scroller?.forceFinished(true)
        velocityTracker?.recycle()
        velocityTracker = null
        isEmojiPageTouch = false
        isEmojiScrolling = false
        touchDownControlIndex = null
        activeEmojiTabIndex = null
        activeEmojiGridIndex = null
        activeEmojiControlIndex = null
        repeatDeleteFired = false
    }
}
