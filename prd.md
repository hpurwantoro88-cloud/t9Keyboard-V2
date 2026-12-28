# Product Requirements Document (PRD): OpenT9 Core Native Keyboard (v3.0)

**Document Identifier:** `prd.md`  
**Package Identifier:** `com.opent9.keyboard` (`versionCode = 5`, `versionName = "3.0.3"`, `minSdk = 26`, `targetSdk = 34`, `compileSdk = 34`, AGP `8.3.2`, Kotlin `1.9.23`, JVM Target `17`)  
**Architecture Class:** Native Hybrid Systems Architecture (Thin Kotlin IME Wrapper + C++20 Core via NDK + Zero-Allocation Hardware Canvas)  
**Target Benchmarks:** Microsoft SwiftKey, Gboard (3×4 Mode), Samsung Keyboard (3×4 Mode)

---

## 1. Executive Summary & Core Value Proposition

OpenT9 Core delivers an ultra-lightweight, low-latency Android T9 predictive keyboard that optimizes memory footprint, cold-start latency, frame rendering consistency, and typing disambiguation speed.

### Core Differentiators

- **Sub-1ms Predictive Disambiguation:** C++20 T9-digit-indexed minimal DAFSA (`OPENT9D2`) traversal + multi-hypothesis spatial beam search (`T9SingleEngine` / bilingual `DawgEngine`) with pre-cached prefix completions (`depth <= 6`), best-first subtree search, and overtype/adjacent-key fallback.
- **Deterministic Fallback (Multi-Tap ABC Mode):** Instant toggling between predictive T9 and classic lowercase-first multi-tap (`MultiTapEngine` + `MultiTapController`) for unlisted acronyms, passwords, and custom codes.
- **Retrospective Word Correction & Orthography Post-Processing:** Cursor/selection inspection (`WordCorrectionController` + `CursorSelectionCoordinator`) for post-commit correction, English contraction restoration (`EnglishOrthography`), Indonesian productive suffix compounding (`IndonesianOrthography`), and phonotactic character-bigram fallback (`SuggestionGuard`).
- **Contextual & Idle Next-Word Prediction (NWP):** Bigram-backed predictions (`NgramEngine` + `OPENT9N1` + `DynamicStore` personal bigrams + `PredictionContextHelper`) driving both contextual T9 disambiguation and idle next-word chips.
- **Bilingual Code-Switching:** Optional simultaneous `ID + EN` scoring (`DawgEngine` primary/secondary merge with `SECONDARY_LANG_PENALTY = 0.55f`) without switching languages.
- **Dynamic Auto-Fit Swipeable Suggestion Strip:** Horizontally scrollable ~40dp candidate bar eliminating rigid candidate pagination, with long-press suggestion removal/blacklisting (`CandidateDialogHelper`).
- **Polymorphic System Keys:** State-machine-driven implementations for Key ↵ (ENTER), Key ⇧ (SHIFT), and Key ⌫ (DEL) adapting across `EditorInfo` configurations.
- **Single-Tag Language Toggle, OS Subtype Sync & Active T9 Glow Bar:** Minimalist visual display showing active language code (`EN` or `ID`) with an illuminated indicator bar when T9 prediction is active, synchronized bidirectionally with Android OS IME subtypes (`en_US` and `in_ID` in `method.xml`).
- **Continuous Spacebar Trackpad Scrubbing & Customizable Utility Layout:** Horizontal cursor positioning from Key 0 (`SpaceScrubTracker`), plus interactive sliding-tile and tap-to-swap rearrangement of Row 4 & Column 4 (`RearrangeLayoutActivity` + `RearrangeKeyboardView`).
- **Adaptive Ergonomics, Landscape Edit Panel & Themes:** Follow-System / Light / Dark themes (`KeyboardTheme`), Portrait One-Handed mode (Left/Right 85% width with `⇄`/`⌄` strip controls in the empty gutter, plus Middle `78%` centered with `11%` Quick Punctuation Rail gutters on `PAGE_0_TEXT`), Landscape Compact keypad + 4×4 Edit/Utility Panel or Centered Side Gutters (`LandscapePanelLayout`), landscape height clamping, and tablet portrait centering (`KeyboardDimensionCalculator`).
- **100% Offline Privacy:** Zero network permissions (`android.permission.INTERNET` strictly omitted; only `android.permission.VIBRATE` declared).

---

## 2. Technical Stack & Architectural Constraints

> **Architectural Invariant:** Declarative UI frameworks (Jetpack Compose, Flutter) and nested XML view hierarchies are strictly prohibited in the core typing loop (`T9KeyboardView` uses a single hardware-accelerated `Canvas`).

| Layer | Technology Selection (Current Codebase) | Notes & Implementation Details |
| :--- | :--- | :--- |
| **IME Service Wrapper** | Kotlin (`InputMethodService`) + modular coordinators | `OpenT9InputMethodService` delegates lifecycle & actions to `T9ComposingCoordinator`, `KeyboardActionDispatcher`, `LandscapePanelActionHandler`, `CursorSelectionCoordinator`, `ImeLifecycleConfigurator`, `LanguageCycleHelper`, `CandidateRemovalHelper`, and `EmojiActionDispatcher`. |
| **Prediction & Scoring Core** | C++20 (Android NDK `26.1.10909125` via CMake `3.22.1`) | `DawgEngine` coordinates `T9SingleEngine` (`primary` + optional `secondary`) with `SpatialScorer`, Unified Log-Linear scoring, pre-cached/best-first completions, overtype/adjacent fallback, and $O(1)$ stroke stack rollback (`popStroke()`). |
| **Static Lexicons & N-Grams** | Memory-Mapped Files (`mmap`) + `OPENT9D2` T9-Digit Trie/DAFSA + `OPENT9N1` Bigram + `OPENT9T1` Trigram Tables | `en_lexicon.dawg` (`9,557,040 B` / ~9.11 MiB), `id_lexicon.dawg` (`11,385,968 B` / ~10.86 MiB, `167,485` words), `en_bigrams.bin` (`1,291,584 B` / ~1.23 MiB), `id_bigrams.bin` (`2,000,672 B` / ~1.91 MiB), `en_trigrams.bin` (`6,376,792 B` / ~6.08 MiB), and `id_trigrams.bin` (`7,708,232 B` / ~7.35 MiB) mapped read-only via `openFd` + `mmap(PROT_READ, MAP_SHARED)` (`noCompress` in `app/build.gradle.kts`), built from open-licensed Tatoeba (CC-BY 2.0 FR / CC0) + OPUS QED/GlobalVoices/Wikimedia (CC-BY / CC-BY-SA) corpora strictly excluding `eval_*_sentences.txt`, with `appVersionCode`-tracked (`lexicon_cache_version.txt`) atomic `.tmp` fallback extraction to `filesDir` in `LexiconLoader`. |
| **Dynamic Vocabulary** | Flat Binary Store (`opent9_vocab.dat` + `.bigrams` + `.trigrams` via `DynamicStore`) + `LearnedWordsRepository` | Thread-safe (`std::shared_mutex` + `ioMutex`) unigram, personal bigram, and personal trigram store (max `4096` unigrams + `4096` bigrams + `4096` trigrams, `MAX_STORE_WORD_LEN = 48`) with canonical normalization (`'`, `-`, `U+2018`/`U+2019` stripped; next-word preserves display form), in-memory T9 prefix index (`MAX_INDEXED_PREFIX_LEN = 12`), in-memory explicit-pick session recency map (`explicitPickTimestamp`, zero disk-schema break), exponential half-life decay, suppression blacklist (`is_deleted`) protected by active-first LRU eviction, atomic `.tmp` + `rename` writes, and `1500ms` debounced off-UI-thread `OpenT9-StoreFlush` persistence. |
| **UI & Render Pipeline** | Single Custom View (`Canvas.onDraw`) | Hardware-accelerated canvas backed by pre-allocated `RectF`, `Path`, `Paint`, and primitive arrays across `T9KeyboardView` and dedicated renderers (`SuggestionStripRenderer`, `Page0KeypadRenderer`, `Page1NumSymRenderer`, `Page23SymbolsRenderer`, `EmojiPageRenderer`, `LandscapePanelRenderer`). |
| **JNI Bridge** | Direct `ByteBuffer` & Primitives (`NativeEngineBridge` ↔ `jni_bridge.cpp`) | Guarded by `std::shared_mutex g_engineMutex`; uses synchronized direct `ByteBuffer`s (`2048 B` `candidateBuffer` with reusable `256 B` UTF-8 `scratchBytes`, `16 B` `multiTapBuffer`) and maintains JVM in-memory fallback state when native library is not loaded (for JVM unit tests). |
| **Audio & Haptic Feedback** | Google Oboe `1.9.0` C++ (`AudioEngine`) + `KeyboardFeedbackManager` | Pre-synthesized 48kHz Mono Float PCM click waveforms (`Mechanical Classic` ~12ms, `Modern Soft` ~10ms, `Minimalist Click` ~5ms) over `LowLatency` shared Oboe stream with lock-free atomic stream health checks, `AudioManager.RINGER_MODE_NORMAL` silent/vibrate guard (bypassed for Settings live preview), and `AudioManager.FX_KEY_CLICK` fallback if native is unloaded, paired with `Vibrator`/`VibratorManager` one-shot haptics (`1–100ms`, linearly scaled amplitude `40..255` when `hasAmplitudeControl()`). |
| **Configuration & Subtype Sync** | `PreferenceFragmentCompat` + `SettingsObserver` → JNI + `method.xml` | `SharedPreferences` listener synchronizing `NativeConfig` primitives, audio config, bilingual mode, layout order, and theme changes in real time; `method.xml` exposes `en_US` and `in_ID` IME subtypes synced bidirectionally via `onCurrentInputMethodSubtypeChanged` and `syncOsSubtypeForLanguage`. |

