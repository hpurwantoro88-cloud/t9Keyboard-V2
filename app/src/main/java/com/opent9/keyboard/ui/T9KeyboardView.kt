package com.opent9.keyboard.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import com.opent9.keyboard.jni.NativeEngineBridge
import com.opent9.keyboard.settings.SettingsObserver

open class T9KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), TouchGestureListener {

    val keyAtlas = KeyAtlas()
    val emojiAtlas: EmojiAtlas get() = keyAtlas.emojiAtlas
    val gestureTracker = TouchGestureTracker(keyAtlas, this)
    val feedbackManager = KeyboardFeedbackManager(context) { settingsObserver }

    // Pre-allocated Paints (Zero allocations in onDraw)
    private val backgroundPaint = KeyboardPaintFactory.createFillPaint(Color.parseColor("#121214"), antiAlias = false)
    private val keyBackgroundPaint = KeyboardPaintFactory.createFillPaint(Color.parseColor("#1E1E22"))
    private val keyPressedPaint = KeyboardPaintFactory.createFillPaint(Color.parseColor("#34343C"))
    private val keyBorderPaint = KeyboardPaintFactory.createStrokePaint(1.5f, Color.parseColor("#28282E"))
    private val primaryTextPaint = KeyboardPaintFactory.createTextPaint(42f, Paint.Align.CENTER, color = Color.parseColor("#E0E0E6"))
    private val subTextPaint = KeyboardPaintFactory.createTextPaint(24f, Paint.Align.CENTER, color = Color.parseColor("#8E8E98"))
    private val keyCornerSubTextPaint = KeyboardPaintFactory.createTextPaint(20f, Paint.Align.RIGHT, color = Color.parseColor("#8E8E98"))
    private val dualSymTextPaint = KeyboardPaintFactory.createTextPaint(34f, Paint.Align.CENTER, color = Color.parseColor("#E0E0E6"))
    private val stripBackgroundPaint = KeyboardPaintFactory.createFillPaint(Color.parseColor("#18181C"), antiAlias = false)
    private val pillPaint = KeyboardPaintFactory.createFillPaint(Color.parseColor("#2A2A32"))
    private val pillTextPaint = KeyboardPaintFactory.createTextPaint(28f, Paint.Align.CENTER, isBold = true, color = Color.parseColor("#00E5FF"))
    private val candidateTextPaint = KeyboardPaintFactory.createTextPaint(34f, Paint.Align.CENTER, color = Color.parseColor("#FFFFFF"))
    private val candidatePrefixPaint = KeyboardPaintFactory.createTextPaint(34f, Paint.Align.CENTER, isBold = false, color = Color.parseColor("#00E5FF")).apply {
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val candidateUnderlinePaint = KeyboardPaintFactory.createStrokePaint(2f * resources.displayMetrics.density, Color.parseColor("#00E5FF"), roundCap = true)
    private val dividerPaint = KeyboardPaintFactory.createStrokePaint(2f, Color.parseColor("#2E2E38"))
    private val indicatorGlowPaint = KeyboardPaintFactory.createFillPaint(Color.parseColor("#00E5FF"))
    private val iconPaint = KeyboardPaintFactory.createStrokePaint(4f, Color.parseColor("#E0E0E6"), roundCap = true)
    private val iconFillPaint = KeyboardPaintFactory.createFillPaint(Color.parseColor("#E0E0E6"))
    private val page1KeyActionPaint = KeyboardPaintFactory.createFillPaint(Color.parseColor("#25252C"))
    private val page1DigitTextPaint = KeyboardPaintFactory.createTextPaint(42f, Paint.Align.CENTER, color = Color.parseColor("#E0E0E6"))
    private val page1OpTextPaint = KeyboardPaintFactory.createTextPaint(32f, Paint.Align.CENTER, color = Color.parseColor("#E0E0E6"))
    private val page1SymTextPaint = KeyboardPaintFactory.createTextPaint(34f, Paint.Align.CENTER, color = Color.parseColor("#E0E0E6"))
    private val page1SmallTextPaint = KeyboardPaintFactory.createTextPaint(28f, Paint.Align.CENTER, isBold = true, color = Color.parseColor("#E0E0E6"))
    private val emojiGlyphPaint = KeyboardPaintFactory.createTextPaint(64f, Paint.Align.CENTER, color = Color.parseColor("#E0E0E6"))
    private val emoticonTextPaint = KeyboardPaintFactory.createTextPaint(42f, Paint.Align.CENTER, isBold = true, color = Color.parseColor("#00E5FF"))
    private val emojiTabTextPaint = KeyboardPaintFactory.createTextPaint(42f, Paint.Align.CENTER, color = Color.parseColor("#E0E0E6"))

    // Dedicated page renderers (Zero allocations in onDraw)
    private val suggestionStripRenderer = SuggestionStripRenderer(
        stripBackgroundPaint = stripBackgroundPaint,
        pillPaint = pillPaint,
        pillTextPaint = pillTextPaint,
        candidateTextPaint = candidateTextPaint,
        candidatePrefixPaint = candidatePrefixPaint,
        dividerPaint = dividerPaint,
        keyBackgroundPaint = keyBackgroundPaint,
        keyBorderPaint = keyBorderPaint,
        subTextPaint = subTextPaint,
        candidateUnderlinePaint = candidateUnderlinePaint
    )
    private val emojiPageRenderer = EmojiPageRenderer(
        pillPaint = pillPaint,
        keyPressedPaint = keyPressedPaint,
        keyBackgroundPaint = keyBackgroundPaint,
        subTextPaint = subTextPaint,
        emojiGlyphPaint = emojiGlyphPaint,
        emoticonTextPaint = emoticonTextPaint,
        emojiTabTextPaint = emojiTabTextPaint,
        indicatorGlowPaint = indicatorGlowPaint,
        stripBackgroundPaint = stripBackgroundPaint,
        actionKeyPaint = page1KeyActionPaint,
        keyBorderPaint = keyBorderPaint,
        dividerPaint = dividerPaint,
        iconPaint = iconPaint,
        iconFillPaint = iconFillPaint,
        backgroundColorProvider = { currentColors.background }
    )
    private val page1NumSymRenderer = Page1NumSymRenderer(
        backgroundPaint = backgroundPaint,
        page1KeyActionPaint = page1KeyActionPaint,
        keyBorderPaint = keyBorderPaint,
        keyPressedPaint = keyPressedPaint,
        keyBackgroundPaint = keyBackgroundPaint,
        page1OpTextPaint = page1OpTextPaint,
        page1DigitTextPaint = page1DigitTextPaint,
        page1SmallTextPaint = page1SmallTextPaint,
        page1SymTextPaint = page1SymTextPaint,
        iconPaint = iconPaint,
        iconFillPaint = iconFillPaint
    )
    private val page0KeypadRenderer = Page0KeypadRenderer(
        keyBackgroundPaint = keyBackgroundPaint,
        keyPressedPaint = keyPressedPaint,
        keyBorderPaint = keyBorderPaint,
        primaryTextPaint = primaryTextPaint,
        keyCornerSubTextPaint = keyCornerSubTextPaint,
        dualSymTextPaint = dualSymTextPaint,
        indicatorGlowPaint = indicatorGlowPaint,
        iconPaint = iconPaint,
        iconFillPaint = iconFillPaint
    )
    private val page23SymbolsRenderer = Page23SymbolsRenderer(
        backgroundPaint = backgroundPaint,
        actionKeyPaint = page1KeyActionPaint,
        keyBorderPaint = keyBorderPaint,
        keyPressedPaint = keyPressedPaint,
        keyBackgroundPaint = keyBackgroundPaint,
        textPaint = page1DigitTextPaint,
        subTextPaint = subTextPaint,
        iconPaint = iconPaint,
        iconFillPaint = iconFillPaint
    )
    private val landscapePanelRenderer = LandscapePanelRenderer(
        stripBackgroundPaint = stripBackgroundPaint,
        dividerPaint = dividerPaint,
        actionKeyPaint = page1KeyActionPaint,
        keyPressedPaint = keyPressedPaint,
        keyBorderPaint = keyBorderPaint,
        primaryTextPaint = primaryTextPaint,
        smallTextPaint = page1SmallTextPaint,
        iconPaint = iconPaint
    )


    // Key coordinates pre-allocated arrays
    private val candidateItemLeft = FloatArray(16)
    private val candidateItemRight = FloatArray(16)
    private val candidateItemWidth = FloatArray(16)
    private val candidateTextWidth = FloatArray(16)
    private val candidateVisualOrder = IntArray(16)
    private val candidateScrollBounds = CandidateMeasurementHelper.ScrollBounds()

    // Keyboard state
    var isT9Mode: Boolean = true
        private set
    var activeLanguage: String = "ID"
        private set
    var shiftState: Int = 0 // 0=Lower, 1=Title, 2=Upper
        private set
    var imeAction: Int = EditorInfo.IME_ACTION_UNSPECIFIED
        private set
    var activeKeyId: Int? = null
        private set
    var activeEmojiTabIndex: Int? = null
        private set
    var activeEmojiGridIndex: Int? = null
        private set
    var activeEmojiControlIndex: Int? = null
        private set
    var activeLandscapePanelKeyId: Int? = null
        private set

    // Candidate list (reusable)
    private val candidates = ArrayList<String>(16)

    // Listener callbacks to IME Service
    var onKeyTapAction: ((KeyInfo, Float, Float) -> Unit)? = null
    var onKeyFlickAction: ((KeyInfo, FlickDirection) -> Unit)? = null
    var onKeyLongPressAction: ((KeyInfo) -> Unit)? = null
    var onKeyDeleteRepeatAction: ((Boolean) -> Unit)? = null
    var onSpaceScrubAction: ((Int) -> Unit)? = null
    var onPillTapAction: (() -> Unit)? = null
    var onCandidateTapAction: ((Int) -> Unit)? = null
    var onCandidateLongPressAction: ((Int, String) -> Unit)? = null
    var onOpenSettingsAction: (() -> Unit)? = null
    var onEmojiSelectedAction: ((String) -> Unit)? = null
    var onEmojiControlAction: ((Int) -> Unit)? = null
    var onEmojiDelFlickAction: ((FlickDirection) -> Unit)? = null
    var onEmojiTabChangedAction: ((Int) -> Unit)? = null
    var onLandscapePanelAction: ((LandscapePanelAction) -> Unit)? = null
    var onLandscapePanelKeyAction: ((LandscapePanelKey) -> Unit)? = null

    var isDarkMode: Boolean = true
        private set
    var currentColors: KeyboardColors = KeyboardTheme.DARK
        private set

    var settingsObserver: SettingsObserver? = null
        set(value) {
            field = value
            value?.let {
                applyScrubSettings(it)
                emojiAtlas.loadRecentEmojis(it.getRecentEmojis())
                emojiAtlas.activeCategoryIndex = it.getLastEmojiTab(EmojiAtlas.DEFAULT_ACTIVE_TAB)
                    .coerceIn(0, emojiAtlas.categories.size - 1)
            }
            updateThemeFromConfiguration(resources.configuration)
        }

    private val accessibilityHelper = KeyboardAccessibilityHelper(
        host = this,
        keyAtlas = keyAtlas,
        isT9Mode = { isT9Mode },
        onKeyClick = { key -> onKeyTap(key, key.centerX, key.centerY) },
        onPillClick = { onPillTap() },
        onPanelKeyClick = { panelKey -> onLandscapePanelKeyTap(panelKey) },
        getEmojiScrollOffset = { gestureTracker.emojiScrollOffset },
        onEmojiTabClick = { idx -> onEmojiCategoryTap(idx) },
        onEmojiItemClick = { item ->
            if (!gestureTracker.emojiGestureTracker.isIncognitoMode) {
                emojiAtlas.recordRecentEmoji(item)
            }
            onEmojiTap(item)
        },
        onEmojiControlClick = { idx -> onEmojiControlTap(idx) }
    )

    init {
        isHapticFeedbackEnabled = true
        gestureTracker.emojiGestureTracker.attachContext(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            emojiAtlas.filterUnsupportedGlyphs { glyph -> emojiGlyphPaint.hasGlyph(glyph) }
        }
        androidx.core.view.ViewCompat.setAccessibilityDelegate(this, accessibilityHelper)
        updateThemeFromConfiguration(resources.configuration)
    }

    fun setIncognitoMode(incognito: Boolean) {
        gestureTracker.emojiGestureTracker.isIncognitoMode = incognito
    }

    fun applyScrubSettings(observer: SettingsObserver) {
        gestureTracker.isSpaceScrubEnabled = observer.isSpaceScrubbingEnabled()
        gestureTracker.spaceScrubRequireHold = observer.isSpaceScrubbingHoldRequired()
        gestureTracker.scrubActivationDistanceDp = when (observer.getSpaceScrubbingSensitivity()) {
            "low" -> 30f
            "high" -> 14f
            else -> 22f
        }
    }

    fun applyTheme(colors: KeyboardColors) {
        currentColors = colors
        isDarkMode = colors.isDark

        KeyboardThemeApplier.applyThemeColors(
            colors = colors,
            backgroundPaint = backgroundPaint,
            keyBackgroundPaint = keyBackgroundPaint,
            keyPressedPaint = keyPressedPaint,
            keyBorderPaint = keyBorderPaint,
            primaryTextPaint = primaryTextPaint,
            subTextPaint = subTextPaint,
            keyCornerSubTextPaint = keyCornerSubTextPaint,
            dualSymTextPaint = dualSymTextPaint,
            stripBackgroundPaint = stripBackgroundPaint,
            pillPaint = pillPaint,
            pillTextPaint = pillTextPaint,
            candidateTextPaint = candidateTextPaint,
            candidatePrefixPaint = candidatePrefixPaint,
            dividerPaint = dividerPaint,
            indicatorGlowPaint = indicatorGlowPaint,
            iconPaint = iconPaint,
            iconFillPaint = iconFillPaint,
            page1KeyActionPaint = page1KeyActionPaint,
            page1DigitTextPaint = page1DigitTextPaint,
            page1OpTextPaint = page1OpTextPaint,
            page1SymTextPaint = page1SymTextPaint,
            page1SmallTextPaint = page1SmallTextPaint,
            emojiGlyphPaint = emojiGlyphPaint,
            emoticonTextPaint = emoticonTextPaint,
            emojiTabTextPaint = emojiTabTextPaint,
            candidateUnderlinePaint = candidateUnderlinePaint
        )

        emojiPageRenderer.invalidateCaches()
        invalidate()
    }

    fun updateThemeFromConfiguration(config: Configuration = resources.configuration) {
        val themeMode = settingsObserver?.getAppTheme() ?: "system"
        val resolved = KeyboardTheme.resolveColors(config, themeMode)
        applyTheme(resolved)
    }

    public override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateThemeFromConfiguration(newConfig)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val prefHeightDp = settingsObserver?.getKeyboardHeightDp() ?: 260
        val targetHeight = KeyboardDimensionCalculator.calculateTargetHeight(
            displayMetrics = resources.displayMetrics,
            config = resources.configuration,
            prefHeightDp = prefHeightDp
        )
        setMeasuredDimension(width, targetHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        reloadLayoutConfiguration()
    }

    fun reloadLayoutConfiguration() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        val displayMetrics = resources.displayMetrics
        val density = displayMetrics.density

        val oneHandedMode = settingsObserver?.getOneHandedMode() ?: 0
        val landscapeLayoutMode = settingsObserver?.getLandscapeLayoutMode() ?: "left"
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val layoutSpec = KeyboardDimensionCalculator.calculateLandscapeLayoutSpec(
            width = w,
            density = density,
            isLandscape = isLandscape,
            oneHandedMode = oneHandedMode,
            landscapeLayoutMode = landscapeLayoutMode
        )
        settingsObserver?.let { observer ->
            applyScrubSettings(observer)
            keyAtlas.setLayoutOrder(observer.getKeyboardLayoutOrder())
        }

        keyAtlas.computeGeometry(
            width = w.toFloat(),
            height = h.toFloat(),
            density = density,
            offsetX = layoutSpec.offsetX,
            contentWidth = layoutSpec.contentWidth,
            landscapePanelDock = layoutSpec.panelDock
        )
        settingsObserver?.getLongPressDelay()?.let {
            gestureTracker.longPressTimeoutMs = it
        }
        applyDynamicDimensions()

        // Pass key centers to native spatial scorer
        for (i in 0 until 16) {
            val key = keyAtlas.keys[i]
            if (key.digitValue >= 0) {
                NativeEngineBridge.updateKeyGeometry(key.digitValue, key.centerX, key.centerY)
            }
        }
        recomputeCandidateLayout()
        gestureTracker.resetScroll(
            gestureTracker.stripScrollOffset.coerceIn(
                candidateScrollBounds.minScroll,
                candidateScrollBounds.maxScroll
            )
        )
        invalidate()
    }

