package com.opent9.keyboard

import android.content.Context
import android.view.inputmethod.InputConnection
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.opent9.keyboard.settings.SettingsObserver
import com.opent9.keyboard.ui.KeyAtlas
import com.opent9.keyboard.ui.KeyboardAccessibilityHelper
import com.opent9.keyboard.ui.KeyboardDimensionCalculator
import com.opent9.keyboard.ui.KeyboardPage
import com.opent9.keyboard.ui.LandscapePanelAction
import com.opent9.keyboard.ui.LandscapePanelDock
import com.opent9.keyboard.ui.T9KeyboardView
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PortraitMiddleModeTest {

    @Test
    fun testPortraitMiddleDimensionSpec() {
        val spec = KeyboardDimensionCalculator.calculateLandscapeLayoutSpec(
            width = 1080,
            density = 3f,
            isLandscape = false,
            oneHandedMode = 3,
            landscapeLayoutMode = "left"
        )
        assertEquals(118.8f, spec.offsetX, 0.01f)
        assertEquals(842.4f, spec.contentWidth, 0.01f)
        assertEquals(LandscapePanelDock.PORTRAIT_MIDDLE, spec.panelDock)
    }

    @Test
    fun testLandscapeIgnoresOneHandedMiddle() {
        val spec = KeyboardDimensionCalculator.calculateLandscapeLayoutSpec(
            width = 2400,
            density = 3f,
            isLandscape = true,
            oneHandedMode = 3,
            landscapeLayoutMode = "right"
        )
        assertEquals(LandscapePanelDock.RIGHT, spec.panelDock)
    }

    @Test
    fun testMiddleGutterHas10KeysWithDoubleQuoteAtBottomRight() {
        val atlas = KeyAtlas()
        atlas.computeGeometry(
            width = 1080f,
            height = 780f,
            density = 3f,
            offsetX = 118.8f,
            contentWidth = 842.4f,
            landscapePanelDock = LandscapePanelDock.PORTRAIT_MIDDLE
        )
        atlas.updatePageLayout(KeyboardPage.PAGE_0_TEXT)

        val layout = atlas.landscapePanelLayout
        assertTrue(layout.isActive)
        assertEquals(LandscapePanelDock.PORTRAIT_MIDDLE, layout.dock)
        assertEquals(10, layout.activeKeyCount)

        // Strip corners
        val stripLeft = layout.getKey(0)
        val stripRight = layout.getKey(1)
        assertEquals(LandscapePanelAction.SWAP_SIDE, stripLeft.action)
        assertEquals("⇄", stripLeft.label)
        assertEquals(LandscapePanelAction.HIDE_IME, stripRight.action)
        assertEquals("⌄", stripRight.label)

        // Left rail: , . ? !
        val leftExpected = listOf(",", ".", "?", "!")
        for (i in leftExpected.indices) {
            val k = layout.getKey(2 + i)
            assertEquals(LandscapePanelAction.COMMIT_TEXT, k.action)
            assertEquals(leftExpected[i], k.label)
        }

        // Right rail: @ - / "
        val rightExpected = listOf("@", "-", "/", "\"")
        for (i in rightExpected.indices) {
            val k = layout.getKey(6 + i)
            assertEquals(LandscapePanelAction.COMMIT_TEXT, k.action)
            assertEquals(rightExpected[i], k.label)
        }
    }

    @Test
    fun testNoTouchBleedIntoT9EdgeKeys() {
        val atlas = KeyAtlas()
        atlas.computeGeometry(
            width = 1080f,
            height = 780f,
            density = 3f,
            offsetX = 118.8f,
            contentWidth = 842.4f,
            landscapePanelDock = LandscapePanelDock.PORTRAIT_MIDDLE
        )
        atlas.updatePageLayout(KeyboardPage.PAGE_0_TEXT)

        val leftBoundaryX = 118.3f
        val rightBoundaryX = 961.7f
        val row0CenterY = atlas.stripHeight + (atlas.rowHeight / 2f)

        // Edge touches inside gutters must resolve to gutter keys, NOT T9 keys
        assertEquals(",", atlas.findLandscapePanelKeyAt(leftBoundaryX, row0CenterY)?.label)
        assertNull(atlas.findKeyAt(leftBoundaryX, row0CenterY))

        assertEquals("@", atlas.findLandscapePanelKeyAt(rightBoundaryX, row0CenterY)?.label)
        assertNull(atlas.findKeyAt(rightBoundaryX, row0CenterY))

        // Inside T9 bounds must resolve to T9 keys, NOT gutter keys
        assertNull(atlas.findLandscapePanelKeyAt(119.5f, row0CenterY))
        assertNotNull(atlas.findKeyAt(119.5f, row0CenterY))
        assertNull(atlas.findLandscapePanelKeyAt(960.5f, row0CenterY))
        assertNotNull(atlas.findKeyAt(960.5f, row0CenterY))

        // Tight horizontal cancel check when sliding from gutter key into T9 keypad
        val commaKey = atlas.landscapePanelLayout.getKey(2)
        assertFalse(atlas.landscapePanelLayout.isTouchInsideKey(commaKey, 118.8f + 3f * 3f, row0CenterY))
    }

    @Test
    fun testPage1To4ExpandFullWidthAndHideMiddlePanel() {
        val atlas = KeyAtlas()
        atlas.computeGeometry(
            width = 1080f,
            height = 780f,
            density = 3f,
            offsetX = 118.8f,
            contentWidth = 842.4f,
            landscapePanelDock = LandscapePanelDock.PORTRAIT_MIDDLE
        )

        val hiddenPages = listOf(
            KeyboardPage.PAGE_1_NUM_SYM,
            KeyboardPage.PAGE_2_EXT_SYM,
            KeyboardPage.PAGE_3_EXT_SYM_ALT,
            KeyboardPage.PAGE_4_EMOJI
        )
        for (page in hiddenPages) {
            atlas.updatePageLayout(page)
            assertFalse("Panel must be hidden on $page", atlas.landscapePanelLayout.isVisibleOnPage(page))
            assertNull("findLandscapePanelKeyAt must return null on $page", atlas.findLandscapePanelKeyAt(40f, 300f))
        }

        // Page 1 must span full width (outer margin 3dp = 9px from left edge)
        atlas.updatePageLayout(KeyboardPage.PAGE_1_NUM_SYM)
        assertEquals(9f, atlas.page1ScrollContainerBounds.left, 0.5f)
        val enterKey = atlas.page1Keys.first { it.primaryLabel == "↵" }
        assertEquals(1071f, enterKey.bounds.right, 0.5f)
    }

    @Test
    fun testCommitTextFinalizesComposingAndCommitsDoubleQuote() {
        val ic = mockk<InputConnection>(relaxed = true)
        var committedCandidate = false
        var multiTapCommitted = false
        var multiTapFlushed = false
        var autoCapsUpdated: Boolean? = null

        LandscapePanelActionHandler.handleAction(
            action = LandscapePanelAction.COMMIT_TEXT,
            ic = ic,
            hasActiveComposing = true,
            commitActiveCandidate = { committedCandidate = true },
            commitMultiTapActive = { multiTapCommitted = true },
            flushMultiTapWord = { multiTapFlushed = true },
            updateAutoCaps = { autoCapsUpdated = it },
            onSwapSide = {},
            onSwitchToPage = {},
            onHideKeyboard = {},
            commitText = "\""
        )

        assertTrue(committedCandidate)
        assertTrue(multiTapCommitted)
        assertTrue(multiTapFlushed)
        assertEquals(false, autoCapsUpdated)
        verifyOrder {
            ic.commitText("\"", 1)
        }
        verify(exactly = 1) { ic.commitText("\"", 1) }
    }

    @Test
    fun testSwapOneHandedModeCyclesWithoutTouchingLandscapeMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit()
            .putString("one_handed_mode", "3")
            .putString("landscape_layout_mode", "right")
            .commit()

        val observer = SettingsObserver(
            context = context,
            onBilingualSync = {},
            onConfigSync = { _, _, _, _, _, _ -> }
        )

        observer.swapOneHandedMode()
        assertEquals(2, observer.getOneHandedMode())
        assertEquals("right", observer.getLandscapeLayoutMode())

        observer.swapOneHandedMode()
        assertEquals(1, observer.getOneHandedMode())
        assertEquals("right", observer.getLandscapeLayoutMode())

        observer.swapOneHandedMode()
        assertEquals(0, observer.getOneHandedMode())
        assertEquals("right", observer.getLandscapeLayoutMode())

        observer.swapOneHandedMode()
        assertEquals(3, observer.getOneHandedMode())
        assertEquals("right", observer.getLandscapeLayoutMode())
    }

    @Test
    fun testAccessibilityExposesAllMiddlePanelKeysWithDescriptions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().putString("one_handed_mode", "3").commit()

        val view = T9KeyboardView(context)
        view.settingsObserver = SettingsObserver(
            context = context,
            onBilingualSync = {},
            onConfigSync = { _, _, _, _, _, _ -> }
        )
        view.layout(0, 0, 1080, 780)
        view.keyAtlas.updatePageLayout(KeyboardPage.PAGE_0_TEXT)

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
        val panelIds = ids.filter { it >= KeyboardAccessibilityHelper.PANEL_ID_BASE && it < KeyboardAccessibilityHelper.EMOJI_TAB_ID_BASE }
        assertEquals(10, panelIds.size)

        val quoteNode = AccessibilityNodeInfoCompat.obtain()
        helper.populateNodeForTest(KeyboardAccessibilityHelper.PANEL_ID_BASE + 9, quoteNode)
        assertEquals("Quotation mark", quoteNode.contentDescription.toString())

        val swapNode = AccessibilityNodeInfoCompat.obtain()
        helper.populateNodeForTest(KeyboardAccessibilityHelper.PANEL_ID_BASE + 0, swapNode)
        assertEquals("Switch one-handed mode", swapNode.contentDescription.toString())

        // On Page 1, zero Middle panel nodes should be exposed
        view.keyAtlas.updatePageLayout(KeyboardPage.PAGE_1_NUM_SYM)
        val page1Ids = mutableListOf<Int>()
        helper.collectVisibleVirtualViews(page1Ids)
        assertTrue(page1Ids.none { it >= KeyboardAccessibilityHelper.PANEL_ID_BASE && it < KeyboardAccessibilityHelper.EMOJI_TAB_ID_BASE })
    }

    @Test
    fun testPortraitLeftAndRightExposeStripSwapAndHideKeysInEmptyGutter() {
        val atlas = KeyAtlas()

        // Left-Handed (85% left, 15% right empty gutter)
        atlas.computeGeometry(
            width = 1080f,
            height = 780f,
            density = 3f,
            offsetX = 0f,
            contentWidth = 1080f * 0.85f,
            landscapePanelDock = LandscapePanelDock.PORTRAIT_LEFT
        )
        atlas.updatePageLayout(KeyboardPage.PAGE_0_TEXT)

        assertTrue(atlas.isLandscapePanelActive)
        assertEquals(2, atlas.landscapePanelLayout.activeKeyCount)
        val leftSwap = atlas.landscapePanelLayout.getKey(0)
        val leftHide = atlas.landscapePanelLayout.getKey(1)
        assertEquals(LandscapePanelAction.SWAP_SIDE, leftSwap.action)
        assertEquals("⇄", leftSwap.label)
        assertEquals(LandscapePanelAction.HIDE_IME, leftHide.action)
        assertEquals("⌄", leftHide.label)
        assertTrue(leftSwap.bounds.left >= atlas.stripBounds.right)
        assertTrue(leftHide.bounds.right <= 1080f)
        assertTrue(leftSwap.bounds.bottom <= atlas.stripHeight)
        assertTrue(leftHide.bounds.bottom <= atlas.stripHeight)
        assertNull(atlas.findLandscapePanelKeyAt(atlas.stripBounds.right + 10f, atlas.stripHeight + 50f))
        atlas.updatePageLayout(KeyboardPage.PAGE_1_NUM_SYM)
        assertFalse(atlas.landscapePanelLayout.isVisibleOnPage(KeyboardPage.PAGE_1_NUM_SYM))

        // Right-Handed (15% left empty gutter, 85% right)
        atlas.computeGeometry(
            width = 1080f,
            height = 780f,
            density = 3f,
            offsetX = 1080f * 0.15f,
            contentWidth = 1080f * 0.85f,
            landscapePanelDock = LandscapePanelDock.PORTRAIT_RIGHT
        )
        atlas.updatePageLayout(KeyboardPage.PAGE_0_TEXT)

        assertTrue(atlas.isLandscapePanelActive)
        assertEquals(2, atlas.landscapePanelLayout.activeKeyCount)
        val rightSwap = atlas.landscapePanelLayout.getKey(0)
        val rightHide = atlas.landscapePanelLayout.getKey(1)
        assertEquals(LandscapePanelAction.SWAP_SIDE, rightSwap.action)
        assertEquals("⇄", rightSwap.label)
        assertEquals(LandscapePanelAction.HIDE_IME, rightHide.action)
        assertEquals("⌄", rightHide.label)
        assertTrue(rightSwap.bounds.left >= 0f)
        assertTrue(rightHide.bounds.right <= atlas.stripBounds.left)
        assertTrue(rightSwap.bounds.bottom <= atlas.stripHeight)
        assertTrue(rightHide.bounds.bottom <= atlas.stripHeight)
        assertNull(atlas.findLandscapePanelKeyAt(10f, atlas.stripHeight + 50f))
        atlas.updatePageLayout(KeyboardPage.PAGE_1_NUM_SYM)
        assertFalse(atlas.landscapePanelLayout.isVisibleOnPage(KeyboardPage.PAGE_1_NUM_SYM))
    }
}
