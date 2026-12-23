package com.opent9.keyboard.ui

import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper

/**
 * Exposes virtual TalkBack accessibility nodes for T9KeyboardView keys,
 * the T9/ABC pill button, and landscape utility panel actions.
 */
class KeyboardAccessibilityHelper(
    private val host: View,
    private val keyAtlas: KeyAtlas,
    private val isT9Mode: () -> Boolean,
    private val onKeyClick: (KeyInfo) -> Unit,
    private val onPillClick: () -> Unit,
    private val onPanelKeyClick: (LandscapePanelKey) -> Unit
) : ExploreByTouchHelper(host) {

    override fun getVirtualViewAt(x: Float, y: Float): Int {
        if (keyAtlas.isLandscapePanelActive &&
            (keyAtlas.currentPage == KeyboardPage.PAGE_0_TEXT ||
                keyAtlas.currentPage == KeyboardPage.PAGE_1_NUM_SYM)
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

    override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
        if (keyAtlas.currentPage == KeyboardPage.PAGE_0_TEXT && !keyAtlas.pillBounds.isEmpty) {
            virtualViewIds.add(PILL_VIRTUAL_ID)
        }
        for (key in activeKeysForCurrentPage()) {
            if (!key.bounds.isEmpty) {
                virtualViewIds.add(KEY_ID_BASE + key.id)
            }
        }
        if (keyAtlas.isLandscapePanelActive &&
            (keyAtlas.currentPage == KeyboardPage.PAGE_0_TEXT ||
                keyAtlas.currentPage == KeyboardPage.PAGE_1_NUM_SYM)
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
        when {
            virtualViewId == PILL_VIRTUAL_ID -> {
                keyAtlas.pillBounds.round(bounds)
                node.contentDescription = if (isT9Mode()) "T9 predictive mode" else "ABC multi-tap mode"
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
                    node.contentDescription = pKey.action.name.replace('_', ' ').lowercase()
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
        when {
            virtualViewId == PILL_VIRTUAL_ID -> {
                onPillClick()
                sendEventForVirtualView(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
                return true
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
    }
}