    fun applyDynamicDimensions() {
        val candSp = settingsObserver?.getCandidateFontSizeSp()?.toFloat() ?: 16f
        KeyboardDimensionCalculator.applyDynamicTypography(
            displayMetrics = resources.displayMetrics,
            config = resources.configuration,
            rowHeight = keyAtlas.rowHeight,
            stripHeight = keyAtlas.stripHeight,
            p1ContainerHeight = keyAtlas.page1ScrollContainerBounds.height(),
            candFontSizeSp = candSp,
            primaryTextPaint = primaryTextPaint,
            subTextPaint = subTextPaint,
            keyCornerSubTextPaint = keyCornerSubTextPaint,
            dualSymTextPaint = dualSymTextPaint,
            pillTextPaint = pillTextPaint,
            candidateTextPaint = candidateTextPaint,
            candidatePrefixPaint = candidatePrefixPaint,
            keyBorderPaint = keyBorderPaint,
            dividerPaint = dividerPaint,
            iconPaint = iconPaint,
            page1DigitTextPaint = page1DigitTextPaint,
            page1OpTextPaint = page1OpTextPaint,
            page1SymTextPaint = page1SymTextPaint,
            page1SmallTextPaint = page1SmallTextPaint,
            emojiGlyphPaint = emojiGlyphPaint,
            emoticonTextPaint = emoticonTextPaint,
            emojiTabTextPaint = emojiTabTextPaint
        )
    }

