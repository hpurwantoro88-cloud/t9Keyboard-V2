package com.opent9.keyboard

import android.view.inputmethod.InputConnection
import com.opent9.keyboard.ui.EmojiAtlas
import com.opent9.keyboard.ui.KeyboardPage

/**
 * Handles emoji page actions: insertion, navigation (ABC / ?123), space, backspace, and enter.
 */
object EmojiActionDispatcher {

    fun handleEmojiSelected(
        emoji: String,
        ic: InputConnection?,
        hasActiveComposing: Boolean,
        onCommitActiveCandidate: (Boolean) -> Unit,
        onResetLastSpaceTime: () -> Unit = {},
        onUpdateAutoCaps: () -> Unit = {}
    ) {
        if (ic != null) {
            if (hasActiveComposing) {
                onCommitActiveCandidate(false)
            }
            ic.commitText(emoji, 1)
            onResetLastSpaceTime()
            onUpdateAutoCaps()
        }
    }

    fun handleEmojiControl(
        controlIndex: Int,
        ic: InputConnection?,
        hasActiveComposing: Boolean,
        onSwitchToPage: (KeyboardPage) -> Unit,
        onCommitActiveCandidate: (Boolean) -> Unit,
        onDeleteTap: (InputConnection) -> Unit,
        onSpaceTap: (InputConnection) -> Unit = { inputConn ->
            if (hasActiveComposing) {
                onCommitActiveCandidate(true)
            } else {
                inputConn.commitText(" ", 1)
            }
        },
        onEnterTap: (InputConnection) -> Unit = { inputConn ->
            if (hasActiveComposing) {
                onCommitActiveCandidate(false)
            }
            inputConn.commitText("\n", 1)
        }
    ) {
        when (controlIndex) {
            EmojiAtlas.CTRL_ABC -> {
                onSwitchToPage(KeyboardPage.PAGE_0_TEXT)
            }
            EmojiAtlas.CTRL_SYMBOLS -> {
                onSwitchToPage(KeyboardPage.PAGE_2_EXT_SYM)
            }
            EmojiAtlas.CTRL_SPACE -> {
                if (ic != null) {
                    onSpaceTap(ic)
                }
            }
            EmojiAtlas.CTRL_DEL -> {
                if (ic != null) {
                    onDeleteTap(ic)
                }
            }
            EmojiAtlas.CTRL_ENTER -> {
                if (ic != null) {
                    onEnterTap(ic)
                }
            }
        }
    }
}
