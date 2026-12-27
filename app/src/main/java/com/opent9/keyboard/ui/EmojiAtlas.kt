package com.opent9.keyboard.ui

import android.graphics.RectF

class EmojiAtlas {

    companion object {
        const val RECENTS_TAB_INDEX = 0
        const val DEFAULT_ACTIVE_TAB = 1
        const val EMOTICONS_TAB_INDEX = 7
        const val MAX_RECENTS = 24

        const val CTRL_ABC = 0
        const val CTRL_SYMBOLS = 1
        const val CTRL_SPACE = 2
        const val CTRL_DEL = 3
        const val CTRL_ENTER = 4
        const val CTRL_COUNT = 5

        const val PORTRAIT_COLS = 6
        const val PORTRAIT_VISIBLE_ROWS = 4
        const val LANDSCAPE_COLS = 10
        const val LANDSCAPE_VISIBLE_ROWS = 3
        const val LANDSCAPE_MIN_WIDTH_DP = 560f
        const val LANDSCAPE_MAX_HEIGHT_DP = 210f
        const val MAX_VISIBLE_CELLS = LANDSCAPE_COLS * PORTRAIT_VISIBLE_ROWS
        const val WIDE_KAOMOJI_MIN_LEN = 7

        val CONTROL_WEIGHTS = floatArrayOf(0.16f, 0.15f, 0.35f, 0.17f, 0.17f)
    }

    val categoryTabIcons = arrayOf(
        "🕒", "😀", "👋", "🐶", "🍔", "💡", "❤️", ";-)"
    )

    val categories = arrayOf(
        "Recents", "Smileys", "People", "Animals", "Food", "Objects", "Symbols", "Emoticons"
    )