---

## 3. UI Layout & Keypad Specifications

Keyboard dimensions are computed dynamically in `KeyboardDimensionCalculator`:
- **Portrait Height:** User-configurable `220dp–320dp` (default `260dp`), clamped to `max(220dp, 45% of screenHeightDp)` when `screenHeightDp > 100`.
- **Landscape Height:** Scaled from `prefHeightDp * (maxLandscapeHeightDp / 260f)` where `maxLandscapeHeightDp = 48% of screenHeightDp` (or `180dp` fallback), clamped to `[140dp, max(160dp, maxLandscapeHeightDp)]`.
- **Ergonomic Width, Landscape Compact + Panel & Offset:**
  - Portrait `one_handed_mode == 1` (Left-Handed, `!isLandscape`): `offsetX = 0`, `contentWidth = 85%` of view width (`LandscapePanelDock.PORTRAIT_LEFT`), exposing `⇄` (`SWAP_SIDE`) and `⌄` (`HIDE_IME`) side-by-side in the empty right gutter strip (`0..stripHeight`, `PAGE_0_TEXT` only).
  - Portrait `one_handed_mode == 2` (Right-Handed, `!isLandscape`): `offsetX = 15%`, `contentWidth = 85%` of view width (`LandscapePanelDock.PORTRAIT_RIGHT`), exposing `⇄` (`SWAP_SIDE`) and `⌄` (`HIDE_IME`) side-by-side in the empty left gutter strip (`0..stripHeight`, `PAGE_0_TEXT` only).
  - Portrait `one_handed_mode == 3` (Middle — Quick Punctuation Rail, `!isLandscape`): `offsetX = 11%`, `contentWidth = 78%` of view width (`LandscapePanelDock.PORTRAIT_MIDDLE`, `11%` left/right gutters, min gutter width `24dp`). Active exclusively on `PAGE_0_TEXT` with 10 keys via `LandscapePanelLayout` / `LandscapePanelRenderer` / `LandscapePanelActionHandler`: strip corner utilities (`⇄` `SWAP_SIDE` cycling `3 → 2 → 1 → 0 → 3` via `SettingsObserver.swapOneHandedMode()` on left, `⌄` `HIDE_IME` on right) plus 4-row quick punctuation rails (`COMMIT_TEXT`: Left `,`, `.`, `?`, `!`; Right `@`, `-`, `/`, `"`). Pages 1–4 expand to full width without side gutters.
  - Landscape Compact + Utility Panel (`isLandscape && widthDp >= 520` when `landscape_layout_mode != "full"`, regardless of `one_handed_mode`): constrains Page 0 & Page 1 keypad to `compactWidth = clamp(min(0.56 * width, 440dp), 300dp, 0.62 * width)` and renders `LandscapePanelLayout` / `LandscapePanelRenderer` (`"left"` / `"right"` dock when `panelWidth >= 120dp`: 15-key `4×4` panel with `Undo`/`↑`/`Redo`/`SelAll`, `←`/`↓`/`→`/`Copy`, `Home`/`End`/`Cut`/`Paste`, and 2-col `⇄` / `"⇄ Tukar"` dock swap + `😊` + `Hide`; `"center"` dock when side gutters `>= 48dp`: 8-key split gutters with Left `Undo`/`←`/`→`/`Tab` and Right `Copy`/`Paste`/`😊`/`Hide`), while Page 2/3 Symbols and Page 4 Emoji expand to full landscape width (`landscape_layout_mode`: `"left"`, `"right"`, `"center"`, `"full"`). `LandscapePanelActionHandler` finalizes active composing/multi-tap before edit/cursor/clipboard actions and falls back to `Ctrl+Z` / `Ctrl+Shift+Z` when `android.R.id.undo`/`redo` is unsupported. In landscape, `one_handed_mode` is ignored so landscape always uses the configured `landscape_layout_mode`.
  - Large-screen portrait (`widthDp > 600` and not landscape): centered with `contentWidth = min(width, 480dp)`.
  - Default: full width (`offsetX = 0`, `contentWidth = width`).

### 3.0. Page 0: Primary T9 Text & Prediction Layer (`PAGE_0_TEXT`)

Row 4 & Column 4 utility keys are customizable via `RearrangeLayoutActivity` (`KeyboardLayoutConfig` using 7 track slots across Col 3 Rows 0–3 and Row 3 Cols 2–0; `RearrangeKeyboardView` supports both sliding-tile drag and tap-to-select / tap-to-swap). In the default order (`DEL, SHIFT, ENTER, LANG, SPACE, PAGE`), `SPACE` spans **2 blocks** and legacy Key 15 is hidden (`bounds` zeroed and skipped in rendering/touch):

```text
+-------------------------------------------------------------------------+
| [T9] | selamat   | selalu   | selain   | seluler   | ...                |  <-- Swipeable Strip (~40dp)
+-------------------------------------------------------------------------+
| [ .,?!'@# ¹ ] | [   ABC ²   ] | [   DEF ³   ] | [   ⌫ DEL   ] |  <-- Row 1
+---------------+---------------+---------------+---------------+
| [   GHI ⁴   ] | [   JKL ⁵   ] | [   MNO ⁶   ] | [  ⇧ SHIFT  ] |  <-- Row 2
+---------------+---------------+---------------+---------------+
| [  PQRS ⁷   ] | [   TUV ⁸   ] | [  WXYZ ⁹   ] | [  ↵ ENTER  ] |  <-- Row 3
+---------------+---------------+---------------+---------------+
| [   ?123    ] | [      0 ␣ SPACE (2 blk)    ] | [  EN / 😊  ] |  <-- Row 4
|               |                               | [ ========= ] |
+-----------------------------------------------+---------------+
```

#### Suggestion & Candidate Strip Layout
- **Strip Height:** `(height * 40 / 260).coerceIn(30dp, 48dp)`.
- **Fixed Left Pill (`12%` Content Width, clamped `[38dp, 56dp]` and `<= 22%` Content Width):** Displays `[ T9 ]` or `[ ABC ]`. Tapping toggles Predictive T9 vs. Literal Multi-Tap (disabled on password and numeric fields).
- **Scrollable Candidate Viewport (Remaining `~88%` Content Width):**
  - Renders up to `16` candidates keeping logical index arrays `candidateItemLeft/Right` invariant for hit-testing and `commitCandidateIndex`:
    - During active composing or word correction (`!isIdlePrediction`), uses **symmetric alternating visual slots** `[..., #5, #3, #1, #0, #2, #4, ...]` with logical `#0` anchored to the physical keyboard center (`stripBounds.centerX()`, clamped inside the viewport when `#0` fits), measured with `candidatePrefixPaint` (`Typeface.DEFAULT_BOLD`) and rendered **bold + explicit `canvas.drawLine()` underline** (`candidateUnderlinePaint`).
    - During Idle NWP / sentence starters (`isIdlePrediction`), renders **left-aligned** `[#0, #1, #2, ...]` starting at `candidateViewportBounds.left` without bold/underline (since Space inserts a space rather than committing `#0`).
  - Vertical dividers render strictly between adjacent visual slots whose labels intersect the viewport; candidate widths measured via `max(paint.measureText(word) + 20dp, 56dp)`, with edge-clipped blank padding rejected by `CandidateMeasurementHelper.hitTestCandidate()` to prevent ghost taps.
  - Bidirectional horizontal drag pans candidates (`CandidateStripGestureTracker`, clamped `minStripScroll..maxStripScroll`, resetting to `initialScroll = 0f` centering `#0` on new lists and re-clamping on resize/`setShiftState`); `underlineY` is derived from `paint.descent()` with compact-strip baseline lift (`stripHeight <= 34dp`). Tapping a candidate commits word correction (if active), idle NWP word (if `isIdlePrediction && !hasActiveComposing`), or composing candidate (via `commitCandidateIndex` with `auto_space` setting). Long-pressing opens removal/blacklist confirmation dialog (`CandidateDialogHelper`).
- **Key & Candidate Case Formatting (`CandidateMeasurementHelper`):**
  - `DIGIT_T9` key labels display uppercase when `shiftState == 2` (`UPPERCASE`), or when `shiftState == 1` (`TITLECASE`) and `(candidates.isEmpty() || isIdlePrediction)`.
  - Candidate text preserves case-matched output when `isWordCorrectionActive == true`, otherwise applies `shiftState` (`1` = Titlecase, `2` = Uppercase, `0` = lowercase preserving `"I"` and `"I'..."`).

#### Language & T9 Glow Indicator (`LANG_SWITCH` Key, `id = 13`)
- **Display Text:** Active language code (`EN` or `ID`) with `😊` sub-label in the upper-right corner.
- **Visual Glow Bar:** Horizontal bar beneath the language text (`width = min(28dp, 60% key width)`, `height = 3dp`, `radius = 1.5dp`) drawn with `indicatorGlowPaint` when `isT9Mode == true`, omitted in `ABC` Multi-Tap mode.
- **Interactions:**
  - **Primary Tap / Flick Up:** Commits/flushes active multi-tap, hot-swaps language (`EN` $\leftrightarrow$ `ID`) via `LanguageCycleHelper` (replaying `currentComposingStrokes` if actively composing, or refreshing idle NWP if idle).
  - **Flick Down:** Switches to Emoji Picker (`PAGE_4_EMOJI`).
  - **Long Press:** Toggles T9 / ABC mode (`toggleT9Mode()`).

