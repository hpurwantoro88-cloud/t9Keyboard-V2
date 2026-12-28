package com.opent9.keyboard.ui

import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper

/**
 * Exposes virtual TalkBack accessibility nodes for T9KeyboardView keys,
 * the T9/ABC pill button, landscape utility panel actions, and Page 4 Emoji Picker
 * (category tabs, visible grid items, and control row buttons).
 */
class KeyboardAccessibilityHelper(
    private val host: View,
    private val keyAtlas: KeyAtlas,
    private val isT9Mode: () -> Boolean,
    private val onKeyClick: (KeyInfo) -> Unit,
    private val onPillClick: () -> Unit,
    private val onPanelKeyClick: (LandscapePanelKey) -> Unit,
    private val getEmojiScrollOffset: () -> Float = { 0f },
    private val onEmojiTabClick: (Int) -> Unit = {},
    private val onEmojiItemClick: (String) -> Unit = {},
    private val onEmojiControlClick: (Int) -> Unit = {}
) : ExploreByTouchHelper(host) {

    override fun getVirtualViewAt(x: Float, y: Float): Int {
        if (keyAtlas.currentPage == KeyboardPage.PAGE_4_EMOJI) {
            val ea = keyAtlas.emojiAtlas
            ea.findCategoryTabAt(x, y)?.let { return EMOJI_TAB_ID_BASE + it }
            ea.findControlIndexAt(x, y)?.let { return EMOJI_CTRL_ID_BASE + it }
            ea.findEmojiIndexAt(x, y, getEmojiScrollOffset())?.let { return EMOJI_GRID_ID_BASE + it }
            return INVALID_ID
        }

        if (keyAtlas.isLandscapePanelActive &&
            keyAtlas.landscapePanelLayout.isVisibleOnPage(keyAtlas.currentPage)
        ) {
            val panelKey = keyAtlas.findLandscapePanelKeyAt(x, y)
            if (panelKey != null) {
                for (i in 0 until keyAtlas.landscapePanelLayout.activeKeyCount) {
                    if (keyAtlas.landscapePanelLayout.getKey(i) === panelKey) {
                        return PANEL_ID_BASE + i
                    }
                }
            }
        }
        if (keyAtlas.currentPage == KeyboardPage.PAGE_0_TEXT && keyAtlas.pillBounds.contains(x, y)) {
            return PILL_VIRTUAL_ID
        }
        val key = keyAtlas.findKeyAt(x, y)
        if (key != null && !key.bounds.isEmpty) {
            return KEY_ID_BASE + key.id
        }
        return INVALID_ID
    }

    internal fun collectVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
        getVisibleVirtualViews(virtualViewIds)
    }

    internal fun populateNodeForTest(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
        onPopulateNodeForVirtualView(virtualViewId, node)
    }

    override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
        if (keyAtlas.currentPage == KeyboardPage.PAGE_4_EMOJI) {
            val ea = keyAtlas.emojiAtlas
            for (i in ea.categories.indices) {
                if (!ea.categoryTabBounds[i].isEmpty) {
                    virtualViewIds.add(EMOJI_TAB_ID_BASE + i)
                }
            }
            val rowHeight = ea.gridRowHeight
            val totalRows = ea.getVisualRowCount(ea.activeCategoryIndex)
            if (rowHeight > 0f && totalRows > 0) {
                val scrollY = getEmojiScrollOffset()
                val startRow = maxOf(0, ((-scrollY) / rowHeight).toInt())
                val endRow = minOf(totalRows - 1, ((-scrollY + ea.visibleGridHeight) / rowHeight).toInt())
                val items = ea.getActiveEmojiList()
                for (r in startRow..endRow) {
                    val rStart = ea.getRowStart(r)
                    val rEnd = ea.getRowEnd(r)
                    for (idx in rStart until rEnd) {
                        if (idx in items.indices) {
                            virtualViewIds.add(EMOJI_GRID_ID_BASE + idx)
                        }
                    }
                }
            }
            for (i in 0 until EmojiAtlas.CTRL_COUNT) {
                if (!ea.controlRowBounds[i].isEmpty) {
                    virtualViewIds.add(EMOJI_CTRL_ID_BASE + i)
                }
            }
            return
        }

        if (keyAtlas.currentPage == KeyboardPage.PAGE_0_TEXT && !keyAtlas.pillBounds.isEmpty) {
            virtualViewIds.add(PILL_VIRTUAL_ID)
        }
        for (key in activeKeysForCurrentPage()) {
            if (!key.bounds.isEmpty) {
                virtualViewIds.add(KEY_ID_BASE + key.id)
            }
        }
        if (keyAtlas.isLandscapePanelActive &&
            keyAtlas.landscapePanelLayout.isVisibleOnPage(keyAtlas.currentPage)
        ) {
            for (i in 0 until keyAtlas.landscapePanelLayout.activeKeyCount) {
                val pKey = keyAtlas.landscapePanelLayout.getKey(i)
                if (!pKey.bounds.isEmpty) {
                    virtualViewIds.add(PANEL_ID_BASE + i)
                }
            }
        }
    }

    override fun onPopulateNodeForVirtualView(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
        val bounds = Rect()
        val ea = keyAtlas.emojiAtlas
        when {
            virtualViewId == PILL_VIRTUAL_ID -> {
                keyAtlas.pillBounds.round(bounds)
                node.contentDescription = if (isT9Mode()) "T9 predictive mode" else "ABC multi-tap mode"
            }
            virtualViewId >= EMOJI_GRID_ID_BASE -> {
                val idx = virtualViewId - EMOJI_GRID_ID_BASE
                val items = ea.getActiveEmojiList()
                if (idx in items.indices && ea.gridRowHeight > 0f) {
                    val row = ea.getPackedRow(idx)
                    val col = ea.getPackedCol(idx)
                    val span = ea.getPackedSpan(idx)
                    val left = ea.currentOffsetX + (col * ea.gridColWidth)
                    val top = (ea.gridTop + (row * ea.gridRowHeight) + getEmojiScrollOffset()).coerceAtLeast(ea.gridTop)
                    val right = left + (span * ea.gridColWidth)
                    val bottom = (ea.gridTop + ((row + 1) * ea.gridRowHeight) + getEmojiScrollOffset()).coerceAtMost(ea.gridBottom)
                    bounds.set(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
                    node.contentDescription = items[idx]
                } else {
                    node.contentDescription = ""
                }
            }
            virtualViewId >= EMOJI_CTRL_ID_BASE -> {
                val idx = virtualViewId - EMOJI_CTRL_ID_BASE
                if (idx in 0 until EmojiAtlas.CTRL_COUNT) {
                    ea.controlRowBounds[idx].round(bounds)
                    node.contentDescription = describeEmojiControl(idx)
                } else {
                    node.contentDescription = ""
                }
            }
            virtualViewId >= EMOJI_TAB_ID_BASE -> {
                val idx = virtualViewId - EMOJI_TAB_ID_BASE
                if (idx in ea.categories.indices) {
                    ea.categoryTabBounds[idx].round(bounds)
                    node.contentDescription = "${ea.categories[idx]} tab"
                    node.isSelected = (idx == ea.activeCategoryIndex)
                } else {
                    node.contentDescription = ""
                }
            }
            virtualViewId >= PANEL_ID_BASE -> {
                val idx = virtualViewId - PANEL_ID_BASE
                val pKey = if (idx in 0 until keyAtlas.landscapePanelLayout.activeKeyCount) {
                    keyAtlas.landscapePanelLayout.getKey(idx)
                } else {
                    null
                }
                if (pKey != null) {
                    pKey.bounds.round(bounds)
                    node.contentDescription = describePanelKey(pKey)
                } else {
                    node.contentDescription = ""
                }
            }
            virtualViewId >= KEY_ID_BASE -> {
                val keyId = virtualViewId - KEY_ID_BASE
                val key = activeKeysForCurrentPage().firstOrNull { it.id == keyId }
                if (key != null) {
                    key.bounds.round(bounds)
                    node.contentDescription = describeKey(key)
                } else {
                    node.contentDescription = ""
                }
            }
        }
        if (bounds.isEmpty) {
            bounds.set(0, 0, 1, 1)
        }
        @Suppress("DEPRECATION")
        node.setBoundsInParent(bounds)
        node.isClickable = true
        node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
    }

    override fun onPerformActionForVirtualView(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
        if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) return false
        val ea = keyAtlas.emojiAtlas
        when {
            virtualViewId == PILL_VIRTUAL_ID -> {
                onPillClick()
                sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
                return true
            }
            virtualViewId >= EMOJI_GRID_ID_BASE -> {
                val idx = virtualViewId - EMOJI_GRID_ID_BASE
                val items = ea.getActiveEmojiList()
                if (idx in items.indices) {
                    onEmojiItemClick(items[idx])
                    sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
                    return true
                }
            }
            virtualViewId >= EMOJI_CTRL_ID_BASE -> {
                val idx = virtualViewId - EMOJI_CTRL_ID_BASE
                if (idx in 0 until EmojiAtlas.CTRL_COUNT) {
                    onEmojiControlClick(idx)
                    sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
                    return true
                }
            }
            virtualViewId >= EMOJI_TAB_ID_BASE -> {
                val idx = virtualViewId - EMOJI_TAB_ID_BASE
                if (idx in ea.categories.indices) {
                    onEmojiTabClick(idx)
                    sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
                    return true
                }
            }
            virtualViewId >= PANEL_ID_BASE -> {
                val idx = virtualViewId - PANEL_ID_BASE
                if (idx in 0 until keyAtlas.landscapePanelLayout.activeKeyCount) {
                    onPanelKeyClick(keyAtlas.landscapePanelLayout.getKey(idx))
                    sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
                    return true
                }
            }
            virtualViewId >= KEY_ID_BASE -> {
                val keyId = virtualViewId - KEY_ID_BASE
                val key = activeKeysForCurrentPage().firstOrNull { it.id == keyId }
                if (key != null) {
                    onKeyClick(key)
                    sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
                    return true
                }
            }
        }
        return false
    }

    private fun activeKeysForCurrentPage(): List<KeyInfo> {
        return when (keyAtlas.currentPage) {
            KeyboardPage.PAGE_0_TEXT -> keyAtlas.keys.toList()
            KeyboardPage.PAGE_1_NUM_SYM -> keyAtlas.page1Keys
            KeyboardPage.PAGE_2_EXT_SYM -> keyAtlas.page2Keys
            KeyboardPage.PAGE_3_EXT_SYM_ALT -> keyAtlas.page3Keys
            KeyboardPage.PAGE_4_EMOJI -> emptyList()
        }
    }

    private fun describeEmojiControl(idx: Int): String = when (idx) {
        EmojiAtlas.CTRL_ABC -> "Letters"
        EmojiAtlas.CTRL_SYMBOLS -> "Symbols"
        EmojiAtlas.CTRL_SPACE -> "Space"
        EmojiAtlas.CTRL_DEL -> "Delete"
        EmojiAtlas.CTRL_ENTER -> "Enter"
        else -> ""
    }

    private fun describePanelKey(pKey: LandscapePanelKey): String = when (pKey.action) {
        LandscapePanelAction.SWAP_SIDE ->
            if (keyAtlas.landscapePanelLayout.dock == LandscapePanelDock.PORTRAIT_MIDDLE) {
                "Switch one-handed mode"
            } else {
                "Swap panel side"
            }
        LandscapePanelAction.HIDE_IME -> "Hide keyboard"
        LandscapePanelAction.COMMIT_TEXT -> when (pKey.label) {
            "," -> "Comma"
            "." -> "Period"
            "?" -> "Question mark"
            "!" -> "Exclamation mark"
            "@" -> "At sign"
            "-" -> "Hyphen"
            "/" -> "Slash"
            "\"" -> "Quotation mark"
            else -> pKey.label
        }
        else -> pKey.action.name.replace('_', ' ').lowercase()
    }

    private fun describeKey(key: KeyInfo): String {
        return when (key.type) {
            KeyType.SPACE_0 -> "Space"
            KeyType.DEL -> "Delete"
            KeyType.ENTER -> "Enter"
            KeyType.SHIFT -> "Shift"
            KeyType.LANG_SWITCH -> "Switch language"
            KeyType.PAGE_SWITCH -> key.primaryLabel.ifBlank { "Mode" }
            else -> {
                if (key.subLabel.isNotBlank()) "${key.primaryLabel} ${key.subLabel}"
                else key.primaryLabel
            }
        }
    }

    companion object {
        const val PILL_VIRTUAL_ID = 1
        const val KEY_ID_BASE = 100
        const val PANEL_ID_BASE = 1000
        const val EMOJI_TAB_ID_BASE = 2000
        const val EMOJI_CTRL_ID_BASE = 2100
        const val EMOJI_GRID_ID_BASE = 3000
    }
}