    fun setT9Mode(enabled: Boolean) {
        isT9Mode = enabled
        invalidate()
    }

    fun setLanguage(lang: String) {
        activeLanguage = lang
        keyAtlas.keys[13].primaryLabel = lang
        invalidate()
    }

    fun setShiftState(state: Int) {
        shiftState = state
        val shiftKey = keyAtlas.keys[7]
        shiftKey.primaryLabel = when (state) {
            1 -> "⬆"
            2 -> "⇪"
            else -> "⇧"
        }
        recomputeCandidateLayout()
        gestureTracker.resetScroll(
            gestureTracker.stripScrollOffset.coerceIn(
                candidateScrollBounds.minScroll,
                candidateScrollBounds.maxScroll
            )
        )
        invalidate()
    }

    fun setImeAction(action: Int) {
        imeAction = action
        invalidate()
    }

    fun updateCandidates(list: List<String>, isIdlePrediction: Boolean = false) {
        this.isIdlePrediction = isIdlePrediction
        candidates.clear()
        candidates.addAll(list)
        recomputeCandidateLayout()
        gestureTracker.resetScroll(candidateScrollBounds.initialScroll)
        invalidate()
    }

    var isIdlePrediction: Boolean = false
        private set

    var isWordCorrectionActive: Boolean = false