#### Complete Page 0 Key Interaction & Gesture Matrix (Implemented)

| Key | Primary Tap | Flick Up | Flick Down | Flick Left | Flick Right | Long Press |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **[ 1 .,?!'@# ]** (`id=0`) | Commit active T9 (no space), then multi-tap cycle (`.`, `,`, `?`, `!`, `'`, `@`, `#`, `1`) | — | Switch to Page 1 (`PAGE_1_NUM_SYM`) | Insert `,` | Insert `.` | Commit active composing/multi-tap + insert literal `1` |
| **[ 2 ABC ]–[ 9 WXYZ ]** | Push `(digit, touchX, touchY)` to T9 (if T9 & non-password) / Multi-tap char | — | — | — | — | Commit active composing/multi-tap + insert literal digit |
| **[ ⌫ DEL ]** (`id=3`) | Clear word correction + delete grapheme cluster, dismiss active multi-tap, pop T9 stroke, or delete grapheme cluster (`KEYCODE_DEL` if empty) | Abort composing (if active) or delete preceding word | Abort composing (if active) + clear entire field | Abort composing (if active) or delete preceding word | — | Continuous repeat delete every `50ms` (switches to whole-word delete after `1200ms`) |
| **[ ⇧ SHIFT ]** (`id=7`) | Cycle Lower $\to$ Title $\to$ Upper (double-tap $\le 350\text{ms}$ locks Caps; unlocks Caps back to Lower); refreshes active composing display | Lock `UPPERCASE` (Caps Lock) | — | — | — | Lock `UPPERCASE` (Caps Lock) |
| **[ ↵ ENTER ]** (`id=11`) | Commit active multi-tap; commit active T9 (no space) + `EnterKeyHandler` (`performEditorAction` / `"\n"` / `KEYCODE_ENTER`) | Force submit (`effectiveAction` / `IME_ACTION_DONE` / `KEYCODE_ENTER`) | Insert Tab (`\t`) | — | — | Commit active composing/multi-tap + insert `"\n"` |
| **[ ?123 ]** (`id=12`) | Switch to Page 2 (`PAGE_2_EXT_SYM`) | — | Switch to Page 2 (`PAGE_2_EXT_SYM`) | — | — | Open Settings (`SettingsActivity`) |
| **[ EN / ID ]** (`id=13`) | Hot-swap Language (`EN` $\leftrightarrow$ `ID`) | Hot-swap Language (`EN` $\leftrightarrow$ `ID`) | Switch to Emoji (`PAGE_4_EMOJI`) | — | — | Toggle T9 / ABC mode |
| **[ 0 ␣ SPACE ]** (`id=14`) | Commit Candidate 1 + space (if T9 composing), else commit/flush multi-tap + `DoubleSpacePeriodHelper` (`< 800ms`) + refresh Idle NWP | — | Non-breaking space (`\u00A0`) | Trackpad Scrub Left (`DPAD_LEFT` steps via `SpaceScrubTracker`) | Trackpad Scrub Right (`DPAD_RIGHT` steps via `SpaceScrubTracker`) | Commit active composing/multi-tap + insert literal `0` |

> **Page-Switching & Universal Key Notes:**
> - Calling `switchToPage()` commits any active T9 composing candidate (`addSpace = false`), commits any active multi-tap character, and flushes `multiTapWordBuffer` (restoring `sessionTextT9Mode` and refreshing Idle NWP when returning to `PAGE_0_TEXT`).
> - On `PAGE_0_TEXT`, `KeyAtlas.findKeyAt` enforces an `8dp` outer horizontal gutter bound (tightened to `0dp` when any portrait one-handed dock — `PORTRAIT_LEFT`, `PORTRAIT_RIGHT`, or `PORTRAIT_MIDDLE` — is active so gutter taps never bleed into edge T9 keys) and applies a 4-direction (`left`/`right`/`top`/`bottom`) `8dp` inner-edge hit tolerance on keys `id == 12` (`?123`) and `LANG_SWITCH` favoring adjacent `SPACE_0` (including rearranged Column 3 layouts). On Pages 1–3, inter-key margin touches fall back to the nearest key center within `48dp` (clamped to the compact keypad bounds on Page 1 when `isLandscapePanelActive` and visible on Page 1).
> - Across Pages 0–3, `FlickDisambiguator.isFlickSupported` enables universal flicks on `DEL` (`!= RIGHT`), `ENTER` (`UP`/`DOWN`), and `SPACE_0` (`DOWN` $\to$ `\u00A0` only, keeping horizontal drags free for `SpaceScrubTracker`; `PageController.handleKeyFlick` retains `LEFT`/`RIGHT` single-step `DPAD` branches for programmatic calls). `PAGE_SWITCH` long-press Settings is scoped exclusively to Page 0 `key.id == 12`, and `SPACE_0` long-press `0` is scoped to `digitValue >= 0` (Page 0 only).

---

### 3.1. Page 1: Numeric & Calculator Numpad (`PAGE_1_NUM_SYM`)

Activated via `[ 12 34 ]` on Page 2/3, Flick Down on Key `1` (Page 0), or automatically on `TYPE_CLASS_NUMBER` / `TYPE_CLASS_PHONE` / `TYPE_CLASS_DATETIME` inputs. Entering Page 1 sets `isT9Mode = false`, resets the Page 1 operator scroll offset, and clears the candidate strip while preserving Page 0 `keys[0..15].digitValue` metadata for `SpatialScorer` geometry.

```text
+-------------------------------------------------------------------------+
| [  +  ] | [     1     ] | [     2     ] | [     3     ] | [     %     ] |  <-- Row 0
| [  -  ] +---------------+---------------+---------------+---------------+
| [  *  ] | [     4     ] | [     5     ] | [     6     ] | [     ␣     ] |  <-- Row 1
| [  /  ] +---------------+---------------+---------------+---------------+
| [ ( ) ] | [     7     ] | [     8     ] | [     9     ] | [   ⌫ DEL   ] |  <-- Row 2
+---------+-------+-------+---------------+-------+-------+---------------+
| [ ABC ] | [ , ] | [!?#] | [     0     ] | [ = ] | [ . ] | [  ↵ ENTER  ] |  <-- Row 3
+---------+-------+-------+---------------+-------+-------+---------------+
```

- **Geometry (`computePage1Geometry`):** `topPadding = 12dp`, `bottomPadding = 6dp`, `keyMargin = 3dp`, `sideColWidth = 14%` each, `midColWidth = 72% / 3` (`24%` each).
- **Left Column (14% Width, Rows 0–2):** Vertically scrollable operator container (`+`, `-`, `*`, `/`, `(`, `)` — 4 visible slots at a time). Supports drag scroll and vertical flick snap to top/bottom (`SymbolPagesGestureTracker`).
- **Center Grid (72% Width):** Standard `1–9` numpad, `0`, and split Row 3 utility cells: Col 1 split `,` (42%) / `!?#` (58% → `PAGE_2_EXT_SYM`), Col 3 split `=` (58%) / `.` (42%).
- **Right Column (14% Width):** `%`, `␣`, `⌫ DEL`, `↵ ENTER`.

---

### 3.2. Page 2 & Page 3: Primary & Extended Symbols (10-Unit Gboard-Style)

Activated via `[ ?123 ]` (`PAGE_2_EXT_SYM`) and toggled via `[ =\< ]` / `[ ?123 ]` to `PAGE_3_EXT_SYM_ALT` (both set `isT9Mode = false` and clear candidates). Row widths are divided into 10 base units (`uWidth = contentWidth / 10f`); Row 2 uses `1.5u + 7×1.0u + 1.5u` and Row 3 uses `1.5u + 1.0u + 1.0u + 4.0u + 1.0u + 1.5u`, with `[ ␣ ]` displaying `"Indonesia"` or `"English"`.

#### Page 2 (`PAGE_2_EXT_SYM` — Primary Symbols)
```text
Row 0:  1   2   3   4   5   6   7   8   9   0
Row 1:  @   #   $   _   &   -   +   (   )   /
Row 2: [=\<]  *   "   '   :   ;   !   ?  [⌫ DEL]
Row 3: [ABC]  ,  [12 34] [     ␣ (Language)    ]  .  [↵ ENTER]
```

#### Page 3 (`PAGE_3_EXT_SYM_ALT` — Extended Symbols)
```text
Row 0:  ~   `   |   •   √   π   ÷   ×   §   Δ
Row 1:  £   ¢   €   ¥   ^   °   =   {   }   \
Row 2: [?123] %   ©   ®   ™   ✓   [   ]  [⌫ DEL]
Row 3: [ABC]  <  [12 34] [     ␣ (Language)    ]  >  [↵ ENTER]
```

---

### 3.3. Page 4: In-Canvas Native Emoji Picker (`PAGE_4_EMOJI` / alias `PAGE_3_EMOJI`)

Activated via Flick Down on `[ EN / ID ]`. Direct in-canvas rendering (`EmojiPageRenderer`) avoiding `RecyclerView` overhead, with dedicated enlarged `emojiGlyphPaint` (`24dp * rowScale`), neutral-colored `emoticonTextPaint` (`15.5dp * rowScale`), and `emojiTabTextPaint` (`15.5dp * rowScale`), strip backdrops, dividers, dimmed inactive tab icons, slim vertical scrollbar thumb, and cached top/bottom fade gradients.

```text
+-------------------------------------------------------------------------+
| [🕒]  | [😀]  | [👋]  | [🐶]  | [🍔]  | [💡]  | [❤️]  | [;-)] |  <-- 8 Tabs (dimmed inactive)
+-------------------------------------------------------------------------+
|  😀   |  😃   |  😄   |  😁   |  😆   |  😅   | |  <-- Adaptive Grid: 6×4 Portrait / 10×3 Landscape
|  (>_<) |   ¯\_(ツ)_/¯   |  <33  |  </3  |     | |      (2-col span + auto-shrink for wide kaomoji)
+--------+--------+---------------------+--------+--------+
| [ ABC ]| [?123] | [       ␣       ]   | [  ⌫  ]| [  ↵  ]|  <-- 5-Button Vector Control Row
+--------+--------+---------------------+--------+--------+
```

- **Categories (8 Curated Tabs, default tab `1` = Smileys, persists last tab outside incognito):** `Recents` (`🕒`), `Smileys` (`😀`), `People` (`👋`), `Animals` (`🐶`), `Food` (`🍔`), `Objects` (`💡`), `Symbols` (`❤️`), and classic SwiftKey-style text `Emoticons` (`;-)` — `:-)`, `:-(`, `;-)`, `:-P`, `:-D`, `:-|`, etc., including `¯\_(ツ)_/¯` recognized via `textEmoticonSet` with 2-column span & `measureText` auto-shrink); duplicate hearts/symbols removed from `Smileys` so `Smileys` and `Symbols` do not overlap; low-frequency groups (`Travel`, `Activities`, `Flags`) are omitted (`EmojiAtlas`, adaptive `6×4` portrait / `10×3` landscape when `width >= 560dp && height < 210dp`).
- **Interactions (`EmojiGestureTracker`, `EmojiInteractionCoordinator`, `EmojiActionDispatcher`):**
  - Tapping an emoji or text emoticon records it in `recentEmojis` (max 24, persisted via `SettingsObserver` when not incognito), commits any active composing candidate (without space), commits the emoji/emoticon string, resets `lastSpaceTapTime`, and updates auto-caps.
  - Vertical drag inside the grid scrolls rows with `VelocityTracker` + `OverScroller` fling physics and per-tab scroll position retention; tightened horizontal swipe (`1.4× flickDistanceMinPx`, `1.6×` aspect ratio) switches categories.
  - Bottom controls (weighted `16% / 15% / 35% / 17% / 17%`, all `>= 54dp` at `360dp`, bordered insets with `KeyboardVectorIcons`): `[ ABC ]` returns to `PAGE_0_TEXT`; `[ ?123 ]` jumps directly to `PAGE_2_EXT_SYM`; `[ ␣ ]` commits composing + space or commits/flushes multi-tap + `DoubleSpacePeriodHelper` (skipping hidden idle NWP refresh); `[ ⌫ ]` supports tap, `50ms` repeat delete (whole-word after `1200ms`), and `UP`/`LEFT` (abort composing or delete preceding word) and `DOWN` (clear field) flicks; `[ ↵ ]` invokes `EnterKeyHandler`.
  - TalkBack (`KeyboardAccessibilityHelper`) exposes category tabs (with `isSelected`), visible grid cells clipped to `[gridTop, gridBottom)`, and all 5 control buttons; `Paint.hasGlyph()` filters unsupported glyphs on API 23+ (guarded by a reference glyph check).
- **Pending Gaps:** Long-press Fitzpatrick skin-tone modifier strip and bitmap glyph caching are not yet implemented.

---

## 4. Touch Handling, Multi-Touch & Gesture State Machine

Touch events in `T9KeyboardView.onTouchEvent()` are dispatched by `TouchGestureTracker`:
- **`ACTION_DOWN` routing priority:** `PAGE_4_EMOJI` (`EmojiGestureTracker`) $\to$ Landscape Utility Panel (`KeyAtlas.findLandscapePanelKeyAt` on `PAGE_0_TEXT` / `PAGE_1_NUM_SYM`) $\to$ `PAGE_1_NUM_SYM` operator container (`SymbolPagesGestureTracker`) $\to$ `PAGE_0_TEXT` strip (`y < stripHeight && x in stripBounds`, `CandidateStripGestureTracker`) $\to$ Keypad (`KeyAtlas.findKeyAt(x, y)` + `FlickDisambiguator.isLongPressSupported` timer).
- **Multi-Touch Rollover (`ACTION_POINTER_DOWN` / `ACTION_POINTER_UP`):** When a second finger touches down while a keypad key (`!longPressTriggered && !flickTriggered && !isScrubbing`) or landscape panel key is active, `TouchGestureTracker` immediately commits `onKeyTap(prevKey, touchDownX, touchDownY)` (or `onLandscapePanelKeyTap(prevPanelKey)`) for the first finger and transfers `activePointerId` to the new finger (cancelling any active strip touch if the new finger lands outside `stripBounds`; ignored during active Emoji page or Page 1 operator column touches). Key taps always forward the initial `ACTION_DOWN` coordinates (`touchDownX`, `touchDownY`) so `SpatialScorer` is unaffected by lift drift. `ACTION_POINTER_UP` evaluates tap/flick (or panel key bounds check) when the active pointer lifts.

### 4.1. Gesture Detection Constants (`TouchGestureTracker.kt` & `RepeatDeleteHandler.kt`)

- `touchSlopPx`: `10f * density` (fallback `TOUCH_SLOP_PX = 30f`)
- `flickDistanceMinPx`: `12f * density` (fallback `FLICK_DISTANCE_MIN_PX = 36f`)
- `FLICK_TIME_WINDOW_MS`: `180L` *(defined as constant; runtime flick detection gates on `flickDistanceMinPx` and `!longPressTriggered && !flickTriggered && !isScrubbing`)*
- `longPressTimeoutMs`: default `LONG_PRESS_TIMEOUT_MS = 350L` (configurable `200–600ms`)
- `REPEAT_TICK_INTERVAL_MS`: `50L`
- `ACCELERATED_DELETE_THRESHOLD_MS`: `1200L`
- `scrubStepPx`: `(32f / 3f) * density` (fallback `SCRUB_STEP_PX = 32f`)
- `spaceScrubActivationPx`: configurable via `space_scrubbing_sensitivity` (`14dp` high, `22dp` normal, `30dp` low) $\times$ `density`, with `spaceScrubAspectRatio = 1.3f` (`absDx > absDy * 1.3f`) and optional `150ms` hold (`space_scrubbing_hold`). Once `SpaceScrubTracker` activates, long-press callbacks are cancelled and `ACTION_UP` suppresses tap/flick if `scrubStepsDispatched > 0`.

### 4.2. Flick Vector Evaluation (4-Quadrant Disambiguation — `FlickDisambiguator.kt`)
Evaluates $\theta = \operatorname{atan2}(-dy, dx)$ in degrees (evaluated in order):
- **Flick Right:** $[-45^\circ, 45^\circ]$
- **Flick Up:** $(45^\circ, 135^\circ]$
- **Flick Down:** $[-135^\circ, -45^\circ)$
- **Flick Left:** Remaining angles ($> 135^\circ$ or $< -135^\circ$)

---

## 5. Core System Button State Machines

- **Key ↵ (ENTER) (`EnterKeyHandler.kt`):** If `hasActiveComposing`, commits Candidate 1 (`addSpace = false`) and calls `finishComposingText()`. `resolveEffectiveAction()` respects `IME_FLAG_NO_ENTER_ACTION` (returning `IME_ACTION_UNSPECIFIED`), non-zero `editorInfo.actionId`, and masked `IME_MASK_ACTION` (`GO`, `SEARCH`, `SEND`, `NEXT`, `DONE`, `PREVIOUS`); executes `performEditorAction()`, commits `"\n"` if `TYPE_TEXT_FLAG_MULTI_LINE`, or dispatches `KEYCODE_ENTER` down/up otherwise. Flick Up calls `handleForceSubmit()` (performs `effectiveAction` or `IME_ACTION_DONE`, falling back to `KEYCODE_ENTER`).
- **Key ⇧ (SHIFT) (`ShiftController.kt` + `AutoCapsController.kt`):** Cycles `LOWERCASE (0)` $\to$ `TITLECASE (1)` $\to$ `UPPERCASE (2)` $\to$ `LOWERCASE (0)`. Double-tap ($\le 350\text{ms}$), Flick Up, or Long Press locks `UPPERCASE` (Caps Lock); tapping while Caps Locked returns to `LOWERCASE`. Manual interactions set `isManualOverride = true`; `onCharacterCommitted()` clears `isManualOverride` and resets `TITLECASE` to `LOWERCASE` unless Caps Locked. `AutoCapsController` inspects `InputConnection.getCursorCapsMode()` on `TYPE_CLASS_TEXT` unless Caps Locked, manually overridden, or excluded (`PASSWORD`, `VISIBLE_PASSWORD`, `WEB_PASSWORD`, `EMAIL_ADDRESS`, `WEB_EMAIL_ADDRESS`, `URI`, `FILTER`).
- **Key ⌫ (DEL) (`DeleteController.kt` + `KeyboardActionDispatcher.kt`):** Before `DeleteController.handleDeleteTap`, `KeyboardActionDispatcher` clears active `WordCorrectionController` (deleting one grapheme cluster) or dismisses uncommitted `MultiTapController` cycling (`handleBackspaceDuringMultiTap`, or trims `multiTapWordBuffer` in ABC mode). Inside `DeleteController`, priority order is: (1) delete active selection via `finishComposingText()` + `commitText("", 1)`, (2) if `hasActiveComposing`, pop last stroke from `DawgEngine` in $O(1)$, (3) optional Retroactive Un-Commit within `3000ms` (disabled by default via `enableRetroactiveUncommit = false`), (4) delete complete Unicode grapheme cluster via `lastGraphemeClusterLength` (`BreakIterator.getCharacterInstance()` over up to `16` preceding UTF-16 code units, stitching ZWJ `\u200D`, `\uFE0F`, `\u20E3`, regional indicator flag pairs `U+1F1E6..U+1F1FF`, and Fitzpatrick skin-tone modifiers `U+1F3FB..U+1F3FF`), with `KEYCODE_DEL` down/up fallback when buffer is empty.

---

## 6. IME Lifecycle, Typing Engines & Predictive Pipelines

### 6.0. IME Service Lifecycle & Selection Flow (`OpenT9InputMethodService`)
1. **`onCreate()`:** Starts `SettingsObserver`, initializes `LearnedWordsRepository`, `AutoCapsController`, `MultiTapController`, `WordCorrectionController`, and `T9ComposingCoordinator`, initializes native `DynamicStore` (`filesDir/opent9_vocab.dat`), resolves `appVersionCode` for `LexiconLoader` to load `EN`/`ID` `.dawg` + `.bin` assets (refreshing fallback cache on version change), and sets `sessionTextT9Mode = settingsObserver.isDefaultT9()`.
2. **`onCreateInputView()`:** Instantiates `T9KeyboardView` + `PageController`, binds `ImeLifecycleConfigurator` settings callbacks and view touch/action/panel listeners.
3. **`onStartInputView(info, restarting)`:** Resets Page 1 / Emoji scroll, applies theme and layout configuration (syncing key center coordinates `keys[0..15]` with `digitValue >= 0` to `SpatialScorer` via `nativeUpdateKeyGeometry`), resets composing state, evaluates `EditorContextHelper` (`isPasswordMode`, `isIncognito`, `isNumeric`), sets starting page and T9 state, updates `imeAction` and `AutoCapsController`, and calls `refreshIdleNextWordSuggestions`.
4. **`onUpdateSelection(...)` → `CursorSelectionCoordinator`:** Ignores synthetic selection callbacks (`ignoreSelectionUpdateCount`), clears `lastSpaceTapTime` on cursor move, updates `composingAnchorPosition`, skips post-processing on `isBackspaceAction`, detects manual user cursor repositioning to finalize active T9 composing (`finalizeComposingOnCursorMove`) or ABC multi-tap (`commitMultiTapActive` + `flushMultiTapWord`), updates auto-caps, and triggers `WordCorrectionController.checkSuggestions()` when idle outside password fields.
5. **`onCurrentInputMethodSubtypeChanged(newSubtype)` & `onConfigurationChanged(newConfig)`:** Maps OS subtype `languageTag` / `locale` (`en_*`, `in_*`, `id_*`) via `LanguageCycleHelper.extractSubtypeLocale` + `resolveLanguageFromSubtypeLocale` to hot-swap active language idempotently (and `cycleLanguage` syncs back to the OS subtype via `syncOsSubtypeForLanguage`); updates theme, requests layout, and reloads layout/spatial key geometry on orientation or configuration changes.
6. **`onWindowShown()` / `onWindowHidden()` / `onFinishInputView()` / `onFinishInput()` / `onDestroy()`:** Starts/stops Oboe audio stream, cancels active gestures, finalizes active composing or multi-tap on finish, flushes `DynamicStore` asynchronously (`flushAsync()`), and unregisters `SettingsObserver` on destroy.

### 6.1. Multi-Tap (ABC) Cycling Engine (`MultiTapEngine` + `MultiTapController`)
Lowercase-first cycling with Shift applied to alphabetic characters:
- **`[ 1 ]`**: `.` $\to$ `,` $\to$ `?` $\to$ `!` $\to$ `'` $\to$ `@` $\to$ `#` $\to$ `1`
- **`[ 2 ]`–`[ 9 ]`**: `abc2`, `def3`, `ghi4`, `jkl5`, `mno6`, `pqrs7`, `tuv8`, `wxyz9`
- **`[ 0 ]`**: `' '` $\to$ `'0'` $\to$ `'\n'`
- **Key Switch & Timeout:** Switching to a different key commits the active character and resets `TITLECASE` to `LOWERCASE` for the new character. Timeout is configurable (`400–1000ms`, default `600ms`). Committed letters accumulate in `multiTapWordBuffer` and flush to `LearnedWordsRepository` when `word.length >= 2` (unless `isIncognito`).

