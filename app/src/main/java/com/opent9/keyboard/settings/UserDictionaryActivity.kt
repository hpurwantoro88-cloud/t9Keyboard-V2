package com.opent9.keyboard.settings

import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.opent9.keyboard.R
import com.opent9.keyboard.jni.NativeEngineBridge
import com.opent9.keyboard.prediction.LearnedWordsRepository

/**
 * Simple offline editor for viewing, searching, adding, and deleting words
 * stored in the native DynamicStore user dictionary.
 */
class UserDictionaryActivity : AppCompatActivity() {

    private lateinit var learnedWordsRepository: LearnedWordsRepository
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var emptyView: TextView
    private var allEntries: List<NativeEngineBridge.UserDictionaryEntry> = emptyList()
    private var currentFilter: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.user_dict_title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        learnedWordsRepository = LearnedWordsRepository(this)

        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(pad, pad, pad, pad)
        }

        val searchInput = EditText(this).apply {
            hint = getString(R.string.user_dict_search_hint)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    currentFilter = s?.toString()?.trim()?.lowercase().orEmpty()
                    refreshFilteredList()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }

        emptyView = TextView(this).apply {
            text = getString(R.string.user_dict_empty)
            setPadding(pad, pad * 2, pad, pad)
        }

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        val listView = ListView(this).apply {
            this.adapter = this@UserDictionaryActivity.adapter
            this.emptyView = this@UserDictionaryActivity.emptyView
            setOnItemClickListener { _, _, position, _ ->
                val word = this@UserDictionaryActivity.adapter.getItem(position) ?: return@setOnItemClickListener
                confirmDeleteWord(word)
            }
        }

        root.addView(
            searchInput,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        root.addView(
            listView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        root.addView(
            emptyView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        setContentView(root)
        reloadEntries()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, MENU_ADD_WORD, 0, R.string.user_dict_add)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        menu.add(0, MENU_RESET_ALL, 1, R.string.btn_reset)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            MENU_ADD_WORD -> {
                showAddWordDialog()
                true
            }
            MENU_RESET_ALL -> {
                confirmResetAll()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun reloadEntries() {
        allEntries = NativeEngineBridge.getUserDictionaryWords()
        refreshFilteredList()
    }

    private fun refreshFilteredList() {
        val visible = if (currentFilter.isEmpty()) {
            allEntries.map { it.word }
        } else {
            allEntries.map { it.word }.filter { it.lowercase().contains(currentFilter) }
        }
        adapter.clear()
        adapter.addAll(visible)
        adapter.notifyDataSetChanged()
    }

    private fun showAddWordDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.user_dict_add_hint)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.user_dict_add_title)
            .setView(input)
            .setPositiveButton(R.string.dialog_ok) { _, _ ->
                val word = input.text?.toString()?.trim().orEmpty()
                if (word.isEmpty() || word.any { it.isDigit() || it.isWhitespace() }) {
                    Toast.makeText(this, getString(R.string.user_dict_invalid_word), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                NativeEngineBridge.addUserWord(word)
                learnedWordsRepository.flushAsync()
                Toast.makeText(this, getString(R.string.user_dict_word_added, word), Toast.LENGTH_SHORT).show()
                reloadEntries()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun confirmDeleteWord(word: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.remove_suggestion_title)
            .setMessage(getString(R.string.remove_suggestion_message, word))
            .setPositiveButton(R.string.btn_remove) { _, _ ->
                learnedWordsRepository.removeWord(word)
                Toast.makeText(this, getString(R.string.toast_word_removed, word), Toast.LENGTH_SHORT).show()
                reloadEntries()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun confirmResetAll() {
        AlertDialog.Builder(this)
            .setTitle(R.string.reset_dict_dialog_title)
            .setMessage(R.string.reset_dict_dialog_message)
            .setPositiveButton(R.string.btn_reset) { _, _ ->
                learnedWordsRepository.clearAll()
                Toast.makeText(this, R.string.toast_dict_cleared, Toast.LENGTH_SHORT).show()
                reloadEntries()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    companion object {
        private const val MENU_ADD_WORD = 1001
        private const val MENU_RESET_ALL = 1002
    }
}