    private fun formatCandidateWord(raw: String): String {
        return CandidateMeasurementHelper.formatCandidateWord(raw, isWordCorrectionActive, shiftState)
    }

    val isUppercase: Boolean
        get() = when (shiftState) {
            2 -> true
            1 -> candidates.isEmpty() || isIdlePrediction
            else -> false
        }

    fun getDisplayLabel(key: KeyInfo): String {
        return CandidateMeasurementHelper.getDisplayLabel(key, shiftState, candidates.isEmpty(), isIdlePrediction)
    }

    private fun recomputeCandidateLayout() {
        CandidateMeasurementHelper.recomputeCandidateLayout(
            candidates = candidates,
            candidateTextPaint = candidateTextPaint,
            candidatePrefixPaint = candidatePrefixPaint,
            candidateViewportLeft = keyAtlas.candidateViewportBounds.left,
            candidateViewportWidth = keyAtlas.candidateViewportBounds.width(),
            density = resources.displayMetrics.density,
            candidateItemLeft = candidateItemLeft,
            candidateItemWidth = candidateItemWidth,
            candidateItemRight = candidateItemRight,
            candidateVisualOrder = candidateVisualOrder,
            isIdlePrediction = isIdlePrediction,
            outBounds = candidateScrollBounds,
            anchorCenterX = keyAtlas.stripBounds.centerX(),
            candidateTextWidth = candidateTextWidth,
            formatWord = { formatCandidateWord(it) }
        )
        gestureTracker.minStripScroll = candidateScrollBounds.minScroll
        gestureTracker.maxStripScroll = candidateScrollBounds.maxScroll
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)