### 6.2. Predictive T9 & Post-Processing Pipeline

1. **Native C++ T9 Engine (`DawgEngine` + `T9SingleEngine` + `SpatialScorer` + `NgramEngine` + `DynamicStore`):**
   - `T9SingleEngine::pushStroke(digit, touchX, touchY, scorer, config)` (`MAX_BEAM_SIZE = 32`, `MAX_CANDIDATES = 16`, `MAX_SPATIAL_EDITS = 1`, `MAX_STROKE_DEPTH = 48`):
     - Collects pressed digit + up to 2 nearby T9 digit hypotheses via `SpatialScorer::collectDigitHypotheses` (`MAX_HYPOTHESES = 3`), computing normalized `log10` posteriors $\log_{10} P(k \mid x, y)$ with anisotropic $(\sigma_x = 0.22 W, \sigma_y = 0.26 H)$ clamped to $[0.5\sigma, 2.0\sigma]$ (isotropic $\sigma$ fallback on partial geometry) and neighbor threshold $\log_{10} P \ge -1.70$ ($P \ge 0.02$).
     - Expands beam paths in `OPENT9D2` and computes **Unified Log-Linear Score** (`WEIGHT_SPATIAL = 1.25f`, single unified `EDIT_PENALTY_PER_SWITCH = 0.55f`, `slang_boost_enabled` isolated to `LEX_FLAG_SLANG` entries) with $\sqrt{\text{strokeLen}}$-normalized spatial posterior, progressive **Length-Ratio Penalty** for prefix completions (`maxExtraDelta`: `+2` at depth 1, `+3` at depth 2, `+4` at depth 3, `+7` at depth $\ge 4$), and **Soft Session Recency Bonus** (`0.35 * 0.5^(Δt / 6h)`) guarded strictly to exact-length (`wordLen == strokeLen`) terminal matches.
     - Contextual boost combines static `NgramEngine::getBigramBoost(activeContextBucket, wid)` (`OPENT9N1` v2, `NGRAM_PROB_SCALE = 160.0f`, add-$k$ smoothed conditional probability in `[0.05, 1.50]` `log10`, FNV-1a 64-bit hash + `OPENT9D2` string verification, with contextual terminal scan cap `MAX_CANDIDATES * 4`) and personal `DynamicStore::getBigramBoost()`.
     - Merges canonical matches from `DynamicStore::findMatchingWords()` (T9 prefix index up to 12 digits, exponential half-life decay $0.5^{\Delta t / \text{halfLife}}$, weighted explicit candidate pick boost `weight = 3` on `index > 0`), isolating exact-length matches in `terminalPool` and routing non-terminal prefix matches to `completionPool`, and filters `isDeleted()` blacklisted words.
     - Aggregates O(1) pre-cached top-16 subtree completions (`depth <= 6`) or fixed-stack best-first `collectBestCompletions()` (queue `64`, expand budget `48`, dynamic `maxExtraDepth`) across all active beam nodes into a unified `completionPool` with tiered near/mid ranking when `candCount < 16`.
     - Runs `generateIndonesianMorphCandidates()` (`indonesian_morphology.cpp`) when `isIndonesian && strokeLen >= 4`, verifying roots directly in `OPENT9D2` (handles `meN-`/`peN-` K/T/S/P assimilation, `ber-`/`ter-`/`di-`/`ke-`/`se-`/`per-`/`memper-`/`diper-`, `-kan`/`-i`/`-an`/stacked clitics, restricted `-pun` on particle stems, and optional colloquial `ng-`/`nge-`/`n-`/`ny-`/`m-`/`-in` behind `slang_boost_enabled`); rule-synthesized forms carry `is_synthetic = 1` so exact lexicon entries from either language strictly outrank them.
     - Runs `probeStructuralTypos()` (all-position adjacent transposition, duplicate collapse, symmetric 8-direction `ADJACENT_T9_KEYS` 1-digit substitution with per-position quotas in a `64`-entry stack pool, non-duplicate insertion removal, and prefix-guided 1-digit omission) when `terminalCount == 0` (`strokeLen 3..16`), or as top `3` strictly subordinate (`#2+`, `is_synthetic = 2`, capped below `candidates[0].score - 0.05f`, `frequency >= 1000`) alternatives inserted ahead of completions when the only match is ultra-rare or rule-synthesized (never on `DynamicStore` user words).
     - Runs `findClosestWords()` (retaining previous non-empty stroke candidates at `-0.5 * overtypeLen` and probing symmetric `ADJACENT_T9_KEYS` at `-1.5` base penalty) when `candCount == 0`.
   - **Bilingual Coordination (`DawgEngine`):** Runs `primary` and (when `config.bilingual_enabled != 0 && secondary.isLoaded()`) `secondary` engines, merging candidates with `SECONDARY_LANG_PENALTY = 0.55f` ordered by `(is_completion ASC, is_synthetic ASC, score DESC, frequency DESC)` (`exact (0,0) > morph (0,1) > typo guess (0,2) > longer completion (1,*)`) for both `pushStroke` and `getNextWordCandidates`.
   - **Idle NWP & Sentence Starters (`T9SingleEngine::getNextWordCandidates` + `SentenceStarters`):** Combines `OPENT9T1` trigram Stupid Backoff to `OPENT9N1` bigram with `DynamicStore::findNextWordsByTrigram` (`score + 0.55f` unmerged) and `DynamicStore::findNextWords` (`score + 0.40f` unmerged). When `isSentenceStart == true` (empty field or after `.`, `!`, `?` + space), `!isPasswordMode`, and `!EditorContextHelper.isNoSuggestionField(currentEditorInfo)` (suppressing email/URI/filter fields), `OpenT9InputMethodService` serves blacklist-filtered `SentenceStarters` (`isIdlePrediction = true`).

