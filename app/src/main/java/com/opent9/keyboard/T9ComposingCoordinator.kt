package com.opent9.keyboard

import android.view.inputmethod.InputConnection
import com.opent9.keyboard.jni.NativeEngineBridge
import com.opent9.keyboard.prediction.CandidateResolver
import com.opent9.keyboard.prediction.LearnedWordsRepository
import com.opent9.keyboard.prediction.PredictionContextHelper
import com.opent9.keyboard.prediction.SuggestionGuard
import com.opent9.keyboard.prediction.WordCorrectionController
import com.opent9.keyboard.prediction.WordCorrectionHelper
import com.opent9.keyboard.settings.SettingsObserver
import com.opent9.keyboard.ui.DeleteController
import com.opent9.keyboard.ui.MultiTapController
import com.opent9.keyboard.ui.ShiftController
import com.opent9.keyboard.ui.T9KeyboardView

/**
 * Manages advanced composing state, candidate commitments, stroke operations,
 * and input connection synchronization for T9 predictive typing.
 */
class T9ComposingCoordinator(
    val currentComposingDigits: ArrayList<Int>,
    val currentComposingStrokes: ArrayList<ComposingStroke>,
    val suggestionGuard: SuggestionGuard,
    private val getHasActiveComposing: () -> Boolean,
    private val setHasActiveComposing: (Boolean) -> Unit,
    private val getActiveCandidates: () -> List<String>,
    private val setActiveCandidates: (List<String>) -> Unit,
    private val getComposingAnchorPosition: () -> Int,
    private val setComposingAnchorPosition: (Int) -> Unit,
    private val getLastSelectionStart: () -> Int,
    private val setLastSpaceTapTime: (Long) -> Unit,
    private val setIsBackspaceAction: (Boolean) -> Unit,
    private val incrementIgnoreSelectionUpdateCount: (Int) -> Unit,
    private val getInputConnection: () -> InputConnection?,
    private val getKeyboardView: () -> T9KeyboardView?,
    private val getShiftController: () -> ShiftController,
    private val getDeleteController: () -> DeleteController,
    private val getLearnedWordsRepository: () -> LearnedWordsRepository,
    private val getMultiTapController: () -> MultiTapController,
    private val getWordCorrectionController: () -> WordCorrectionController,
    private val getSettingsObserver: () -> SettingsObserver,
    private val isIncognito: () -> Boolean,
    private val updateAutoCaps: (Boolean) -> Unit,
    private val applyShiftFormatting: (String) -> String,
    private val updateCandidatesFromNative: (InputConnection, String?) -> Unit,
    private val clearWordCorrection: () -> Unit,
    private val refreshIdleNextWord: (InputConnection?, String?) -> Unit = { _, _ -> }
) {
    private var activeContextPrev2Word: String? = null
    private var activeContextPrevWord: String? = null

    fun prepareComposingContext(ic: InputConnection?) {
        val ctx = PredictionContextHelper.extractContext(ic)
        activeContextPrev2Word = ctx.prev2Word
        activeContextPrevWord = ctx.prevWord
        NativeEngineBridge.setContextWords(ctx.prev2Word, ctx.prevWord)
        if (ctx.isSentenceStart && NativeEngineBridge.isBilingualEnabled) {
            NativeEngineBridge.notifyCommittedWordLanguage(null, isSentenceEnd = true)
        }
    }

    fun commitNextWordCandidate(index: Int) {
        val ic = getInputConnection() ?: return
        val candidates = getActiveCandidates()
        if (index !in candidates.indices) return

        val word = applyShiftFormatting(candidates[index])
        val ctx = PredictionContextHelper.extractContext(ic)
        val addSpace = getSettingsObserver().isAutoSpaceEnabled()
        val needsLeadingSpace = !ctx.hasTrailingSpace && !ctx.isSentenceStart

        val textToCommit = buildString {
            if (needsLeadingSpace) append(' ')
            append(word)
            if (addSpace) append(' ')
        }
        ic.commitText(textToCommit, 1)

        setLastSpaceTapTime(if (addSpace) System.currentTimeMillis() else 0L)
        finishWordCommit(ic, word, ctx.prev2Word, ctx.prevWord, addSpace, emptyList())
    }

    fun commitActiveCandidate(addSpace: Boolean) {
        val candidates = getActiveCandidates()
        val word = if (candidates.isNotEmpty()) {
            applyShiftFormatting(candidates[0])
        } else if (currentComposingDigits.isNotEmpty()) {
            applyShiftFormatting(CandidateResolver.projectFallbackWord(currentComposingDigits, suggestionGuard))
        } else {
            ""
        }
        if (word.isNotEmpty()) {
            commitWord(word, addSpace, committedIndex = if (candidates.isNotEmpty()) 0 else -1)
        } else if (addSpace) {
            getInputConnection()?.commitText(" ", 1)
        }
    }

    fun commitCandidateIndex(index: Int) {
        val candidates = getActiveCandidates()
        if (index in candidates.indices) {
            val word = applyShiftFormatting(candidates[index])
            val addSpace = getSettingsObserver().isAutoSpaceEnabled()
            val usageWeight = if (index > 0) 3 else 1
            commitWord(word, addSpace = addSpace, usageWeight = usageWeight, committedIndex = index)
        }
    }

    fun commitWord(word: String, addSpace: Boolean, usageWeight: Int = 1, committedIndex: Int = -1) {
        val ic = getInputConnection() ?: return
        val digitsSnapshot = ArrayList(currentComposingDigits)

        // Record exact-match touch centroids for online SpatialScorer adaptation before resetting engine state
        if (!isIncognito() && committedIndex >= 0) {
            NativeEngineBridge.recordCommittedCandidate(committedIndex)
        }

        // commitText atomically replaces any active composing text and finishes composing
        val textToCommit = if (addSpace) "$word " else word
        ic.commitText(textToCommit, 1)

        setLastSpaceTapTime(if (addSpace) System.currentTimeMillis() else 0L)
        finishWordCommit(ic, word, activeContextPrev2Word, activeContextPrevWord, addSpace, digitsSnapshot, usageWeight)
    }

    private fun finishWordCommit(
        ic: InputConnection,
        word: String,
        prev2Word: String?,
        prevWord: String?,
        addSpace: Boolean,
        digitsSnapshot: List<Int>,
        usageWeight: Int = 1
    ) {
        getDeleteController().recordCommit(word, digitsSnapshot)
        getLearnedWordsRepository().recordWordUsage(word, isIncognito(), usageWeight)
        if (usageWeight > 1) {
            getLearnedWordsRepository().recordExplicitPick(word, isIncognito())
        }
        getLearnedWordsRepository().recordBigramUsage(prevWord, word, isIncognito())
        getLearnedWordsRepository().recordTrigramUsage(prev2Word, prevWord, word, isIncognito())
        if (!isIncognito() && NativeEngineBridge.isBilingualEnabled) {
            NativeEngineBridge.notifyCommittedWordLanguage(word, isSentenceEnd = false)
        }

        val shiftController = getShiftController()
        shiftController.onCharacterCommitted()
        getKeyboardView()?.setShiftState(shiftController.currentMode.stateValue)

        resetComposingState()
        updateAutoCaps(false)
        if (addSpace) {
            refreshIdleNextWord(ic, word)
        } else {
            getKeyboardView()?.updateCandidates(emptyList())
        }
    }

    fun abortComposing(ic: InputConnection?) {
        resetComposingState()
        ic?.setComposingText("", 0)
        ic?.finishComposingText()
        getKeyboardView()?.updateCandidates(emptyList())
        updateAutoCaps(true)
    }

    fun handleDeleteRepeat(isWordDelete: Boolean, hasActiveCorrection: Boolean) {
        val ic = getInputConnection() ?: return
        setIsBackspaceAction(true)
        setLastSpaceTapTime(0L)
        if (hasActiveCorrection) {
            clearWordCorrection()
        }
        if (getMultiTapController().handleBackspaceDuringMultiTap()) {
            ic.setComposingText("", 0)
            ic.finishComposingText()
            updateAutoCaps(true)
            return
        }
        if (getHasActiveComposing() || currentComposingDigits.isNotEmpty()) {
            if (isWordDelete) {
                abortComposing(ic)
            } else {
                popComposingStroke(ic)
            }
        } else {
            if (isWordDelete) {
                getMultiTapController().multiTapWordBuffer.clear()
                getDeleteController().deletePrecedingWord(ic)
            } else {
                getMultiTapController().deleteBufferCharAtEnd()
                getDeleteController().deleteSingleOrSurrogate(ic)
            }
            updateAutoCaps(true)
        }
    }

    fun popComposingStroke(ic: InputConnection) {
        if (currentComposingDigits.isNotEmpty()) {
            currentComposingDigits.removeAt(currentComposingDigits.size - 1)
            if (currentComposingStrokes.isNotEmpty()) {
                currentComposingStrokes.removeAt(currentComposingStrokes.size - 1)
            }
            NativeEngineBridge.popStroke()
            if (currentComposingDigits.isEmpty()) {
                abortComposing(ic)
            } else {
                updateCandidatesFromNative(ic, null)
            }
        } else {
            abortComposing(ic)
            getDeleteController().deleteSingleOrSurrogate(ic)
            updateAutoCaps(true)
        }
    }

    fun rehydrateComposingDigits(digits: List<Int>, restoredWord: String?, ic: InputConnection) {
        incrementIgnoreSelectionUpdateCount(2)
        suggestionGuard.reset()
        NativeEngineBridge.resetT9()
        currentComposingDigits.clear()
        currentComposingStrokes.clear()
        for (d in digits) {
            currentComposingDigits.add(d)
            currentComposingStrokes.add(ComposingStroke(d, 0f, 0f))
            NativeEngineBridge.pushStroke(d, 0f, 0f)
        }
        setHasActiveComposing(currentComposingDigits.isNotEmpty())
        setComposingAnchorPosition(getLastSelectionStart())
        updateCandidatesFromNative(ic, restoredWord)
    }

    fun resetComposingState() {
        getMultiTapController().reset()
        NativeEngineBridge.resetT9()
        NativeEngineBridge.setContextWords(null, null)
        activeContextPrev2Word = null
        activeContextPrevWord = null
        currentComposingDigits.clear()
        currentComposingStrokes.clear()
        setHasActiveComposing(false)
        suggestionGuard.reset()
        setActiveCandidates(emptyList())
        getWordCorrectionController().clear()
        setComposingAnchorPosition(-1)
        getKeyboardView()?.let { it.isWordCorrectionActive = false }
    }

    fun finalizeComposingInternal(ic: InputConnection?, isCursorMove: Boolean) {
        val candidates = getActiveCandidates()
        val word = if (candidates.isNotEmpty()) {
            applyShiftFormatting(candidates[0])
        } else if (currentComposingDigits.isNotEmpty()) {
            applyShiftFormatting(CandidateResolver.projectFallbackWord(currentComposingDigits, suggestionGuard))
        } else {
            ""
        }

        ic?.finishComposingText()
        getDeleteController().clearCommitHistory()

        getLearnedWordsRepository().recordWordUsage(word, isIncognito())
        getLearnedWordsRepository().recordBigramUsage(activeContextPrevWord, word, isIncognito())
        getLearnedWordsRepository().recordTrigramUsage(activeContextPrev2Word, activeContextPrevWord, word, isIncognito())

        val shiftController = getShiftController()
        shiftController.onCharacterCommitted()
        getKeyboardView()?.setShiftState(shiftController.currentMode.stateValue)

        if (isCursorMove) {
            resetComposingState()
            getKeyboardView()?.updateCandidates(emptyList())
            updateAutoCaps(false)
        }
    }
}