        if (keyAtlas.currentPage == KeyboardPage.PAGE_4_EMOJI) {
            emojiPageRenderer.drawEmojiPage(
                canvas = canvas,
                emojiAtlas = emojiAtlas,
                emojiScrollOffset = gestureTracker.emojiScrollOffset,
                activeTabIndex = activeEmojiTabIndex,
                activeGridIndex = activeEmojiGridIndex,
                activeControlIndex = activeEmojiControlIndex,
                density = resources.displayMetrics.density,
                imeAction = imeAction
            )
            return
        }

        if (keyAtlas.currentPage == KeyboardPage.PAGE_1_NUM_SYM) {
            page1NumSymRenderer.drawPage1(
                canvas = canvas,
                width = width.toFloat(),
                height = height.toFloat(),
                keyAtlas = keyAtlas,
                columnScrollOffset = gestureTracker.page1ColumnScrollOffset,
                activeOperatorIndex = gestureTracker.activeOperatorIndex,
                activeKeyId = activeKeyId,
                imeAction = imeAction,
                density = resources.displayMetrics.density
            )
            if (keyAtlas.isLandscapePanelActive &&
                keyAtlas.landscapePanelLayout.isVisibleOnPage(keyAtlas.currentPage)
            ) {
                landscapePanelRenderer.drawPanel(
                    canvas = canvas,
                    layout = keyAtlas.landscapePanelLayout,
                    activePanelKeyId = activeLandscapePanelKeyId,
                    density = resources.displayMetrics.density
                )
            }
            return
        }