2. **Kotlin Prediction & Composing Pipeline:**
   - `T9ComposingCoordinator`: Prepares preceding context words on first stroke (`prepareComposingContext` → `NativeEngineBridge.setContextWords(prev2, prev1)`), commits words/candidates/NWP chips (`commitWord`, `commitNextWordCandidate`), records commit history (`DeleteController`) + unigram/bigram/trigram usage + explicit-pick session recency (`LearnedWordsRepository`, `usageWeight = 3` and `recordExplicitPick` on explicit candidate index `> 0`), resets composing state, updates shift & auto-caps, and refreshes Idle NWP when `addSpace == true`.
   - `CandidateResolver`: Queries `NativeEngineBridge.getCandidates()`, applies active language orthography (`IndonesianOrthography` if `"ID"`, else `EnglishOrthography`) plus complementary secondary-language post-processing when `NativeEngineBridge.isBilingualEnabled` is active (`EnglishOrthography.restoreBilingualContractions` for `"ID"` without altering standalone `"i"`, or `IndonesianOrthography.processCandidates` for `"EN"`), filters `NativeEngineBridge.isWordDeleted(...)`, invokes `SuggestionGuard` on empty results, and promotes `preferredWord` if restoring.
   - `EnglishOrthography`: Restores fallback contractions (`dont` $\to$ `don't`, `im` $\to$ `I'm`, etc.), standalone `i` $\to$ `I`, and expands ambiguous pairs (`lets`/`let's`, `its`/`it's`, `ill`/`I'll`, `hell`/`he'll`, `wed`/`we'd` contraction-first; `were`/`we're`, `well`/`we'll`, `shell`/`she'll`, `shed`/`she'd`, `id`/`I'd` base-first) when not already present in `OPENT9D2` results (capped at `16` candidates; `toCanonical` strips `'`, `’`, and `-`).
   - `IndonesianOrthography`: JVM/fallback companion synthesizing up to `3` productive suffix compounds (`-kannya`, `-inya`, `-annya`, `-nya`, `-kan`, `-lah`, `-kah`, `-an`, `-in`, `-ku`, `-mu`, `-i`, and lexicalized `-pun` only) with case-insensitive deduplication, root-digit verification, and invalid combination guards (native C++ handles full `OPENT9D2`-backed prefix/confix assimilation).
   - `SuggestionGuard`: Holds last valid candidate/prefix state (absorbing 1-digit typos or phonotactically extending for 2+ extra digits) or projects OOV words using language-specific unigram priors + character-bigram bonus tables (`EN` / `ID`) + consonant-vowel alternation, with deterministic primary-letter fallback (`projectWordDeterministic`) if all projections are blacklisted.
   - `WordCorrectionController`: Scans active selection (`<= 32` chars, single non-whitespace token with letters) or word under cursor (`48` chars before/after window, `<= 32` chars total, apostrophe/hyphen-aware via `WordCorrectionHelper.isWordChar`), replays its letters as T9 digits through `NativeEngineBridge`, applies `matchCase`, performs atomic `beginBatchEdit()` / `deleteSurroundingText()` / `commitText()` replacement (guarded by `ignoreSelectionUpdateCount`), and records learned word usage.
   - `PredictionContextHelper`: Inspects up to `64` chars before cursor (`InputConnection.getTextBeforeCursor`); extracts preceding cleaned alphabetic token (rejecting tokens with digits) when trailing whitespace is present and no sentence terminator (`.`, `!`, `?`, optionally followed by closing quotes/brackets) precedes the whitespace.

