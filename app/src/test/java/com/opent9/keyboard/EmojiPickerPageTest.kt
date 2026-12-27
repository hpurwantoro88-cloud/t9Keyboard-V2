package com.opent9.keyboard

import android.view.MotionEvent
import android.view.inputmethod.InputConnection
import com.opent9.keyboard.ui.*
import io.mockk.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EmojiPickerPageTest {

    @Test
    fun testEmojiAtlasHitTestingAndRecents() {
        val emojiAtlas = EmojiAtlas()
        emojiAtlas.computeLayout(1080f, 780f, 3f)

        // 1. Category tabs: 8 tabs across 1080px (each tab is 135px wide, 0..120px tall)
        assertEquals(0, emojiAtlas.findCategoryTabAt(50f, 50f)) // Tab 0: Recents
        assertEquals(1, emojiAtlas.findCategoryTabAt(150f, 50f)) // Tab 1: Smileys
        assertEquals(7, emojiAtlas.findCategoryTabAt(1000f, 50f)) // Tab 7: Emoticons ;-)
        assertNull(emojiAtlas.findCategoryTabAt(50f, 150f)) // Below tabs

        // 2. Emoji grid: starts at tabHeight (120px), 4 rows x 6 cols
        // Grid height: 540px. Range: 120px .. 660px.
        // Col width: 1080 / 6 = 180px. Row height: 135px.
        assertEquals(0, emojiAtlas.findEmojiIndexAt(50f, 150f, scrollY = 0f)) // Row 0, Col 0
        assertEquals(1, emojiAtlas.findEmojiIndexAt(200f, 150f, scrollY = 0f)) // Row 0, Col 1
        assertEquals(6, emojiAtlas.findEmojiIndexAt(50f, 300f, scrollY = 0f)) // Row 1, Col 0
        assertNull(emojiAtlas.findEmojiIndexAt(50f, 50f, scrollY = 0f)) // Above grid

        // 2b. Scroll hit-testing: scroll up by 1 row (-135px)
        // Position y=150f now maps to Row 1!
        assertEquals(6, emojiAtlas.findEmojiIndexAt(50f, 150f, scrollY = -135f))

        // 3. Control row: starts at 660px, 5 weighted buttons (ABC 16%, ?123 15%, Space 35%, DEL 17%, Enter 17%)
        assertEquals(EmojiAtlas.CTRL_ABC, emojiAtlas.findControlIndexAt(100f, 700f))
        assertEquals(EmojiAtlas.CTRL_SYMBOLS, emojiAtlas.findControlIndexAt(250f, 700f))
        assertEquals(EmojiAtlas.CTRL_SPACE, emojiAtlas.findControlIndexAt(500f, 700f))
        assertEquals(EmojiAtlas.CTRL_DEL, emojiAtlas.findControlIndexAt(800f, 700f))
        assertEquals(EmojiAtlas.CTRL_ENTER, emojiAtlas.findControlIndexAt(1000f, 700f))
        assertNull(emojiAtlas.findControlIndexAt(100f, 500f)) // Above control row

        // 4. Recents recording
        val initialRecent = emojiAtlas.recentEmojis[0]
        val testEmoji = "🔥"
        assertNotEquals(initialRecent, testEmoji)
        emojiAtlas.recordRecentEmoji(testEmoji)
        assertEquals(testEmoji, emojiAtlas.recentEmojis[0])

        // Re-recording moves to front without duplicating
        val secondEmoji = "🚀"
        emojiAtlas.recordRecentEmoji(secondEmoji)
        assertEquals(secondEmoji, emojiAtlas.recentEmojis[0])
        assertEquals(testEmoji, emojiAtlas.recentEmojis[1])
    }

    @Test
    fun testKeyAtlasPage3Configuration() {
        val keyAtlas = KeyAtlas()
        keyAtlas.computeGeometry(1080f, 780f, 3f)

        // Switch to Page 3
        keyAtlas.updatePageLayout(KeyboardPage.PAGE_3_EMOJI)
        assertEquals(KeyboardPage.PAGE_3_EMOJI, keyAtlas.currentPage)

        // findKeyAt returns null for Page 3 because it has dedicated layout
        assertNull(keyAtlas.findKeyAt(100f, 200f))
        assertNull(keyAtlas.findKeyAt(500f, 500f))

        // Key 12 in keys array is configured as ABC -> PAGE_0_TEXT
        val key12 = keyAtlas.keys[12]
        assertEquals(KeyType.PAGE_SWITCH, key12.type)
        assertEquals("ABC", key12.primaryLabel)
    }

    @Test
    fun testTouchGestureTrackerPage3Routing() {
        val keyAtlas = KeyAtlas()
        keyAtlas.computeGeometry(1080f, 780f, 3f)
        keyAtlas.updatePageLayout(KeyboardPage.PAGE_3_EMOJI)

        var tappedCategory: Int? = null
        var tappedEmoji: String? = null
        var tappedControl: Int? = null
        var swipedDirection: FlickDirection? = null

        val listener = object : TouchGestureListener {
            override fun onKeyTap(key: KeyInfo, touchX: Float, touchY: Float) {
                fail("Standard onKeyTap should not be called on Page 3!")
            }
            override fun onKeyFlick(key: KeyInfo, direction: FlickDirection) {}
            override fun onKeyLongPress(key: KeyInfo) {}
            override fun onSpaceScrub(steps: Int) {}
            override fun onPillTap() {
                fail("Candidate strip onPillTap should not be called on Page 3!")
            }
            override fun onCandidateTap(index: Int) {
                fail("Candidate strip onCandidateTap should not be called on Page 3!")
            }
            override fun onStripScroll(newScrollOffset: Float) {}
            override fun onTouchStateChanged(activeKeyId: Int?) {}

            override fun onEmojiCategoryTap(categoryIndex: Int) {
                tappedCategory = categoryIndex
            }
            override fun onEmojiTap(emoji: String) {
                tappedEmoji = emoji
            }
            override fun onEmojiControlTap(controlIndex: Int) {
                tappedControl = controlIndex
            }
            override fun onEmojiPageSwipe(direction: FlickDirection) {
                swipedDirection = direction
            }
        }

        val tracker = TouchGestureTracker(keyAtlas, listener)

        // 1. Tap on Category Tab 1 (x=150, y=50 -> Tab 1: Smileys)
        val t0 = 1000L
        val downTab = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 150f, 50f, 0)
        tracker.onTouchEvent(downTab) { null }
        val upTab = MotionEvent.obtain(t0, t0 + 50, MotionEvent.ACTION_UP, 150f, 50f, 0)
        tracker.onTouchEvent(upTab) { null }
        assertEquals(1, tappedCategory)

        // 2. Tap on Emoji in Grid (Row 0, Col 0: x=50, y=150)
        val downEmoji = MotionEvent.obtain(t0 + 100, t0 + 100, MotionEvent.ACTION_DOWN, 50f, 150f, 0)
        tracker.onTouchEvent(downEmoji) { null }
        val upEmoji = MotionEvent.obtain(t0 + 100, t0 + 150, MotionEvent.ACTION_UP, 50f, 150f, 0)
        tracker.onTouchEvent(upEmoji) { null }
        assertNotNull(tappedEmoji)
        assertTrue(tappedEmoji!!.isNotEmpty())

        // 3. Tap on "ABC" control button (x=100, y=700)
        val downAbc = MotionEvent.obtain(t0 + 200, t0 + 200, MotionEvent.ACTION_DOWN, 100f, 700f, 0)
        tracker.onTouchEvent(downAbc) { null }
        val upAbc = MotionEvent.obtain(t0 + 200, t0 + 250, MotionEvent.ACTION_UP, 100f, 700f, 0)
        tracker.onTouchEvent(upAbc) { null }
        assertEquals(0, tappedControl) // 0 is ABC

        // 4. Swipe Left on emoji grid to cycle category
        val downSwipe = MotionEvent.obtain(t0 + 300, t0 + 300, MotionEvent.ACTION_DOWN, 500f, 300f, 0)
        tracker.onTouchEvent(downSwipe) { null }
        val moveSwipe = MotionEvent.obtain(t0 + 300, t0 + 350, MotionEvent.ACTION_MOVE, 350f, 300f, 0) // -150px left
        tracker.onTouchEvent(moveSwipe) { null }
        val upSwipe = MotionEvent.obtain(t0 + 300, t0 + 400, MotionEvent.ACTION_UP, 350f, 300f, 0)
        tracker.onTouchEvent(upSwipe) { null }
        assertEquals(FlickDirection.LEFT, swipedDirection)

        // 5. Vertical drag scrolling
        val downScroll = MotionEvent.obtain(t0 + 500, t0 + 500, MotionEvent.ACTION_DOWN, 500f, 400f, 0)
        tracker.onTouchEvent(downScroll) { null }
        val moveScroll = MotionEvent.obtain(t0 + 500, t0 + 550, MotionEvent.ACTION_MOVE, 500f, 300f, 0) // -100px up
        tracker.onTouchEvent(moveScroll) { null }
        assertTrue("Emoji vertical scroll offset should be negative when dragging up", tracker.emojiScrollOffset < 0f)
        val upScroll = MotionEvent.obtain(t0 + 500, t0 + 600, MotionEvent.ACTION_UP, 500f, 300f, 0)
        tracker.onTouchEvent(upScroll) { null }
    }

    @Test
    fun testAbcShortcutReturnsToPage0NotPage1() {
        val keyAtlas = KeyAtlas()
        keyAtlas.computeGeometry(1080f, 780f, 3f)

        // Start on Page 0, switch to Page 3
        keyAtlas.updatePageLayout(KeyboardPage.PAGE_0_TEXT)
        assertEquals(KeyboardPage.PAGE_0_TEXT, keyAtlas.currentPage)

        keyAtlas.updatePageLayout(KeyboardPage.PAGE_3_EMOJI)
        assertEquals(KeyboardPage.PAGE_3_EMOJI, keyAtlas.currentPage)

        var controlTapped: Int? = null
        val listener = object : TouchGestureListener {
            override fun onKeyTap(key: KeyInfo, touchX: Float, touchY: Float) {}
            override fun onKeyFlick(key: KeyInfo, direction: FlickDirection) {}
            override fun onKeyLongPress(key: KeyInfo) {}
            override fun onSpaceScrub(steps: Int) {}
            override fun onPillTap() {}
            override fun onCandidateTap(index: Int) {}
            override fun onStripScroll(newScrollOffset: Float) {}
            override fun onTouchStateChanged(activeKeyId: Int?) {}
            override fun onEmojiControlTap(controlIndex: Int) {
                controlTapped = controlIndex
                if (controlIndex == 0) {
                    keyAtlas.updatePageLayout(KeyboardPage.PAGE_0_TEXT)
                }
            }
        }

        val tracker = TouchGestureTracker(keyAtlas, listener)

        // Tap ABC at bottom-left
        val t0 = 1000L
        val down = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 50f, 700f, 0)
        tracker.onTouchEvent(down) { null }
        val up = MotionEvent.obtain(t0, t0 + 50, MotionEvent.ACTION_UP, 50f, 700f, 0)
        tracker.onTouchEvent(up) { null }

        assertEquals(0, controlTapped)
        // VERIFY: Page is PAGE_0_TEXT (Page 0) and NEVER PAGE_1_NUM_SYM (Page 1)
        assertEquals(KeyboardPage.PAGE_0_TEXT, keyAtlas.currentPage)
        assertNotEquals(KeyboardPage.PAGE_1_NUM_SYM, keyAtlas.currentPage)
    }

    @Test
    fun testEmojiSelectionCommitsEmojiNotCharacters() {
        val ic = mockk<InputConnection>(relaxed = true)
        val keyAtlas = KeyAtlas()
        keyAtlas.computeGeometry(1080f, 780f, 3f)
        keyAtlas.updatePageLayout(KeyboardPage.PAGE_3_EMOJI)

        var committedText: String? = null
        val listener = object : TouchGestureListener {
            override fun onKeyTap(key: KeyInfo, touchX: Float, touchY: Float) {
                fail("Emoticon selection should not trigger onKeyTap which inserts alphanumeric characters!")
            }
            override fun onKeyFlick(key: KeyInfo, direction: FlickDirection) {}
            override fun onKeyLongPress(key: KeyInfo) {}
            override fun onSpaceScrub(steps: Int) {}
            override fun onPillTap() {}
            override fun onCandidateTap(index: Int) {}
            override fun onStripScroll(newScrollOffset: Float) {}
            override fun onTouchStateChanged(activeKeyId: Int?) {}

            override fun onEmojiTap(emoji: String) {
                committedText = emoji
                ic.commitText(emoji, 1)
            }
        }

        val tracker = TouchGestureTracker(keyAtlas, listener)

        // Tap emoji in grid
        val t0 = 1000L
        val down = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 50f, 150f, 0)
        tracker.onTouchEvent(down) { null }
        val up = MotionEvent.obtain(t0, t0 + 50, MotionEvent.ACTION_UP, 50f, 150f, 0)
        tracker.onTouchEvent(up) { null }

        assertNotNull(committedText)
        verify { ic.commitText(committedText!!, 1) }
    }

    @Test
    fun testEmojiDelHoldAcceleratesToWordDeleteAndSupportsVerticalFlick() {
        val keyAtlas = KeyAtlas()
        keyAtlas.computeGeometry(1080f, 780f, 3f)
        keyAtlas.updatePageLayout(KeyboardPage.PAGE_4_EMOJI)

        val repeatDeletes = ArrayList<Boolean>()
        var delFlickDirection: FlickDirection? = null
        val listener = object : TouchGestureListener {
            override fun onKeyTap(key: KeyInfo, touchX: Float, touchY: Float) {}
            override fun onKeyFlick(key: KeyInfo, direction: FlickDirection) {}
            override fun onKeyLongPress(key: KeyInfo) {}
            override fun onKeyDeleteRepeat(isWordDelete: Boolean) { repeatDeletes.add(isWordDelete) }
            override fun onSpaceScrub(steps: Int) {}
            override fun onPillTap() {}
            override fun onCandidateTap(index: Int) {}
            override fun onStripScroll(newScrollOffset: Float) {}
            override fun onTouchStateChanged(activeKeyId: Int?) {}
            override fun onEmojiDelFlick(direction: FlickDirection) { delFlickDirection = direction }
        }
        val tracker = TouchGestureTracker(keyAtlas, listener)
        val delBounds = keyAtlas.emojiAtlas.controlRowBounds[3]

        // 1. Hold DEL > 350ms triggers onKeyDeleteRepeat(false)
        val t0 = System.currentTimeMillis()
        tracker.onTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, delBounds.centerX(), delBounds.centerY(), 0)) { null }
        org.robolectric.shadows.ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertTrue(repeatDeletes.isNotEmpty())
        assertFalse(repeatDeletes[0])

        // Simulate elapsed > 1200ms and run tick
        val touchDownField = EmojiGestureTracker::class.java.getDeclaredField("touchDownTime").apply { isAccessible = true }
        touchDownField.setLong(tracker.emojiGestureTracker, System.currentTimeMillis() - 1300L)
        org.robolectric.shadows.ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertTrue("Holding DEL on Emoji page >1200ms must accelerate to word delete", repeatDeletes.any { it })

        tracker.onTouchEvent(MotionEvent.obtain(t0, t0 + 1400, MotionEvent.ACTION_UP, delBounds.centerX(), delBounds.centerY(), 0)) { null }

        // 2. Flick UP on Emoji DEL triggers onEmojiDelFlick(UP)
        val t1 = t0 + 2000L
        tracker.onTouchEvent(MotionEvent.obtain(t1, t1, MotionEvent.ACTION_DOWN, delBounds.centerX(), delBounds.centerY(), 0)) { null }
        tracker.onTouchEvent(MotionEvent.obtain(t1, t1 + 40, MotionEvent.ACTION_UP, delBounds.centerX(), delBounds.centerY() - 60f, 0)) { null }
        assertEquals(FlickDirection.UP, delFlickDirection)
    }

    @Test
    fun testEmojiSpaceTapSupportsDoubleSpacePeriod() {
        val controller = org.robolectric.Robolectric.buildService(OpenT9InputMethodService::class.java)
        val service = controller.create().get()
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val editText = android.widget.EditText(context).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT
        }
        val info = android.view.inputmethod.EditorInfo()
        val ic = editText.onCreateInputConnection(info)
        val icField = OpenT9InputMethodService::class.java.superclass.getDeclaredField("mInputConnection").apply {
            isAccessible = true
        }
        icField.set(service, ic)

        val inputView = service.onCreateInputView() as T9KeyboardView
        service.onStartInputView(info, false)
        editText.setText("halo")
        editText.setSelection(4)

        inputView.keyAtlas.updatePageLayout(KeyboardPage.PAGE_4_EMOJI)
        inputView.onEmojiControlAction?.invoke(2) // Space
        inputView.onEmojiControlAction?.invoke(2) // Rapid 2nd Space

        assertEquals("halo. ", editText.text.toString())
    }

    @Test
    fun testSwiftKeyTextEmoticonsTabAndPrunedCategories() {
        val emojiAtlas = EmojiAtlas()
        emojiAtlas.computeLayout(1080f, 780f, 3f)

        // Verify rare categories (Flags, Travel/Car, Activities) are pruned
        val cats = emojiAtlas.categories.toList()
        assertFalse("Flags should be removed", cats.contains("Flags"))
        assertFalse("Travel should be removed", cats.contains("Travel"))
        assertFalse("Activities should be removed", cats.contains("Activities"))
        assertTrue("Emoticons tab must be present", cats.contains("Emoticons"))
        assertEquals(";-)", emojiAtlas.categoryTabIcons.last())

        // Switch to Emoticons tab (last tab, index 7)
        val emoticonTabIdx = cats.indexOf("Emoticons")
        emojiAtlas.activeCategoryIndex = emoticonTabIdx
        val activeList = emojiAtlas.getActiveEmojiList()

        // Verify the first 24 items (6x4 grid) match the SwiftKey emoticon reference
        val expectedTop24 = listOf(
            ":-)", ":-(", ";-)", ":-P", ":-D", ":-|",
            ":-*", ":O", "B-)", ":-$", ":3", ":-/",
            ":-[", ":-\\", "O:-)", ":'(", "(^_-)", "(-:",
            ":-{", "8-)", "^O^", "^_^", "(^O^)", "<3"
        )
        assertEquals(expectedTop24, activeList.take(24))
        for (item in expectedTop24) {
            assertTrue("'$item' should be recognized as a text emoticon", emojiAtlas.isTextEmoticon(item))
        }
        assertFalse("Standard Unicode emoji should not be marked as ASCII text emoticon", emojiAtlas.isTextEmoticon("😀"))

        // Wide kaomoji starting with non-ASCII '¯' (U+00AF) must still be treated as text emoticon and span 2 columns
        val shrug = "¯\\_(ツ)_/¯"
        assertTrue("'$shrug' must be recognized as a text emoticon", emojiAtlas.isTextEmoticon(shrug))
        assertEquals(2, emojiAtlas.getItemColSpan(shrug, emoticonTabIdx))
        val shrugIdx = activeList.indexOf(shrug)
        assertTrue(shrugIdx >= 0)
        val shrugRow = emojiAtlas.getPackedRow(shrugIdx)
        val shrugCol = emojiAtlas.getPackedCol(shrugIdx)
        val scrollY = -(shrugRow * emojiAtlas.gridRowHeight)
        val yCenter = emojiAtlas.gridTop + (0.5f * emojiAtlas.gridRowHeight)
        assertEquals(shrugIdx, emojiAtlas.findEmojiIndexAt((shrugCol + 0.3f) * emojiAtlas.gridColWidth, yCenter, scrollY))
        assertEquals(shrugIdx, emojiAtlas.findEmojiIndexAt((shrugCol + 1.7f) * emojiAtlas.gridColWidth, yCenter, scrollY))
    }

    @Test
    fun testAdaptiveLandscapeGridAndNoDuplicateSymbols() {
        val emojiAtlas = EmojiAtlas()

        // Landscape wide (e.g. 760x180dp) switches to 10x3 grid
        emojiAtlas.computeLayout(width = 760f * 2f, height = 180f * 2f, density = 2f)
        assertEquals(EmojiAtlas.LANDSCAPE_COLS, emojiAtlas.gridCols)
        assertEquals(EmojiAtlas.LANDSCAPE_VISIBLE_ROWS, emojiAtlas.visibleRows)
        assertEquals(EmojiAtlas.CTRL_COUNT, emojiAtlas.controlRowBounds.size)

        // Portrait (360x260dp) uses 6x4 grid and all 5 control buttons >= 54dp
        emojiAtlas.computeLayout(width = 360f * 3f, height = 260f * 3f, density = 3f)
        assertEquals(EmojiAtlas.PORTRAIT_COLS, emojiAtlas.gridCols)
        assertEquals(EmojiAtlas.PORTRAIT_VISIBLE_ROWS, emojiAtlas.visibleRows)
        for (i in 0 until EmojiAtlas.CTRL_COUNT) {
            val widthDp = emojiAtlas.controlRowBounds[i].width() / 3f
            assertTrue("Control button $i should be >= 54dp wide (got $widthDp)", widthDp >= 53.9f)
        }

        // Smileys and Symbols must not duplicate emojis
        val smileysSet = emojiAtlas.smileysAndEmoticons.toSet()
        val symbolsSet = emojiAtlas.symbolsList.toSet()
        val overlap = smileysSet intersect symbolsSet
        assertTrue("Smileys and Symbols must not overlap: $overlap", overlap.isEmpty())
    }

    @Test
    fun testEmojiGlyphFilteringAndPersistenceAndControlRouting() {
        val emojiAtlas = EmojiAtlas()
        // Minimal font where reference emoji is unsupported must NOT wipe categories
        val originalCount = emojiAtlas.smileysAndEmoticons.size
        emojiAtlas.filterUnsupportedGlyphs { false }
        assertEquals(originalCount, emojiAtlas.categoryEmojiStrings[1].size)

        // Real font supporting 😀 but missing 🫠 filters out 🫠
        emojiAtlas.filterUnsupportedGlyphs { it != "🫠" }
        assertFalse(emojiAtlas.categoryEmojiStrings[1].contains("🫠"))
        assertTrue(emojiAtlas.categoryEmojiStrings[1].contains("😀"))

        // loadRecentEmojis restores unique list capped at MAX_RECENTS
        emojiAtlas.loadRecentEmojis(listOf("🚀", "🔥", "🚀", " "))
        assertEquals(listOf("🚀", "🔥"), emojiAtlas.recentEmojis)

        // CTRL_SYMBOLS navigates to PAGE_2_EXT_SYM and CTRL_ENTER triggers onEnterTap
        val ic = mockk<InputConnection>(relaxed = true)
        var switchedPage: KeyboardPage? = null
        var enterCalled = false
        EmojiActionDispatcher.handleEmojiControl(
            controlIndex = EmojiAtlas.CTRL_SYMBOLS,
            ic = ic,
            hasActiveComposing = false,
            onSwitchToPage = { switchedPage = it },
            onCommitActiveCandidate = {},
            onDeleteTap = {}
        )
        assertEquals(KeyboardPage.PAGE_2_EXT_SYM, switchedPage)

        EmojiActionDispatcher.handleEmojiControl(
            controlIndex = EmojiAtlas.CTRL_ENTER,
            ic = ic,
            hasActiveComposing = false,
            onSwitchToPage = {},
            onCommitActiveCandidate = {},
            onDeleteTap = {},
            onEnterTap = { enterCalled = true }
        )
        assertTrue(enterCalled)
    }

    @Test
    fun testEmojiTabScrollPersistenceAndIncognitoGuard() {
        val keyAtlas = KeyAtlas()
        keyAtlas.computeGeometry(1080f, 780f, 3f)
        keyAtlas.updatePageLayout(KeyboardPage.PAGE_4_EMOJI)
        val emojiAtlas = keyAtlas.emojiAtlas
        emojiAtlas.activeCategoryIndex = 1 // Smileys

        val listener = object : TouchGestureListener {
            override fun onKeyTap(key: KeyInfo, touchX: Float, touchY: Float) {}
            override fun onKeyFlick(key: KeyInfo, direction: FlickDirection) {}
            override fun onKeyLongPress(key: KeyInfo) {}
            override fun onSpaceScrub(steps: Int) {}
            override fun onPillTap() {}
            override fun onCandidateTap(index: Int) {}
            override fun onStripScroll(newScrollOffset: Float) {}
            override fun onTouchStateChanged(activeKeyId: Int?) {}
        }
        val tracker = TouchGestureTracker(keyAtlas, listener)
        val t0 = 1000L

        // Scroll Smileys down
        tracker.onTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 500f, 450f, 0)) { null }
        tracker.onTouchEvent(MotionEvent.obtain(t0, t0 + 50, MotionEvent.ACTION_MOVE, 500f, 250f, 0)) { null }
        tracker.onTouchEvent(MotionEvent.obtain(t0, t0 + 80, MotionEvent.ACTION_UP, 500f, 250f, 0)) { null }
        val savedSmileysScroll = tracker.emojiScrollOffset
        assertTrue(savedSmileysScroll < 0f)

        // Switch to Emoticons tab and back -> Smileys scroll is restored
        emojiAtlas.activeCategoryIndex = EmojiAtlas.EMOTICONS_TAB_INDEX
        tracker.emojiGestureTracker.restoreTabScroll(EmojiAtlas.EMOTICONS_TAB_INDEX, emojiAtlas)
        assertEquals(0f, tracker.emojiScrollOffset, 0.01f)
        emojiAtlas.activeCategoryIndex = 1
        tracker.emojiGestureTracker.restoreTabScroll(1, emojiAtlas)
        assertEquals(savedSmileysScroll, tracker.emojiScrollOffset, 0.01f)

        // Incognito mode does not mutate recents
        val beforeRecent = emojiAtlas.recentEmojis.toList()
        tracker.emojiGestureTracker.isIncognitoMode = true
        tracker.onTouchEvent(MotionEvent.obtain(t0 + 200, t0 + 200, MotionEvent.ACTION_DOWN, 50f, 150f, 0)) { null }
        tracker.onTouchEvent(MotionEvent.obtain(t0 + 200, t0 + 240, MotionEvent.ACTION_UP, 50f, 150f, 0)) { null }
        assertEquals(beforeRecent, emojiAtlas.recentEmojis)
    }

    @Test
    fun testEmojiTalkBackExposesTabsGridAndControls() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val view = T9KeyboardView(context)
        view.layout(0, 0, 1080, 780)
        view.keyAtlas.updatePageLayout(KeyboardPage.PAGE_4_EMOJI)

        val helper = KeyboardAccessibilityHelper(
            host = view,
            keyAtlas = view.keyAtlas,
            isT9Mode = { true },
            onKeyClick = {},
            onPillClick = {},
            onPanelKeyClick = {}
        )
        val ids = mutableListOf<Int>()
        helper.collectVisibleVirtualViews(ids)
        assertEquals(8, ids.count { it in KeyboardAccessibilityHelper.EMOJI_TAB_ID_BASE until KeyboardAccessibilityHelper.EMOJI_CTRL_ID_BASE })
        assertEquals(5, ids.count { it in KeyboardAccessibilityHelper.EMOJI_CTRL_ID_BASE until KeyboardAccessibilityHelper.EMOJI_GRID_ID_BASE })
        assertTrue(ids.count { it >= KeyboardAccessibilityHelper.EMOJI_GRID_ID_BASE } >= 18)
    }

    @Test
    fun testSettingsObserverPersistsRecentEmojisAndLastTab() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
        val observer = com.opent9.keyboard.settings.SettingsObserver(context)
        observer.saveRecentEmojis(listOf("🔥", "¯\\_(ツ)_/¯", "😀"))
        observer.saveLastEmojiTab(7)
        assertEquals(listOf("🔥", "¯\\_(ツ)_/¯", "😀"), observer.getRecentEmojis())
        assertEquals(7, observer.getLastEmojiTab())
    }
}