        if (keyAtlas.currentPage == KeyboardPage.PAGE_2_EXT_SYM) {
            page23SymbolsRenderer.drawSymbolsPage(
                canvas = canvas,
                width = width.toFloat(),
                height = height.toFloat(),
                keyAtlas = keyAtlas,
                keys = keyAtlas.page2Keys,
                activeKeyId = activeKeyId,
                imeAction = imeAction,
                activeLanguage = activeLanguage,
                density = resources.displayMetrics.density
            )
            return
        }

        if (keyAtlas.currentPage == KeyboardPage.PAGE_3_EXT_SYM_ALT) {
            page23SymbolsRenderer.drawSymbolsPage(
                canvas = canvas,
                width = width.toFloat(),
                height = height.toFloat(),
                keyAtlas = keyAtlas,
                keys = keyAtlas.page3Keys,
                activeKeyId = activeKeyId,
                imeAction = imeAction,
                activeLanguage = activeLanguage,
                density = resources.displayMetrics.density
            )
            return
        }

        // 1. Draw Suggestion Strip (40dp)
        suggestionStripRenderer.drawSuggestionStrip(

                canvas = canvas,
                keyAtlas = keyAtlas,
                scrollOffset = gestureTracker.stripScrollOffset,
                isT9Mode = isT9Mode,
                candidates = candidates,
                candidateItemLeft = candidateItemLeft,
                candidateItemRight = candidateItemRight,
                density = resources.displayMetrics.density,
                isIdlePrediction = isIdlePrediction,
                candidateVisualOrder = candidateVisualOrder,
                candidateTextWidth = candidateTextWidth,
                formatWord = { formatCandidateWord(it) }
            )