---

## 7. EditorInfo & InputType Dynamic Routing (`EditorContextHelper.kt`)

Evaluated in `OpenT9InputMethodService.onStartInputView(info, restarting)`:
- **Password Fields (`TYPE_TEXT_VARIATION_PASSWORD`, `VISIBLE_PASSWORD`, `WEB_PASSWORD`, `NUMBER_VARIATION_PASSWORD`):** Forces `PAGE_0_TEXT` with `isT9Mode = false` (Multi-Tap ABC), suppresses `WordCorrectionController`, `DoubleSpacePeriodHelper`, and `Idle NWP`.
- **Numeric / Phone / Datetime Fields (`TYPE_CLASS_NUMBER`, `TYPE_CLASS_PHONE`, `TYPE_CLASS_DATETIME`):** Opens `PAGE_1_NUM_SYM` with `isT9Mode = false` (`sessionTextT9Mode = false`).
- **Incognito Mode (`IME_FLAG_NO_PERSONALIZED_LEARNING` or password):** Suppresses all `LearnedWordsRepository` unigram & bigram writes (`recordWordUsage`, `recordBigramUsage`).

---

## 8. Keyboard Settings Architecture & Dynamic Config Sync

### 8.1. `SettingsActivity` (`preferences.xml`)
All slider preferences use `ManualInputSeekBarPreference` (tapping or long-pressing the value badge or row opens a range-validated numeric input dialog).
- **Appearance & Theme:** `app_theme` (`system`, `light`, `dark`; applies `AppCompatDelegate.setDefaultNightMode` immediately).
- **Audio & Haptics:** `haptic_enabled` (`true`), `vibration_intensity` (`5–100ms`, default `25ms`, `ManualInputSeekBarPreference`), `audio_enabled` (`true`), `audio_volume` (`0–100%`, default `60%`, `ManualInputSeekBarPreference`), `audio_style` (`0` = Mechanical Classic, `1` = Modern Soft, `2` = Minimalist Click). Adjusting audio/haptic preferences triggers immediate live hardware haptic or Oboe audio preview (`respectRingerMode = false`, stream stopped in `SettingsFragment.onStop()`).
- **Layout & Display:** `keyboard_height` (`220–320dp`, default `260dp`, `ManualInputSeekBarPreference`), `candidate_font_size` (`14–22sp`, default `16sp`, `ManualInputSeekBarPreference`), `one_handed_mode` (`0` = Disabled, `1` = Left-Handed, `2` = Right-Handed, `3` = Middle / Quick Punctuation), `landscape_layout_mode` (`"left"` = Compact Left + Edit Panel, `"right"` = Edit Panel + Compact Right, `"center"` = Centered + Side Gutters, `"full"` = Full Width; default `"left"`), `rearrange_keyboard_layout` (launches `RearrangeLayoutActivity`, persisted under `custom_keyboard_layout`).
- **Typing Behaviors:** `default_input_mode` (`0` = Predictive T9, `1` = Multi-Tap ABC), `long_press_delay` (`200–600ms`, default `350ms`, `ManualInputSeekBarPreference`), `multi_tap_timeout` (`400–1000ms`, default `600ms`, `ManualInputSeekBarPreference`), `auto_caps` (`true`), `auto_space` (`true`), `double_space_period` (`true`), `space_scrubbing` (`true`), `space_scrubbing_sensitivity` (`normal`, `low`, `high`), `space_scrubbing_hold` (`false`, `150ms` hold toggle).
- **Dictionary & Language:** `startup_language` (`ID` / `EN`, default `ID`), `bilingual_prediction` (`false`), `slang_boost` (`true`), `decay_half_life` (`14`, `30`, `0` = Disabled, default `30`), `reset_user_dictionary` (AlertDialog confirmation → `LearnedWordsRepository.clearAll()`). *(Pending: Individual User Dictionary Editor UI).*

### 8.2. C++ `NativeConfig` Synchronization (`native_config.hpp` + `SettingsObserver.kt`)
`SettingsObserver.syncAll()` computes `touch_variance_sigma = 16.0f * density.coerceAtLeast(1.0f)` and pushes configuration changes via `NativeEngineBridge.syncConfig`, `syncBilingualMode`, and `syncAudioConfig`:
```cpp
struct NativeConfig {
    float touch_variance_sigma = 42.0f;     // Synced to 16.0dp * density
    uint32_t long_press_timeout_ms = 350;
    uint32_t multi_tap_timeout_ms = 600;
    uint8_t auto_space_enabled = 1;
    uint8_t slang_boost_enabled = 1;
    uint32_t decay_half_life_days = 30;
    uint8_t audio_enabled = 1;
    float audio_volume = 0.6f;
    uint32_t audio_style = 0;               // 0=Classic, 1=Soft, 2=Click
    uint8_t bilingual_enabled = 0;          // 0 or 1
};
```

---

## 9. Performance Targets & Current Reality