    // Curated Smileys & Emotion emojis (deduplicated against Symbols tab)
    val smileysAndEmoticons = arrayOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃", "🫠", "😉", "😊", "😇",
        "🥰", "😍", "🤩", "😘", "😗", "😚", "😙", "🥲", "😋", "😛", "😜", "🤪", "😝", "🤑",
        "🤗", "🫣", "🤭", "🥱", "🤫", "🫡", "🫢", "🤐", "🤨", "🧐", "🤓", "😎", "🥸", "🥳",
        "😏", "😒", "😞", "😔", "😟", "😕", "🙁", "☹️", "😣", "😖", "😫", "😩", "🥺", "😢",
        "😭", "😮‍💨", "😤", "😠", "😡", "🤬", "🤯", "😳", "🥵", "🥶", "😱", "😨", "😰", "😥",
        "😓", "🫨", "😶", "😶‍🌫️", "😐", "😑", "😬", "🫥", "🙄", "😯", "😦", "😧", "😮", "😲",
        "😴", "🤤", "😪", "😵", "😵‍💫", "🥴", "🤢", "🤮", "🤧", "😷", "🤒", "🤕", "🤠", "😈",
        "👿", "👹", "👺", "🤡", "💩", "👻", "💀", "☠️", "👽", "👾", "🤖", "🎃", "😺", "😸",
        "😹", "😻", "😼", "😽", "🙀", "😿", "😾", "🙈", "🙉", "🙊", "💋", "💌", "🔥", "✨",
        "💥", "💫", "💦", "💨", "💬", "💭"
    )

    // People & Gestures
    val commonMemojis = arrayOf(
        "👍", "👎", "👌", "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤘", "🤙", "👈", "👉", "👆",
        "👇", "☝️", "🫵", "👋", "🤚", "🖐️", "✋", "🖖", "🫱", "🫲", "👏", "🙌", "🫶", "👐",
        "🤲", "🤝", "🙏", "✍️", "💅", "🤳", "💪", "👶", "👧", "🧒", "👦", "👩", "🧑", "👨",
        "👩‍🦱", "🧑‍🦱", "👨‍🦱", "👩‍🦰", "🧑‍🦰", "👨‍🦰", "👱‍♀️", "👱", "👱‍♂️", "👩‍🦳", "🧑‍🦳", "👨‍🦳",
        "👵", "🧓", "👴", "👲", "🧕", "👮", "👷", "💂", "🕵️", "👩‍⚕️", "👨‍⚕️", "👩‍🎓", "👨‍🎓",
        "👩‍🏫", "👨‍🏫", "👩‍🍳", "👨‍🍳", "👩‍🔧", "👨‍🔧", "👩‍💼", "👨‍💼", "👩‍💻", "👨‍💻", "👸", "🤴",
        "👰", "🤵", "🦸", "🦹", "🧙", "🧚", "👼", "🙇", "💁", "🙅", "🙆", "🙋", "🤦", "🤷",
        "🙎", "🙍", "💇", "💆", "🚶", "🏃", "💃", "🕺", "🧘"
    )

    // Animals & Nature
    val animalsAndNature = arrayOf(
        "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯", "🦁", "🐮", "🐷", "🐸",
        "🐵", "🐔", "🐧", "🐦", "🐤", "🦆", "🦅", "🦉", "🦇", "🐺", "🐗", "🐴", "🦄", "🐝",
        "🐛", "🦋", "🐌", "🐞", "🐜", "🦟", "🐢", "🐍", "🦎", "🐙", "🦑", "🦐", "🦞", "🦀",
        "🐡", "🐠", "🐟", "🐬", "🐳", "🦈", "🐊", "🐅", "🐆", "🦓", "🦍", "🐘", "🦛", "🦏",
        "🐪", "🐫", "🦒", "🦘", "🐃", "🐂", "🐄", "🐎", "🐖", "🐏", "🐑", "🐐", "🦌", "🐕",
        "🐩", "🐈", "🐓", "🦃", "🦚", "🦜", "🦢", "🕊️", "🐇", "🦝", "🌲", "🌳", "🌴", "🌵",
        "🌾", "🌿", "🍀", "🍁", "🍂", "🍃", "🍄", "🌸", "🌺", "🌹", "🌷", "🌻", "🌼", "☀️",
        "🌙", "⭐", "🌟", "🌈", "⚡", "❄️"
    )

    // Food & Drink
    val foodAndDrink = arrayOf(
        "🍏", "🍎", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🫐", "🍈", "🍒", "🍑", "🥭",
        "🍍", "🥥", "🥝", "🍅", "🍆", "🥑", "🥦", "🥬", "🥒", "🌶️", "🌽", "🥕", "🧄", "🧅",
        "🥔", "🍠", "🥐", "🍞", "🥖", "🥨", "🧀", "🥚", "🍳", "🧈", "🥞", "🧇", "🥓", "🍗",
        "🍖", "🌭", "🍔", "🍟", "🍕", "🥪", "🥙", "🌮", "🌯", "🥗", "🥘", "🍝", "🍜", "🍲",
        "🍛", "🍣", "🍱", "🥟", "🍤", "🍙", "🍚", "🍘", "🍢", "🍧", "🍨", "🍦", "🍰", "🎂",
        "🍮", "🍭", "🍬", "🍫", "🍿", "🍩", "🍪", "🌰", "🥜", "🍯", "🥛", "☕", "🍵", "🧃",
        "🥤", "🍶", "🍺", "🍻", "🥂", "🍷", "🥃", "🍸", "🍹"
    )

    // Everyday Objects & Celebrations
    val objectsList = arrayOf(
        "🎉", "🎊", "🎈", "🎁", "🎀", "🏆", "🥇", "🎯", "🎮", "🎵", "🎶", "🎤", "🎧", "🎸",
        "⌚", "📱", "💻", "⌨️", "🖥️", "🖨️", "🖱️", "📷", "📸", "📹", "🎥", "📞", "☎️", "📻",
        "⏱️", "⏰", "⏳", "🔋", "🔌", "💡", "🔦", "🕯️", "🗑️", "💵", "💰", "💳", "💎", "⚖️",
        "🧰", "🔧", "🔨", "🛠️", "⚙️", "🔑", "🗝️", "🚪", "📦", "✉️", "📧", "📝", "✏️", "🖊️",
        "📌", "📍", "📎", "📏", "✂️", "🔒", "🔓", "🔍", "🔎", "🏠", "✈️", "🚀"
    )

    // Essential Hearts & Symbols
    val symbolsList = arrayOf(
        "❤️", "🧡", "💛", "💚", "💙", "💜", "🤎", "🖤", "🤍", "💔", "❣️", "💕", "💞", "💓",
        "💗", "💖", "💘", "💝", "💟", "✅", "✔️", "☑️", "❌", "⭕", "🚫", "⛔", "⚠️", "❗",
        "❕", "❓", "❔", "‼️", "⁉️", "💯", "💢", "♻️", "💤", "🆗", "🆙", "🆒", "🆕", "🆓",
        "➕", "➖", "➗", "✖️", "♾️", "💲", "™️", "©️", "®️", "🔴", "🟠", "🟡", "🟢", "🔵",
        "🟣", "⚫", "⚪"
    )

    // Classic SwiftKey-style Text Emoticons (6 cols x 4 visible rows on top in portrait)
    val textEmoticons = arrayOf(
        ":-)", ":-(", ";-)", ":-P", ":-D", ":-|",
        ":-*", ":O", "B-)", ":-$", ":3", ":-/",
        ":-[", ":-\\", "O:-)", ":'(", "(^_-)", "(-:",
        ":-{", "8-)", "^O^", "^_^", "(^O^)", "<3",
        ":)", ":(", ";)", ":D", ":P", "XD",
        ":'D", "T_T", ";-;", ">_<", "o_O", "-_-",
        "^_~", "\\o/", "(>_<)", "¯\\_(ツ)_/¯", "<33", "</3"
    )

    private val textEmoticonSet: HashSet<String> = textEmoticons.toHashSet()

    // Dynamic Recents (max 24 items)
    val recentEmojis = mutableListOf(
        "😀", "😂", "🤣", "😍", "😘", "😊",
        "😁", "😄", "😅", "😆", "😉", "😋",
        "😎", "🥰", "🥳", "🥺", "😭", "😡",
        "👍", "👏", "🔥", "❤️", "🙏", ";-)"
    )

    val categoryEmojiStrings: Array<Array<String>> = arrayOf(
        recentEmojis.toTypedArray(),
        smileysAndEmoticons,
        commonMemojis,
        animalsAndNature,
        foodAndDrink,
        objectsList,
        symbolsList,
        textEmoticons
    )

    var activeCategoryIndex = DEFAULT_ACTIVE_TAB
    private val scratchChars = CharArray(2)
    private var glyphFilterApplied = false

    // Adaptive grid dimensions (6x4 portrait, 10x3 landscape)
    var gridCols = PORTRAIT_COLS
        private set
    var visibleRows = PORTRAIT_VISIBLE_ROWS
        private set
    var tabHeight = 0f
        private set
    var ctrlHeight = 0f
        private set
    var gridTop = 0f
        private set
    var gridBottom = 0f
        private set
    var visibleGridHeight = 0f
        private set
    var gridRowHeight = 0f
        private set
    var gridColWidth = 0f
        private set
    var scrollbarReserveWidth = 0f
        private set
    var gridContentWidth = 0f
        private set
    var currentOffsetX = 0f
        private set
    var currentTotalWidth = 0f
        private set

    val categoryTabBounds = Array(categories.size) { RectF() }
    val emojiGridBounds = Array(MAX_VISIBLE_CELLS) { RectF() }
    val controlRowBounds = Array(CTRL_COUNT) { RectF() } // ABC, ?123, Space, Del, Enter

    // Pre-allocated visual row packing cache (zero allocations in onDraw / hit-testing)
    private var packedTab = -1
    private var packedCols = -1
    private var packedArrayRef: Array<String>? = null
    private var itemRow = IntArray(256)
    private var itemCol = IntArray(256)
    private var itemSpan = IntArray(256)
    private var rowStart = IntArray(64)
    private var rowEnd = IntArray(64)
    var totalVisualRows = 0
        private set

    fun computeLayout(width: Float, height: Float, density: Float, offsetX: Float = 0f) {
        val safeDensity = if (density > 0f) density else 1f
        val widthDp = width / safeDensity
        val heightDp = height / safeDensity
        val isWideLandscape = widthDp >= LANDSCAPE_MIN_WIDTH_DP && heightDp < LANDSCAPE_MAX_HEIGHT_DP

        gridCols = if (isWideLandscape) LANDSCAPE_COLS else PORTRAIT_COLS
        visibleRows = if (isWideLandscape) LANDSCAPE_VISIBLE_ROWS else PORTRAIT_VISIBLE_ROWS
        currentOffsetX = offsetX
        currentTotalWidth = width

        tabHeight = (height * (40f / 260f)).coerceIn(30f * safeDensity, 48f * safeDensity)
        val tabWidth = width / categories.size.toFloat()
        for (i in 0 until categories.size) {
            categoryTabBounds[i].set(offsetX + (i * tabWidth), 0f, offsetX + ((i + 1) * tabWidth), tabHeight)
        }

        ctrlHeight = (height * (40f / 260f)).coerceIn(30f * safeDensity, 48f * safeDensity)
        gridTop = tabHeight
        gridBottom = height - ctrlHeight
        visibleGridHeight = gridBottom - gridTop
        gridRowHeight = visibleGridHeight / visibleRows.toFloat()

        scrollbarReserveWidth = 6f * safeDensity
        gridContentWidth = (width - scrollbarReserveWidth).coerceAtLeast(width * 0.85f)
        gridColWidth = gridContentWidth / gridCols.toFloat()

        val activeCells = gridCols * visibleRows
        for (i in emojiGridBounds.indices) {
            if (i < activeCells) {
                val r = i / gridCols
                val c = i % gridCols
                val left = offsetX + (c * gridColWidth)
                val top = gridTop + (r * gridRowHeight)
                emojiGridBounds[i].set(left, top, left + gridColWidth, top + gridRowHeight)
            } else {
                emojiGridBounds[i].setEmpty()
            }
        }

        val ctrlTop = gridBottom
        var cursorX = offsetX
        for (i in 0 until CTRL_COUNT) {
            val btnW = if (i == CTRL_COUNT - 1) {
                (offsetX + width) - cursorX
            } else {
                width * CONTROL_WEIGHTS[i]
            }
            controlRowBounds[i].set(cursorX, ctrlTop, cursorX + btnW, ctrlTop + ctrlHeight)
            cursorX += btnW
        }

        ensurePacked(activeCategoryIndex)
    }

    fun isTextEmoticon(item: String): Boolean {
        if (item.isEmpty()) return false
        if (item in textEmoticonSet) return true
        val firstCodePoint = item.codePointAt(0)
        return firstCodePoint in 0x20..0x7E
    }

    fun getItemColSpan(item: String, tabIndex: Int): Int {
        if (tabIndex == EMOTICONS_TAB_INDEX && item.length >= WIDE_KAOMOJI_MIN_LEN) {
            return minOf(2, gridCols)
        }
        return 1
    }

    private fun ensurePacked(tabIndex: Int) {
        val safeTab = tabIndex.coerceIn(0, categoryEmojiStrings.size - 1)
        val items = categoryEmojiStrings[safeTab]
        if (packedTab == safeTab && packedCols == gridCols && packedArrayRef === items) return

        if (itemRow.size < items.size) {
            itemRow = IntArray(items.size)
            itemCol = IntArray(items.size)
            itemSpan = IntArray(items.size)
        }

        var row = 0
        var col = 0
        if (rowStart.isNotEmpty()) {
            rowStart[0] = 0
        }
        for (i in items.indices) {
            val span = getItemColSpan(items[i], safeTab)
            if (col + span > gridCols) {
                rowEnd[row] = i
                row += 1
                col = 0
                if (row >= rowStart.size) {
                    rowStart = rowStart.copyOf(rowStart.size * 2)
                    rowEnd = rowEnd.copyOf(rowEnd.size * 2)
                }
                rowStart[row] = i
            }
            itemRow[i] = row
            itemCol[i] = col
            itemSpan[i] = span
            col += span
        }
        if (items.isNotEmpty()) {
            rowEnd[row] = items.size
            totalVisualRows = row + 1
        } else {
            totalVisualRows = 0
        }

        packedTab = safeTab
        packedCols = gridCols
        packedArrayRef = items
    }

    fun getVisualRowCount(tabIndex: Int): Int {
        val safeTab = tabIndex.coerceIn(0, categoryEmojiStrings.size - 1)
        val items = categoryEmojiStrings[safeTab]
        if (items.isEmpty()) return 0
        if (safeTab == activeCategoryIndex) {
            ensurePacked(safeTab)
            return totalVisualRows
        }
        if (safeTab != EMOTICONS_TAB_INDEX) {
            return (items.size + gridCols - 1) / gridCols
        }
        var row = 0
        var col = 0
        for (item in items) {
            val span = getItemColSpan(item, safeTab)
            if (col + span > gridCols) {
                row += 1
                col = 0
            }
            col += span
        }
        return row + 1
    }

    fun getRowStart(row: Int): Int {
        ensurePacked(activeCategoryIndex)
        return if (row in 0 until totalVisualRows) rowStart[row] else 0
    }

    fun getRowEnd(row: Int): Int {
        ensurePacked(activeCategoryIndex)
        return if (row in 0 until totalVisualRows) rowEnd[row] else 0
    }

    fun getPackedCol(index: Int): Int {
        ensurePacked(activeCategoryIndex)
        return if (index in itemCol.indices) itemCol[index] else 0
    }

    fun getPackedSpan(index: Int): Int {
        ensurePacked(activeCategoryIndex)
        return if (index in itemSpan.indices) itemSpan[index] else 1
    }

    fun getPackedRow(index: Int): Int {
        ensurePacked(activeCategoryIndex)
        return if (index in itemRow.indices) itemRow[index] else 0
    }

    fun computeMaxScroll(tabIndex: Int): Float {
        val totalHeight = getVisualRowCount(tabIndex) * gridRowHeight
        return minOf(0f, visibleGridHeight - totalHeight)
    }

    fun getActiveEmojiList(): Array<String> {
        val safeTab = activeCategoryIndex.coerceIn(0, categoryEmojiStrings.size - 1)
        return categoryEmojiStrings[safeTab]
    }

    fun getEmojiString(tabIndex: Int, index: Int): String {
        val safeTab = tabIndex.coerceIn(0, categoryEmojiStrings.size - 1)
        val items = categoryEmojiStrings[safeTab]
        return if (index in items.indices) items[index] else ""
    }

    fun getEmojiString(codepoint: Int): String {
        val count = Character.toChars(codepoint, scratchChars, 0)
        return String(scratchChars, 0, count)
    }

    fun loadRecentEmojis(items: List<String>) {
        val cleaned = items.asSequence()
            .filter { it.isNotBlank() }
            .distinct()
            .take(MAX_RECENTS)
            .toList()
        if (cleaned.isEmpty()) return
        recentEmojis.clear()
        recentEmojis.addAll(cleaned)
        categoryEmojiStrings[RECENTS_TAB_INDEX] = recentEmojis.toTypedArray()
        invalidatePackCache()
    }

    fun recordRecentEmoji(emoji: String) {
        if (emoji.isBlank()) return
        recentEmojis.remove(emoji)
        recentEmojis.add(0, emoji)
        while (recentEmojis.size > MAX_RECENTS) {
            recentEmojis.removeAt(recentEmojis.size - 1)
        }
        categoryEmojiStrings[RECENTS_TAB_INDEX] = recentEmojis.toTypedArray()
        invalidatePackCache()
    }

    fun recordRecentEmoji(codepoint: Int) {
        recordRecentEmoji(getEmojiString(codepoint))
    }

    /**
     * Filters emojis unsupported by the device font (avoiding tofu boxes on older Android APIs).
     * Guarded by a reference glyph check so minimal/test fonts (e.g. Robolectric) never wipe categories.
     */
    fun filterUnsupportedGlyphs(hasGlyph: (String) -> Boolean) {
        if (glyphFilterApplied) return
        if (!hasGlyph("😀")) return
        glyphFilterApplied = true

        for (tab in 1 until EMOTICONS_TAB_INDEX) {
            val filtered = categoryEmojiStrings[tab].filter { isTextEmoticon(it) || hasGlyph(it) }
            if (filtered.isNotEmpty() && filtered.size != categoryEmojiStrings[tab].size) {
                categoryEmojiStrings[tab] = filtered.toTypedArray()
            }
        }
        val filteredRecents = recentEmojis.filter { isTextEmoticon(it) || hasGlyph(it) }
        if (filteredRecents.isNotEmpty() && filteredRecents.size != recentEmojis.size) {
            recentEmojis.clear()
            recentEmojis.addAll(filteredRecents)
            categoryEmojiStrings[RECENTS_TAB_INDEX] = recentEmojis.toTypedArray()
        }
        invalidatePackCache()
    }

    private fun invalidatePackCache() {
        packedTab = -1
        packedArrayRef = null
    }

    fun findCategoryTabAt(x: Float, y: Float): Int? {
        if (categoryTabBounds[0].isEmpty) return null
        if (y < 0f || y >= tabHeight) return null
        val tabWidth = categoryTabBounds[0].width()
        if (tabWidth <= 0f) return null
        val relX = x - currentOffsetX
        if (relX < 0f) return null
        val idx = (relX / tabWidth).toInt()
        return if (idx in 0 until categories.size) idx else null
    }

    fun findEmojiIndexAt(x: Float, y: Float, scrollY: Float = 0f): Int? {
        if (y < gridTop || y >= gridBottom) return null
        if (gridRowHeight <= 0f || gridColWidth <= 0f) return null
        val relX = x - currentOffsetX
        val relY = y - gridTop - scrollY
        if (relX < 0f || relX > currentTotalWidth || relY < 0f) return null

        ensurePacked(activeCategoryIndex)
        val r = (relY / gridRowHeight).toInt()
        if (r !in 0 until totalVisualRows) return null
        val c = (relX / gridColWidth).toInt().coerceIn(0, gridCols - 1)

        val start = rowStart[r]
        val end = rowEnd[r]
        for (idx in start until end) {
            val colStart = itemCol[idx]
            val colEnd = colStart + itemSpan[idx]
            if (c in colStart until colEnd) {
                return idx
            }
        }
        return null
    }

    fun findControlIndexAt(x: Float, y: Float): Int? {
        if (controlRowBounds[0].isEmpty) return null
        val ctrlTop = controlRowBounds[0].top
        if (y < ctrlTop) return null
        for (i in 0 until CTRL_COUNT) {
            val b = controlRowBounds[i]
            val matchesRight = if (i == CTRL_COUNT - 1) x <= b.right else x < b.right
            if (x >= b.left && matchesRight) {
                return i
            }
        }
        return null
    }
}
