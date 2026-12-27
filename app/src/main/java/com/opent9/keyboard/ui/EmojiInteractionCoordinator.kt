package com.opent9.keyboard.ui

/**
 * Coordinates emoji tab, swipe, and control interactions for T9KeyboardView.
 */
object EmojiInteractionCoordinator {

    fun onCategoryTap(
        categoryIndex: Int,
        emojiAtlas: EmojiAtlas,
        restoreTabScroll: (Int) -> Unit,
        invalidate: () -> Unit,
        onTabChanged: ((Int) -> Unit)? = null
    ) {
        val maxTab = emojiAtlas.categories.size - 1
        val safeIndex = categoryIndex.coerceIn(0, maxTab)
        if (safeIndex != emojiAtlas.activeCategoryIndex) {
            emojiAtlas.activeCategoryIndex = safeIndex
            restoreTabScroll(safeIndex)
            onTabChanged?.invoke(safeIndex)
        }
        invalidate()
    }

    fun onControlTap(
        controlIndex: Int,
        keyAtlas: KeyAtlas,
        invalidate: () -> Unit,
        onEmojiControlAction: ((Int) -> Unit)?
    ) {
        when (controlIndex) {
            EmojiAtlas.CTRL_ABC -> {
                keyAtlas.updatePageLayout(KeyboardPage.PAGE_0_TEXT)
                invalidate()
                onEmojiControlAction?.invoke(EmojiAtlas.CTRL_ABC)
            }
            EmojiAtlas.CTRL_SYMBOLS -> {
                keyAtlas.updatePageLayout(KeyboardPage.PAGE_2_EXT_SYM)
                invalidate()
                onEmojiControlAction?.invoke(EmojiAtlas.CTRL_SYMBOLS)
            }
            EmojiAtlas.CTRL_SPACE,
            EmojiAtlas.CTRL_DEL,
            EmojiAtlas.CTRL_ENTER -> {
                onEmojiControlAction?.invoke(controlIndex)
            }
        }
    }

    fun onPageSwipe(
        direction: FlickDirection,
        emojiAtlas: EmojiAtlas,
        restoreTabScroll: (Int) -> Unit,
        invalidate: () -> Unit,
        onTabChanged: ((Int) -> Unit)? = null
    ) {
        val maxTab = emojiAtlas.categories.size - 1
        when (direction) {
            FlickDirection.LEFT -> {
                val next = (emojiAtlas.activeCategoryIndex + 1).coerceAtMost(maxTab)
                if (next != emojiAtlas.activeCategoryIndex) {
                    emojiAtlas.activeCategoryIndex = next
                    restoreTabScroll(next)
                    onTabChanged?.invoke(next)
                    invalidate()
                }
            }
            FlickDirection.RIGHT -> {
                val prev = (emojiAtlas.activeCategoryIndex - 1).coerceAtLeast(0)
                if (prev != emojiAtlas.activeCategoryIndex) {
                    emojiAtlas.activeCategoryIndex = prev
                    restoreTabScroll(prev)
                    onTabChanged?.invoke(prev)
                    invalidate()
                }
            }
            else -> {}
        }
    }
}