| Metric | Target Spec | Current Codebase Status |
| :--- | :--- | :--- |
| **Disambiguation Latency** | `< 0.5 ms` | Verified in `test_native_core.cpp` (`< 200 µs` target) and `eval_harness.cpp` (`final_metrics.txt`): ID `p50 = 6.16 µs` / `p99 = 22.60 µs`, EN `p50 = 5.02 µs` / `p99 = 13.64 µs`, Bilingual `p50 = 15.55 µs` / `p99 = 36.36 µs`. |
| **Prediction Quality (Held-Out)** | High Top-1 / Top-3 & Slip Recovery | Verified in `eval_harness.cpp` (`final_metrics.txt`): Clean Top-1 / Top-3 = ID `93.52%` / `99.47%` (KSPC `1.0117`), EN `94.28%` / `99.64%` (KSPC `1.0093`), Bilingual `86.76%` / `97.16%` (KSPC `1.0258`); 12px border-slip Top-3 = ID `97.49%`, EN `98.34%` (near-border FCR `< 0.9%`). |
| **Rollback Execution Time** | `< 0.01 ms` | $O(1)$ stack index decrement in `T9SingleEngine::popStroke()` / `DawgEngine::popStroke()`. |
| **Lexicon Pointer Swap** | `< 0.05 ms` | Verified in `test_native_core.cpp` via `LexiconManager::switchLanguage()`. |
| **Audio Feedback Latency** | `< 10 ms` | Google Oboe `LowLatency` shared float stream (`AudioEngine`, 48kHz Mono). |
| **Lexicon & N-Gram Assets** | Zero-copy `mmap` (`noCompress`), no strict MB cap | `en_lexicon.dawg` (`9,557,040 B` / `9.11 MB`) + `id_lexicon.dawg` (`11,384,535 B` / `10.86 MB`) + `en_bigrams.bin` (`99,688 B`) + `id_bigrams.bin` (`71,840 B`) = `20.14 MB` total (`noCompress` for `dawg` & `bin` in `app/build.gradle.kts`). |
| **Hot-Path Allocation / I/O** | 0 alloc / 0 disk I/O | `T9SingleEngine::pushStroke` uses fixed stack pools (`terminalPool`/`completionPool`/`candidatesPool`), `DynamicStore` uses in-memory T9 prefix index + `1500ms` debounced background `flushIfDirty()`. |

---

## 10. Repository Layout (Actual)

```text
t9Keyboard-V2/
├── .agents/rules/doc-sync.md                         # Contract & prd.md documentation sync rule
├── .env.example                                      # Local release keystore signing variable template
├── app/
│   ├── build.gradle.kts                              # minSdk=26, targetSdk=34, NDK 26.1, noCompress=["dawg","bin"]
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml                   # VIBRATE only, no INTERNET permission
│       │   ├── assets/dictionaries/
│       │   │   ├── en_lexicon.dawg                   # 9,557,040 B OPENT9D2 T9-digit Trie/DAFSA (EN)
│       │   │   ├── id_lexicon.dawg                   # 11,384,535 B OPENT9D2 T9-digit Trie/DAFSA (ID)
│       │   │   ├── en_bigrams.bin                    # 99,688 B OPENT9N1 mmap bigram table (EN)
│       │   │   └── id_bigrams.bin                    # 71,840 B OPENT9N1 mmap bigram table (ID)
│       │   ├── cpp/
│       │   │   ├── CMakeLists.txt
│       │   │   ├── include/                          # dawg_engine, ngram_engine, dynamic_store, lexicon_manager, spatial_scoring, multi_tap_engine, audio_engine, native_config
│       │   │   └── src/                              # Implementations + jni_bridge.cpp
│       │   ├── java/com/opent9/keyboard/
│       │   │   ├── OpenT9InputMethodService.kt       # Slim IME lifecycle wrapper
│       │   │   ├── T9ComposingCoordinator.kt         # Composing, commit, pop/rehydrate, NWP context
│       │   │   ├── KeyboardActionDispatcher.kt       # Tap/flick/long-press routing
│       │   │   ├── LandscapePanelActionHandler.kt    # Landscape edit/cursor/clipboard panel actions
│       │   │   ├── CursorSelectionCoordinator.kt     # onUpdateSelection disambiguation
│       │   │   ├── LanguageCycleHelper.kt
│       │   │   ├── CandidateRemovalHelper.kt
│       │   │   ├── EmojiActionDispatcher.kt
│       │   │   ├── ImeLifecycleConfigurator.kt
│       │   │   ├── ComposingStroke.kt
│       │   │   ├── jni/NativeEngineBridge.kt
│       │   │   ├── lexicon/LexiconLoader.kt
│       │   │   ├── prediction/                       # CandidateResolver, EnglishOrthography, IndonesianOrthography, LearnedWordsRepository, PredictionContextHelper, SuggestionGuard, WordCorrectionController, WordCorrectionHelper
│       │   │   ├── settings/                         # SettingsActivity (+SettingsFragment), SettingsObserver, RearrangeLayoutActivity, RearrangeKeyboardView, KeyboardLayoutConfig, ManualInputSeekBarPreference
│       │   │   └── ui/                               # T9KeyboardView, KeyAtlas, EmojiAtlas, LandscapePanelLayout, TouchGestureTracker + sub-trackers, Page0/1/23/Emoji/Strip/LandscapePanel renderers, controllers, themes, icons
│       │   └── res/                                  # xml/preferences.xml, xml/method.xml, values/, values-in/, layout/, drawable/, mipmap-anydpi-v26/
│       └── test/java/com/opent9/keyboard/            # 23 JVM / Robolectric unit, integration & contract test suites (18 root + 5 prediction/)
├── native_tests/                                     # test_native_core.cpp, test_suggestion_quality.cpp, simulated_speed_typing.cpp, detailed_ram_profile.cpp, eval_harness.cpp, data/
└── tools/
    ├── check_doc_sync.sh                             # Contract & prd.md sync verification script
    └── dawg_compiler/                                # dawg_builder.cpp, ngram_builder.cpp, lexicon_extractor.cpp, en_curated.tsv, id_curated.tsv, en_bigrams.tsv, id_bigrams.tsv
```

---

## 11. Implementation Status & Remaining Gaps

### Completed (Beyond Original PRD Scope)
- Modularized IME architecture (`T9ComposingCoordinator`, `KeyboardActionDispatcher`, `CursorSelectionCoordinator`, `ImeLifecycleConfigurator`, dedicated renderers & gesture sub-trackers).
- Retrospective word correction (`WordCorrectionController`) & language-specific orthography (`EnglishOrthography`, `IndonesianOrthography`, `SuggestionGuard`).
- Interactive Row 4 & Column 4 key rearrangement (`RearrangeLayoutActivity`, `RearrangeKeyboardView`).
- 5-column calculator-style Page 1 with scrollable operator column & 10-unit Gboard-style Page 2/3 symbols.
- Light / Dark / System theme support (`KeyboardTheme`), One-Handed mode, landscape height clamping, tablet ergonomic centering, and `ManualInputSeekBarPreference`.
- Configurable Spacebar scrubbing sensitivity & 150ms hold option (`SpaceScrubTracker`).
- Legacy Page 0 Key 15 (`EMOJI_DOT`), old Page 1 flick IDs, and 3×3 `symbolLayers` dead code removed; `ContractConsistencyTest` + `tools/check_doc_sync.sh` added.
- **Prediction Phase 1:** Unified Log-Linear scoring, multi-key `SpatialScorer` border hypotheses, DPI-normalized `touch_variance_sigma` (`16dp * density`), `DynamicStore` in-memory T9 prefix indexing + debounced async `flushIfDirty()`, fixed-stack `T9SingleEngine::pushStroke` pools, `LexiconManager` `is_mmap` safety, `std::shared_mutex` JNI guard, and complete `reset_user_dictionary` cleanup (`LearnedWordsRepository.clearAll()`).
- **Prediction Phase 2:** T9-digit-indexed trie (`OPENT9D2` with bottom-up suffix sharing for terminal-less nodes at `depth > 6`, naturally 48-byte/16-byte aligned, quantized `log_freq`, `LEX_FLAG_SLANG`, cached depth `<= 6` prefix completions, `Word` display forms with apostrophes/hyphens), `DynamicStore` canonical normalization, removal of Kotlin hardcoded homograph promotions, and character-bigram fallback tables in `SuggestionGuard`.
- **Prediction Phase 3:** Next-Word Prediction (`OPENT9N1` `mmap` bigram tables + `DynamicStore` personal user bigrams), `NgramEngine`, `PredictionContextHelper`, Idle NWP suggestion strip (`isIdlePrediction` non-highlighted chips), and contextual T9 disambiguation (`setContextWord`).
- **Prediction Phase 4:** Bilingual code-switching (`bilingual_prediction` preference + `DawgEngine` `primary`/`secondary` coordinator with `SECONDARY_LANG_PENALTY = 0.55f`) and sentence-level regression + p99 latency benchmark (`test_native_core`).
- **Prediction Phase 5 (Dynamic Length-Ratio & Soft-Recency Tuning):** Progressive length-ratio completion penalty & dynamic `maxExtraDelta` window in `dawg_builder` and `T9SingleEngine`, cross-beam tiered `completionPool`, non-terminal `DynamicStore` isolation from `terminalPool`, exact-digit priority (`edit_count == 0`), $\sqrt{\text{strokeLen}}$-normalized spatial scoring, 6-hour soft session recency bonus with exact-length guard, and weighted explicit candidate pick promotion (`weight = 3` for `index > 0`).
- **Button & Gesture Consistency Hardening:** Incognito/password isolation in `MultiTapController`, preserved session `isT9Mode` and password/numeric guards across page switches, `FlickDisambiguator.isLongPressSupported` scoping (settings long-press restricted to Page 0 Key 12 `?123`), long-press vs flick & space-scrubbing guards in `TouchGestureTracker`, multi-tap commit unification on flick/long-press/repeat-delete, Emoji `DEL`/`SPACE` behavioural parity, Idle NWP `TITLECASE` key label fix, One-Handed Page 0 gutter hit-testing guard, and preserved Page 0 `digitValue` metadata on Page 1 reload.
- **Landscape Compact + Utility Panel (`Opsi 2`):** Ergonomic compact Page 0/1 sizing (`<= 440dp`) paired with `LandscapePanelLayout` / `LandscapePanelRenderer` / `LandscapePanelActionHandler` (Undo/Redo, 4-way Cursor D-Pad, Home/End, Select All, Copy/Cut/Paste, Swap Dock Side, Emoji, Hide IME, plus centered split gutters including `Tab`), `landscape_layout_mode` preference, portrait-only `one_handed_mode` scoping (`!isLandscape`) so landscape always preserves `landscape_layout_mode`, clamped `T9` pill width (`[38dp, 56dp]`), and readable landscape typography floor (`rowScale >= 0.78`).
- **Engine, Bridge, Orthography & Layout Reliability Hardening:** Strict weak ordering scalar sort keys in `DawgEngine`/`T9SingleEngine`, T9 digit-length `lenDelta` for apostrophe/hyphen words, context/slang preservation in `collectBestCompletions`, canonical bilingual deduplication, `DynamicStore` blacklist LRU protection + prefix unindexing + single-lock `recordUsage`, UTF-8 `ByteBuffer` decoding with synchronized JNI buffers, lock-free `AudioEngine::playClick` stream health guard, versioned `LexiconLoader` fallback cache, bilingual `CandidateResolver` + root-digit-verified `IndonesianOrthography` synthesis, `WordCorrectionController` digit-aware orthography + batch-edit selection sync, `BreakIterator` grapheme cluster deletion in `DeleteController`, `ACTION_DOWN` spatial coordinates on `TouchGestureTracker`, vertical `SPACE_0` margin tolerance in `KeyAtlas`, zero-allocation `EmojiAtlas` recent tab reads, live audio/haptic preview in `SettingsActivity` (with hardware amplitude scaling), and `AudioManager.RINGER_MODE_NORMAL` check in `KeyboardFeedbackManager`.

