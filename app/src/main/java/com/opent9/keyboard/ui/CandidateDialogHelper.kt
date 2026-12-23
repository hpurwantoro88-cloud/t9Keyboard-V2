package com.opent9.keyboard.ui

import android.app.AlertDialog
import android.content.Context
import android.os.IBinder
import android.view.WindowManager
import com.opent9.keyboard.R

/**
 * Helper to display input-method overlay dialogs attached to the keyboard window token.
 */
object CandidateDialogHelper {

    fun showRemoveCandidateDialog(
        context: Context,
        windowToken: IBinder?,
        word: String,
        onConfirmRemove: (String) -> Unit
    ) {
        try {
            val builder = AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.remove_suggestion_title)
                .setMessage(context.getString(R.string.remove_suggestion_message, word))
                .setPositiveButton(R.string.btn_remove) { _, _ ->
                    onConfirmRemove(word)
                }
                .setNegativeButton(R.string.dialog_cancel, null)

            val dialog = builder.create()
            dialog.window?.let { window ->
                if (windowToken != null) {
                    val lp = window.attributes
                    lp.token = windowToken
                    lp.type = WindowManager.LayoutParams.TYPE_INPUT_METHOD_DIALOG
                    window.attributes = lp
                    window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
                }
            }
            dialog.show()
        } catch (_: Exception) {
            // Fallback for non-attached or headless test environments
            onConfirmRemove(word)
        }
    }
}