        // 2. Draw Keypad (4 rows x 4 columns)
        page0KeypadRenderer.drawKeypad(
            canvas = canvas,
            keyAtlas = keyAtlas,
            activeKeyId = activeKeyId,
            isT9Mode = isT9Mode,
            activeLanguage = activeLanguage,
            imeAction = imeAction,
            shiftState = shiftState,
            density = resources.displayMetrics.density,
            getDisplayLabel = { getDisplayLabel(it) }
        )

        // 3. Draw Landscape Utility / Edit Panel or Portrait Middle Quick Punctuation Rail (when active on current page)
        if (keyAtlas.isLandscapePanelActive &&
            keyAtlas.landscapePanelLayout.isVisibleOnPage(keyAtlas.currentPage)
        ) {
            landscapePanelRenderer.drawPanel(
                canvas = canvas,
                layout = keyAtlas.landscapePanelLayout,
                activePanelKeyId = activeLandscapePanelKeyId,
                density = resources.displayMetrics.density
            )
        }
    }



    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        if (accessibilityHelper.dispatchHoverEvent(event)) return true
        return super.dispatchHoverEvent(event)
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (accessibilityHelper.dispatchKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        accessibilityHelper.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        return gestureTracker.onTouchEvent(event) { touchX ->
            CandidateMeasurementHelper.hitTestCandidate(
                touchX = touchX,
                scrollOffset = gestureTracker.stripScrollOffset,
                count = candidates.size,
                viewportLeft = keyAtlas.candidateViewportBounds.left,
                viewportRight = keyAtlas.candidateViewportBounds.right,
                candidateItemLeft = candidateItemLeft,
                candidateItemRight = candidateItemRight,
                candidateTextWidth = candidateTextWidth,
                density = resources.displayMetrics.density
            )
        }
    }

    open fun playClickFeedback() {
        feedbackManager.playClickFeedback()
    }

    // TouchGestureListener callbacks
    override fun onKeyTap(key: KeyInfo, touchX: Float, touchY: Float) {
        playClickFeedback()
        onKeyTapAction?.invoke(key, touchX, touchY)
    }

    override fun onKeyFlick(key: KeyInfo, direction: FlickDirection) {
        playClickFeedback()
        onKeyFlickAction?.invoke(key, direction)
    }

    override fun onKeyLongPress(key: KeyInfo) {
        playClickFeedback()
        onKeyLongPressAction?.invoke(key)
    }

    override fun onKeyDeleteRepeat(isWordDelete: Boolean) {
        playClickFeedback()
        onKeyDeleteRepeatAction?.invoke(isWordDelete)
    }

    override fun onSpaceScrub(steps: Int) {
        playClickFeedback()
        onSpaceScrubAction?.invoke(steps)
    }

    override fun onPillTap() {
        playClickFeedback()
        onPillTapAction?.invoke()
    }

    override fun onCandidateTap(index: Int) {
        playClickFeedback()
        onCandidateTapAction?.invoke(index)
    }

    override fun onCandidateLongPress(index: Int) {
        if (index in candidates.indices) {
            playClickFeedback()
            onCandidateLongPressAction?.invoke(index, candidates[index])
        }
    }

    override fun onStripScroll(newScrollOffset: Float) {
        invalidate()
    }

    override fun onTouchStateChanged(activeKeyId: Int?) {
        this.activeKeyId = activeKeyId
        invalidate()
    }

    override fun computeScroll() {
        super.computeScroll()
        if (keyAtlas.currentPage == KeyboardPage.PAGE_4_EMOJI &&
            gestureTracker.emojiGestureTracker.computeScrollStep(emojiAtlas)
        ) {
            postInvalidateOnAnimation()
        }
    }

    override fun onEmojiCategoryTap(categoryIndex: Int) {
        playClickFeedback()
        EmojiInteractionCoordinator.onCategoryTap(
            categoryIndex = categoryIndex,
            emojiAtlas = emojiAtlas,
            restoreTabScroll = { nextTab -> gestureTracker.emojiGestureTracker.restoreTabScroll(nextTab, emojiAtlas) },
            invalidate = { invalidate() },
            onTabChanged = onEmojiTabChangedAction
        )
    }

    override fun onEmojiTap(emoji: String) {
        playClickFeedback()
        onEmojiSelectedAction?.invoke(emoji)
        invalidate()
    }

    override fun onEmojiControlTap(controlIndex: Int) {
        playClickFeedback()
        EmojiInteractionCoordinator.onControlTap(
            controlIndex = controlIndex,
            keyAtlas = keyAtlas,
            invalidate = { invalidate() },
            onEmojiControlAction = onEmojiControlAction
        )
    }

    override fun onEmojiPageSwipe(direction: FlickDirection) {
        playClickFeedback()
        EmojiInteractionCoordinator.onPageSwipe(
            direction = direction,
            emojiAtlas = emojiAtlas,
            restoreTabScroll = { nextTab -> gestureTracker.emojiGestureTracker.restoreTabScroll(nextTab, emojiAtlas) },
            invalidate = { invalidate() },
            onTabChanged = onEmojiTabChangedAction
        )
    }

    override fun onEmojiDelFlick(direction: FlickDirection) {
        playClickFeedback()
        onEmojiDelFlickAction?.invoke(direction)
    }

    override fun onEmojiTouchStateChanged(tabIndex: Int?, gridIndex: Int?, controlIndex: Int?) {
        this.activeEmojiTabIndex = tabIndex
        this.activeEmojiGridIndex = gridIndex
        this.activeEmojiControlIndex = controlIndex
        invalidate()
    }

    override fun onLandscapePanelKeyTap(key: LandscapePanelKey) {
        playClickFeedback()
        onLandscapePanelKeyAction?.invoke(key) ?: onLandscapePanelAction?.invoke(key.action)
    }

    override fun onLandscapePanelTouchStateChanged(activePanelKeyId: Int?) {
        if (this.activeLandscapePanelKeyId != activePanelKeyId) {
            this.activeLandscapePanelKeyId = activePanelKeyId
            invalidate()
        }
    }

    fun cancelAllGestures() {
        gestureTracker.cancelAllGestures()
        activeKeyId = null
        activeEmojiTabIndex = null
        activeEmojiGridIndex = null
        activeEmojiControlIndex = null
        activeLandscapePanelKeyId = null
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cancelAllGestures()
    }
}