- **OS Subtype & Spatial Symmetry Hardening:** Added `in_ID` subtype in `method.xml` paired with `onCurrentInputMethodSubtypeChanged` sync in `OpenT9InputMethodService` / `LanguageCycleHelper`; fixed `T9_NEIGHBORS` 8-direction symmetry in `spatial_scoring.cpp`; untracked `.env` in favor of `.env.example`.
- **Prediction Phase 6 (Posterior Spatial, Scoring Calibration & Smoothed N-Gram Expansion):** Replaced raw isotropic spatial log-likelihood with normalized `log10` posterior + anisotropic $(\sigma_x, \sigma_y)$ in `SpatialScorer`; calibrated `DawgEngine` (`WEIGHT_SPATIAL = 1.25f`, single `EDIT_PENALTY_PER_SWITCH = 0.55f`, removed `1.40f` double-penalty offset, isolated `slang_boost_enabled` to `LEX_FLAG_SLANG`); replaced heuristic bigram boost in `ngram_builder.cpp` with add-$k$ smoothed conditional probability (`NGRAM_PROB_SCALE = 160.0f`) and expanded `en_bigrams.tsv` (`7,239` pairs) & `id_bigrams.tsv` (`5,201` pairs); added `native_tests/eval_harness.cpp` and held-out datasets in `native_tests/data/`.

- **Phase 1–5 Algorithm & Product Hardening (`v3.0.2+`):** Added `eval_harness --check-baseline` regression gate; removed `DynamicStore` OOV `hit_count` double-counting and normalized `findClosestWords()` spatial scale; added `SpatialScorer` online per-key EMA centroid adaptation (exact-match guarded, clamped `±18%`, auto-reset on layout shift), adaptive 2-edit recovery (`strokeLen >= 4`, `MAX_TWO_EDIT_BEAMS = 6`), and transposition/double-tap fallback; added `DawgEngine` adaptive bilingual language prior (`[0.20f, 0.78f]`) and separate `OPENT9T1` trigram Stupid Backoff (`en_trigrams.bin` / `id_trigrams.bin` + `tools/dawg_compiler/trigram_builder.cpp` + `expand_ngram_corpus.py`); added lock-free 8s Oboe audio auto-idle + shared FIFO async executor; synced `startup_language` changes through `switchLanguageTo`; enforced fail-fast `.env` release signing in `app/build.gradle.kts`; added `UserDictionaryActivity` JNI bindings/UI, complete `values-in/` `strings.xml` + `arrays.xml` localization parity (with hardcoded dialog/toast extraction), and `KeyboardAccessibilityHelper` (`ExploreByTouchHelper`) TalkBack support on `T9KeyboardView`.
- **Stage 1–2 N-Gram, Morphology, Typo & Center-Strip Upgrade:** Expanded `en_bigrams.bin` (`1.23 MiB`), `id_bigrams.bin` (`1.91 MiB`), `en_trigrams.bin` (`6.08 MiB`), and `id_trigrams.bin` (`7.35 MiB`) from open-licensed Tatoeba + OPUS QED/GlobalVoices/Wikimedia corpora (strictly held-out verified) with validated `--smooth-k`/`--max-per-*` flags in `ngram_builder.cpp`/`trigram_builder.cpp` (Idle NWP Top-1: EN `8.30%`→`16.40%`, ID `6.48%`→`11.14%`); added `DynamicStore` personal trigrams (`.trigrams` backward-compatible file) with canonical case-insensitive dedup + `strnlen`/null-termination hardening + `explicitPickTimestamp` cleanup on `removeWord()` + `SentenceStarters` (guarded by `EditorContextHelper.isNoSuggestionField`) + JNI bindings; added `indonesian_morphology.hpp/.cpp` (K/T/S/P assimilation, confixes, clitics, slang-gated colloquial prefixes/suffixes, rejecting `peN-`/`per-`/`se-` + `-lah`/`-kah`); added 4-tier bilingual merge ordering (`exact > morph > typo guess > completion` via `is_completion` & `is_synthetic`, lifting Bilingual Clean Top-1 `86.76%`→`92.91%` / Top-3 `99.76%`); fixed symmetric 8-direction `ADJACENT_T9_KEYS` and added fair per-position `probeStructuralTypos()` (`64`-entry stack pool) + `probeOmissionMatches()` + subordinate rare/synthetic fallback (excluding `DynamicStore` user words); centered logical `#0` visually in the suggestion strip during active composing/correction using symmetric alternating slots `[..., #3, #1, #0, #2, #4, ...]` anchored to `stripBounds.centerX()` with `Typeface.DEFAULT_BOLD` + descent-relative underline (`candidateUnderlinePaint`), kept Idle NWP / sentence starters left-aligned (`[#0, #1, #2, ...]`), suppressed stray clipped-edge dividers and ghost taps via `hitTestCandidate()`, clamped bidirectional scroll on resize/Shift, and added `CandidateCenterLayoutTest`.

- **Portrait One-Handed Middle Mode (`Model B` — Quick Punctuation Rail) & Left/Right Strip Controls:** Added `one_handed_mode = 3` (`78%` centered `PAGE_0_TEXT` with `11%` left/right gutters, min width `24dp`) reusing `LandscapePanelLayout` / `LandscapePanelRenderer` / `LandscapePanelActionHandler` via `LandscapePanelDock.PORTRAIT_MIDDLE` and `LandscapePanelAction.COMMIT_TEXT` (`⇄` cycle `3→2→1→0→3` / `⌄` Hide IME strip corners; Left `, . ? !`, Right `@ - / "`), plus `PORTRAIT_LEFT` / `PORTRAIT_RIGHT` exposing `⇄` / `⌄` side-by-side in the empty `15%` gutter strip (`0..stripHeight`), page-scoped visibility (`isVisibleOnPage()`), zero outer T9 `marginTol` bleed guard, full-width expansion on Pages 1–4 for Middle, TalkBack descriptions in `KeyboardAccessibilityHelper`, EN/ID `arrays.xml` parity, and `PortraitMiddleModeTest`.

### Pending / Known Gaps
1. **Emoji Picker Completeness:** Implement long-press Fitzpatrick skin-tone strip and bitmap glyph caching (recent emoji/tab persistence, `Paint.hasGlyph()` filtering, `OverScroller` fling physics, adaptive `10×3` landscape grid, 5-button vector control bar, kaomoji 2-column span, and TalkBack virtual nodes are now implemented).
2. **Settings Exposure:** Expose `Retroactive Un-Commit` (`DeleteController.handleDeleteTap(..., enableRetroactiveUncommit = false)`) in `preferences.xml`.
3. **TalkBack on Rearrange View & Indonesian Conversational N-Gram Polish:** Extend `ExploreByTouchHelper` to `RearrangeKeyboardView`, and optionally ingest additional open-licensed informal Indonesian chat text to push ID Idle NWP from `11.14%` past `>= 12%` Top-1 (EN is already at `16.40%`).
