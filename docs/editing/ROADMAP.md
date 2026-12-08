# Mnemo: card editing and math roadmap (1.2.0)

This roadmap fixes four problems the owner found while using 1.1.0:

1. **The note editor is weak.** It is a set of plain text fields: Markdown, clozes and math are typed by hand and
   only checked in a preview far below the form.
2. **`$math$` isn't math.** Only `\(…\)`, `\[…\]` and `$$…$$` are, so `$x^2$` (what most people and many AI
   models write) shows as text.
3. **Long equations can't be read while studying.** Dragging sideways on a formula that is wider than the card
   swipes the card (Again or Good) instead of scrolling the formula.
4. **The bottom of equations is cut off,** even when there is room on the card.

It is written for agents: each step says what to build, where, and how to know it is done. Read
[../ARCHITECTURE.md](../ARCHITECTURE.md), `CLAUDE.md`, [ADR 0002](../adr/0002-in-house-markdown-renderer.md) (the
Markdown subset), [ADR 0004](../adr/0004-media-and-math.md) (KaTeX on Android) and
[ADR 0010](../adr/0010-desktop-with-compose-multiplatform.md) (JLaTeXMath on the desktop) first. The decisions this
work makes go in **ADR 0016** (written in E0).

**Defaults (proposed 2026-12-05, confirmed by the owner in E0 on 2026-12-06; ADR 0016):**

| Question | Proposed default | The other option |
|---|---|---|
| `$…$` support | **Parse it** in `Markdown` with Pandoc's rule: an opening `$` is followed by a non-space, a closing `$` follows a non-space and is not followed by a digit, and `\$` is a literal dollar. "$5 and $10" and "$5-$10" stay text; `$x^2$` is math. It also covers AI replies that ignore the prompt's `\(…\)` | **Normalise on save:** the editor rewrites `$…$` to `\(…\)` and stored text never changes meaning. Safer for old cards, but only cards typed in Mnemo's editor benefit (not imports, not AI output, not Smart Extract queue edits) |
| Old cards that change meaning | **No data migration.** A card that had two loose `$` that now pair up shows as math; `\$` fixes it. The release notes say so, and E4 measures how often it happens on real decks first | A one-time migration that escapes every `$` in existing notes. It rewrites synced rows on every device (`sync_changes`), so only if E4's audit finds many hits |
| Third-party editor | **In-house first.** Keep Markdown as the stored text and make the field better (toolbar, highlighting, undo, layout). A WYSIWYG editor is a **time-boxed spike** (E5, two days) that is adopted only if it passes a byte-for-byte round-trip test | Adopt [Compose Rich Editor](https://github.com/MohamedRejeb/compose-rich-editor) (Apache-2.0, KMP, `setMarkdown` / `toMarkdown`). Its Markdown dialect is not ours: clozes, `\(…\)`, `![](media:…)` and `[sound:…]` must survive a round trip unchanged, or editing an imported Anki card corrupts it |
| Long formulas while studying | **Both:** a formula that is wider than the card scrolls sideways **and** the swipe ignores drags that start on it (E2); a full-screen formula viewer with zoom is the fallback that always works (E3) | Only the viewer (simpler, but a tap or button for every long formula) |
| Long inline `\(…\)` | **Shown like display math** (a scrolling line of its own) when it is wider than the text column | Scale it down to fit (unreadable past a point) |
| Android math renderer | **Keep KaTeX in the WebView** and fix it. Native math on Android (a JLaTeXMath port) would fix sizing and gestures at the root but the ports are unmaintained and KaTeX covers more TeX | Revisit after 1.2.0 if the WebView keeps causing trouble |
| New dependencies | **None** unless E5 adopts an editor | — |

Owner-only tasks are marked **(owner)**.

---

## What is already in the codebase (verified 2026-12-05)

| Piece | Where | What it means for this work |
|---|---|---|
| Note editor | `NoteEditorScreen` / `NoteEditorViewModel` / `NoteEditorUiState` (`:feature:create`). Fields are `OutlinedTextField`s on `TextFieldValue` (`front`, `back`, `wrong`, `hint`), min 2 lines, `KeyboardCapitalization.Sentences`. Only Cloze has a button (`InsertCloze` → `wrapCloze`, shortcut `Shortcuts.Cloze`). The preview (`PreviewSection` → `CardFace`) sits **below** the whole form in one `verticalScroll`, with a manual Front/Back toggle | E6 replaces the fields and moves the preview |
| Other card-text fields | Smart Extract's queue edit (`SmartExtractScreen`, `EditFront` / `EditBack`, plain `OutlinedTextField` on `String`), Co-Author | Get the same field component in E6 |
| Markdown parser | `Markdown` (`:core:model/markdown`): `mathAt` knows `\(`, `\[`, `$$`; "a single `$` is literal text (prices are common on cards)" (the class comment); `ESCAPABLE` already includes `$`; `containsMath` pre-filters with `MATH_HINT = \\\(|\\\[|\$\$` | E4 adds `$…$` in `mathAt` **and** in `MATH_HINT`, or `$x$`-only cards never reach the math renderer |
| HTML for KaTeX and Anki export | `MarkdownHtml` writes every math node back as `\(…\)` / `\[…\]` | KaTeX's delimiters in `CardHtml` don't change, and exported cards get MathJax delimiters Anki understands |
| Anki import | `AnkiHtml.escapeInline` (`:core:anki`) escapes `$` only next to another `$` (`'$' -> next == '$' || prev == '$'`) | With `$…$` parsed, imported prices would turn into math: every `$` must be escaped on import (E4) |
| AI prompts | `CardGenerationPrompt`, `CoAuthorPrompt`, `PageTranscriptionPrompt`, `StudyAssistPrompt` ask for `\( … \)` / `\[ … \]` | Unchanged; the parser just stops failing when a model writes `$…$` anyway |
| Android math | `KatexMathRenderer` (`:core:ui/androidMain`): a WebView per card side with math, height `heightPx.dp` from the page's `report()` = `Math.ceil(#content.getBoundingClientRect().height)`. `CardHtml`: `body { line-height: <px> }`, `.katex-display { margin: 8px 0; overflow-x: auto; overflow-y: hidden; }`, KaTeX 0.18.9 | Suspects for the clipping (E1) and for the scroll fight (E2) |
| Desktop math | `JLaTeXMathPainter` draws a bitmap with `depthPx`. `MarkdownText`: `DisplayMath` is a `horizontalScroll` row; an inline formula is a `Placeholder(width, ascent, AboveBaseline)` whose picture **hangs below the placeholder by its depth** (`wrapContentSize(unbounded = true)`), so the text's layout doesn't reserve that depth | The depth of a formula on the last line is drawn outside the `Text`'s bounds and clipped by the card's `verticalScroll` (E1) |
| Study card | `SwipeableCard` (`:feature:study/component`): `pointerInput` + `detectHorizontalDragGestures` over the **whole card** once revealed, every change consumed; past 30 % of the width it rates Again/Good. `FlashCard`: a `clickable` `Surface` (tap flips) with `CardFace` in a `verticalScroll` | Any sideways drag on a formula is a swipe (E2). A tap on a formula is a flip, so the viewer needs a button (E3) |
| Zoom and pan | `ZoomState`, `PdfPageViewerContent` (`:feature:create`, PDF P8: + / − / 0, Shift + arrows) | The pattern for the formula viewer (E3); the shared part moves to `:core:ui` |
| Screenshots | Desktop: `card_math_front_light`, `card_math_back_dark`, `card_math_cloze_light` (`:core:ui` `src/desktopTest/screenshots`). Android: none for math, because **Robolectric can't run a WebView** | Desktop fixes are checked with Roborazzi; Android ones need a device or an instrumented test (`app/src/androidTest`) |

### The editor's problems as seen in the code (owner: confirm or add to this list in E0)

- No formatting help: bold, italic, lists, math, images in text are typed by hand. Only Cloze has a button.
- No highlighting: `{{c1::…}}`, `\(…\)` and Markdown markers look like the rest of the text, so a missing brace
  shows up only in the preview.
- The preview is below the form: on a phone the user scrolls past every field to see it, and must switch
  Front/Back by hand.
- No reliable undo/redo on Android (`TextFieldValue` fields keep no history of their own).
- Phone keyboards hide `\`, `{`, `}`, `^`, `_` on their second or third symbol page, which makes TeX slow to type.
- Sentence capitalisation also fires inside math and code (`\Frac` after a full stop).
- The Markdown hint is one line of supporting text under Back.

---

## Working rules

1. **Android stays shippable and the desktop stays working.** Every step ends with the Android exit check
   (`./gradlew assembleDebug testDebugUnitTest testAndroidHostTest lint verifyRoborazziAndroidHostTest`), the JVM
   module tests (`:core:model:test :core:anki:test` for E4) and `desktopTest` / `:desktop:test` for what it touches.
2. **Stored text stays Markdown.** Whatever the editor shows, `Note.fields` keeps the ADR 0002 subset, so sync,
   Anki export, search and the AI prompts are unchanged.
3. **A card that renders today renders the same after this work,** except for the documented `$` change (E4).
   Every parser change gets `MarkdownTest` cases for the old behaviour too.
4. **No Android imports in shared code** (`python3 scripts/desktop/check-android-imports.py`).
5. **Every gesture has a non-gesture route.** Swiping keeps its accessibility actions; the formula viewer has a
   visible button and a key.
6. **Android WebView changes are checked on a device.** Robolectric can't run KaTeX. Each such step names its
   device check, recorded in [`../release/qa.md`](../release/qa.md), and an instrumented test where one is possible.

---

## E0: Decisions, reproductions and ADR 0016

**Build**

- **(owner)** Confirm or change the proposed defaults above and the editor problem list.
- A shared set of test formulas, `MathSamples` in `:core:ui` `commonTest`: `\frac{a}{b}` at the end of a line,
  `\int_a^b f(x)\,dx`, `\sum_{i=1}^{n}`, `\prod`, a `pmatrix`, `\underbrace{…}_{…}`, `\sqrt{\frac{…}{…}}`, `g_y`
  (a descender), a long display formula (wider than a phone), a long inline formula, and each of them as the last
  line of a card.
- Desktop: Roborazzi screenshots of `CardFace` with each sample (`card_math_samples_*`), recorded **before** any
  fix, so E1 shows the difference.
- Android: an instrumented test in `app/src/androidTest` (or `:core:ui`'s own `androidDeviceTest` if the plugin
  allows) that loads `CardHtml.document(sample)` into a WebView and asserts the reported height is at least the
  bottom of the lowest `.katex` element (`max(el.getBoundingClientRect().bottom)` through the bridge). It fails
  today if the clipping theory holds. Also a manual reproduction on a phone, recorded in `qa.md`: which samples are
  cut, and what dragging on a long formula does.
- Confirm the swipe cause on each platform: on Android, whether the WebView ever scrolls a `.katex-display` before
  the card moves; on the desktop, whether a mouse drag or a touchpad scroll on `DisplayMath` moves the card.
- **ADR 0016** "Card editing and `$` math": the settled defaults, why `$` is now math (reverses the class comment
  of `Markdown`), the editor choice (or "decided in E5"), the formula viewer.

**Done when** the owner has answered, ADR 0016 is in `docs/adr/` (and its README and `docs/README.md`), the sample
screenshots and the Android test exist, and the reproduction notes name the cause of each of the four problems.

**Status (2026-12-06):** done, except the check on a real phone (`qa.md` §1.6). The owner accepted the defaults and chose the preview pinned under the field (E6).
`MathSamples`, the `card_math_samples_*` screenshots, `KatexHeightTest` and `KatexSwipeTest` (`app/src/androidTest`,
run on an emulator) and `SwipeOnFormulaTest` (`:feature:study` `desktopTest`) exist; the causes are ADR 0016 "As found
(E0)". Two findings changed the steps below: on Android the page's height is right and the cut is ink below KaTeX's
box with no room under it (E1), and on the desktop only a **mouse** drag swipes, while a long inline formula is cut
off at the right edge (E2).

---

## E1: Equations are never cut off (problem 4)

**Build**

- **Android** (`CardHtml`). E0 found that the reported height already holds every formula's TeX box and no display
  box cuts anything; what is cut is ink drawn *below* the TeX box (the `\underbrace` label), because the page leaves
  no room under the last line (ADR 0016). So:
  - Give `#content` `display: flow-root` (the last block's bottom margin, 7–8 px, stays inside it, so the page no
    longer scrolls vertically inside its view) and a bottom padding of a few px; tune it with `KatexHeightTest`'s ink
    check. Measuring the lowest `.katex` bottom instead would change nothing. Keep `ResizeObserver` and
    `document.fonts.ready`.
  - `.katex-display { overflow: auto hidden; padding: 0.25em 0; }` stays a good idea (KaTeX's documentation warns
    that `overflow-y: hidden` cuts tall glyphs), though no sample was cut by it.
  - The fixed `line-height` on `body` didn't cut anything in E0: the line boxes grow around KaTeX's struts.
- **Desktop** (`MarkdownText`):
  - An inline formula's depth must count in the layout. Options: a `Placeholder` of the full height with
    `PlaceholderVerticalAlign.TextCenter` adjusted by the depth, or keep `AboveBaseline` and pad the `Text` at the
    bottom by the deepest formula on its last line (from `onTextLayout`). Pick whichever keeps the baseline right in
    the screenshots.
  - `DisplayMath` keeps its size; check that its `horizontalScroll` clips nothing vertically.

**Done when** every sample in `MathSamples` shows whole: the desktop screenshots are re-recorded and compared by
eye, the Android instrumented test passes, and the phone check in `qa.md` has no cut formula. `card_math_*`
baselines change only where something was cut before.

**Status (2026-12-06):** built; open: the check on a real phone (`qa.md` §1.6). As built (ADR 0016 "As built (E1)"):
on Android `#content` is `flow-root` with no trailing margin, a 4 px bottom padding and `overflow-y: clip`
(`KatexHeightTest` passes on the emulators); `.katex-display` is unchanged, since no sample is cut by it. On the
desktop an inline formula deeper than its line is followed by an empty `TextTop` strut glued on with a word joiner
(`MathInlines`, `PlaceholderLine`, pinned by `InlineMathLayoutTest`); the picture's own placeholder and the baseline
are as before. The lines of `card_math_front_light`, `card_math_back_dark` and `card_math_cloze_light` that hold an
`\int_0^1` or a fraction are a few pixels taller: those formulas reached into the next line or, on a text's last line,
below the text, which clips them in the study card. A formula wider than the column loses its strut after layout, since it would wrap onto an empty line (it is cut at
the right edge until E2).

---

## E2: Long equations scroll instead of swiping the card (problem 3)

**Build**

- **A way for the card to know where formulas scroll.** A small registry in `:core:ui/card`
  (`LocalSwipeExclusions` or similar): a composable reports the rectangles, in window coordinates, where a
  sideways drag belongs to it. `SwipeableCard` reads it and **does not start a swipe for a drag that begins inside
  one** (it waits for the down event, checks the position, and only then calls its slop detector). Vertical drags
  still scroll the card.
- **Desktop / common:** `DisplayMath` registers its box when the picture is wider than the box. Touchpad and
  Shift + wheel scroll it as today, and so does a touch drag (E0). What swipes today is a **mouse** drag: Compose's
  scrollables ignore mouse drags on the desktop, so the card's detector takes it. Un-ignore `SwipeOnFormulaTest`'s
  mouse case; whether a mouse drag should also scroll the formula is a choice for this step.
- **Android:** E0 confirmed that the card wins (`KatexSwipeTest`: the card moved 212 dp, the formula 0.8 px). Compose's
  interop (`PointerInteropFilter`) lets the card's detector claim a move before the view can keep it, so the fix
  most likely has to be on the card's side (ADR 0016). The page measures every `.katex-display` (and every wide inline formula, below) whose `scrollWidth`
  is greater than its `clientWidth`, and sends their rectangles through the bridge whenever the layout changes
  (same `ResizeObserver`). `KatexMathRenderer` turns them into window rectangles and registers them. The WebView
  then gets the drag and scrolls the formula itself.
- **Show that a formula scrolls:** a fade at the edge that has more (CSS mask on Android, a gradient on the
  desktop), so the user knows to drag it.
- **Long inline formulas:** on Android, after KaTeX renders, a `.katex` that is wider than the column gets a class
  that makes it a block with `overflow-x: auto` (it then behaves like display math, including the registry). KaTeX
  already wraps a long inline formula at its operators; only one that can't break (an `\underbrace`, a matrix) is
  wider, and today it makes the whole page scroll sideways. On the desktop, an inline picture wider than the text
  column is laid out like `DisplayMath`; today it is cut off at the right edge (`card_math_samples_long_inline`).
- Check that **vertical** scrolling of a long card also works when the drag starts on the WebView; fix it if the
  WebView takes it.

**Done when** on a phone (recorded in `qa.md`) a long display formula and a long inline formula scroll sideways
under the finger without moving the card, a drag elsewhere on the card still swipes, and a long card scrolls
vertically from anywhere. A `:feature:study` test drives `SwipeableCard` with a registered rectangle (a drag inside
does not rate, one outside does); the desktop has the same test with `DisplayMath` (`SwipeOnFormulaTest`, its mouse
case no longer ignored), and `KatexSwipeTest` passes on a device.

**Status (2026-12-06):** built; open: the check on a real phone (`qa.md` §1.6). As built (ADR 0016 "As built (E2)"):
`SwipeExclusions` / `Modifier.swipeExclusion` / `Modifier.horizontalSwipe` in `:core:ui/card` (`SwipeableCard` provides
the registry through `LocalSwipeExclusions`); a place registers only while it scrolls. On the desktop display math,
code blocks and inline formulas wider than the column (now on a scrolling line of their own) fade the edge that has
more and also scroll under a **mouse drag**, so the release doesn't flip the card. On Android the page reports its
scrolling rectangles (`onScrollers`), marks an inline formula with an unbreakable piece wider than its line `.wide`
(a scrolling block), fades the edges with a CSS mask, and the view claims a sideways drag that starts on a formula
(`SidewaysDragClaim`). `long_inline` turned out to wrap on Android; the new sample `wide_inline` is the one that made
the page scroll sideways. `KatexSwipeTest` (rewritten around the shared detector, with a flip and a scrolling face) and
`KatexHeightTest` pass on API 35 and API 29 emulators. The desktop baselines that change (`long_display`, `long_inline`,
the new `wide_inline`) are re-recorded on CI.

---

## E3: Full-screen formula viewer

**Build**

- An expand button (`MnemoIconButton`, `MnemoIcons.OpenInFull` or similar, tooltip on the desktop) at the corner of
  every formula that is wider than its space or taller than a set height. A tap on the formula itself keeps
  flipping the card.
- The viewer, a full-screen dialog: the formula large, pinch and drag to zoom and pan, double tap to fit, and on the
  desktop + / − / 0 and Shift + arrows (move the shared part of `ZoomState` from `:feature:create` to `:core:ui`).
  Android renders it in a WebView sized to the formula; the desktop draws a larger JLaTeXMath picture.
- Also reachable without the button: a `Shortcuts` entry (and the `?` sheet) that opens the first long formula on
  the shown side, and a custom accessibility action on the card.

**Done when** each long sample opens in the viewer on both platforms, zoom and pan work by touch and by keys, the
viewer has a screenshot test on the desktop and a Compose test of its controls, and the phone check is in `qa.md`.

**Status (2026-12-06):** built; open: the check on a real phone (`qa.md` §1.6). As built (ADR 0016 "As built (E3)"):
`LongFormulas` / `LocalLongFormulas` / `Modifier.longFormulas` in `:core:ui/card` (a formula on a line of its own that
scrolls sideways or is taller than 120 dp; only where the study screen provides the registry), `FormulaButton` at the
end of each (outside the scroller; on Android in room the page keeps, the formulas and their TeX sent through
`onFormulas`), `FormulaViewer` with `MathRenderer.RenderFormula` (a 2× JLaTeXMath picture on the desktop, a WebView sized
to the formula on Android, scaled by Compose, which stays sharp), `ZoomState` / `zoomGestures` moved to `:core:ui/zoom`
(the PDF viewer uses them, and gains the double tap), F (`Shortcuts.OpenFormula`, in the `?` sheet) and a "Show formula
full screen" accessibility action on the card. Tests: `FormulaViewerTest`, `FormulaViewerStudyTest`,
`KatexFormulaViewerTest`; the desktop screenshots `formula_viewer_*` and `card_math_formula_buttons` are new.

---

## E4: `$…$` is math (problem 2)

**Build** (assuming "parse it" is confirmed; with "normalise on save" this step is only the editor rewrite in E6)

- `Markdown.mathAt`: `$…$` inline by the Pandoc rule in the table, after `$$` is tried. `\$` stays a literal
  dollar (it is already in `ESCAPABLE`). A `$` inside code spans and fences stays text.
- `MATH_HINT` matches a single `$` too, so `containsMath` sends `$x$` cards to the math renderer.
- `Markdown.plain` and the card browser's text keep the TeX source, as for `\(…\)`.
- `AnkiHtml.escapeInline` escapes every `$` on import (Anki shows `$` literally), and `MarkdownHtml` writes `\$`
  back as `$` on export. `[$]…[/$]` LaTeX tags keep working.
- `MarkdownTest`: `$x$`, `$x^2 + y^2$`, prices (`$5 and $10`, `$5-$10`, `costs $5.`), `\$`, `$ x $` (spaces, not
  math), `$` inside code, `$$…$$` unchanged, a cloze containing `$x$`. `AnkiHtml` tests for prices on import and a
  round trip of `\$`.
- **Audit before release:** run the new parser over the Anki fixtures in `core/anki/src/test/resources` and over a
  real collection **(owner)** (a `desktopTest` helper that reads a data folder given by an environment variable and
  lists notes whose rendering changes). If the count is high, revisit the migration row of the defaults table.
- Editor hint and help text mention `$…$` and `\$`.

**Done when** the tests pass on the JVM, a `$x^2$` card renders as math on both platforms (desktop screenshot,
Android device check), Anki import of a card with prices still shows the prices, and the audit result is noted in
ADR 0016.

**Status (2026-12-06):** built; open: the check on a real phone and the owner's audit of real collections (`qa.md`
§1.6). As built (ADR 0016 "As built (E4)"): Pandoc's rule in `Markdown.dollarMathAt` (only the first `$` after the
opener can close it), `MATH_HINT` matches `$`, `AnkiHtml.escapeInline` escapes every `$`, and
`Markdown.parse(text, dollarMath = false)` reads text as 1.1.0 did for the audit: `DollarMathAuditTest` (the Anki
fixtures have no `$`, nothing changes) and `DollarMathAudit` (`:core:data` `desktopTest`, `MNEMO_DOLLAR_AUDIT` = a data
folder, `mnemo.db` or backup `.zip`). New desktop screenshot `card_math_dollar_light`; the editor's hint names `$math$`
and `\$`.

---

## E5: Spike: a third-party rich text editor (time-boxed, two days)

**Build** (on a throwaway branch)

- Try Compose Rich Editor (or another KMP editor with a free licence) in the note editor.
- A round-trip test over real card text: plain Markdown, every cloze form (`{{c1::a}}`, `{{c1::a::hint}}`, nested
  formatting inside), `\(…\)`, `\[…\]`, `$$…$$`, `![](media:<sha256>)`, `[sound:media:…]`, the Anki fixture notes
  after import. `toMarkdown(setMarkdown(x)) == x` byte for byte, or the gap is listed.
- Note: size added to the APK and the desktop image, R8 rules needed, whether it runs on both targets, IME
  behaviour on Android (Gboard, Samsung), and how clozes and math would be shown and edited.

**Done when** ADR 0016 records the result: **adopt** (only with a lossless round trip on everything above; then E6
is built on it, with its entries in `NOTICE` and `app/config/libraries`, and `scripts/fdroid/check-foss-deps.py`,
`:desktop:suggestRuntimeModules` and the R8 build checked) or **don't** (E6 as written below). The spike's code is
not merged.

**Status (2026-12-07):** done: **don't** (ADR 0016 "As found (E5)"). Compose Rich Editor 1.2.1 gave back 43 of 56
card texts unchanged. Clozes, `media:` images, `[sound:…]` and the Anki fixture fields survived. `$…$` and prices
lost their dollars, a `_` in TeX became `*`, and quotes and code fences were dropped; `_x_`, `*` bullets and hard
breaks were rewritten. It shows clozes and math as raw source anyway. It needs Kotlin 2.4's stdlib and Material3
1.12. Size, R8 and IME weren't measured once the round trip had failed. The code and the full report are on the
unmerged branch `spike/e5-rich-editor` (`RichEditorRoundTripTest`, `docs/editing/e5-round-trip.md`). E6 is built
in-house as written; no dependency is added.

---

## E6: A better editor field (problem 1)

**Build** (in-house; adapt if E5 adopted an editor)

- **`CardTextField`** in `:core:ui/editor`: one component for every card-text field (note editor, Smart Extract's
  queue edit, Co-Author), on `TextFieldState` (`BasicTextField(state)`), which brings undo and redo on every
  platform. Move `NoteEditorUiState`'s `TextFieldValue`s to `TextFieldState`s held by the ViewModel (or keep strings
  in the state and the `TextFieldState` in the screen, whichever keeps `SavedStateHandle` restore working).
- **Highlighting** with an `OutputTransformation` (styles only, the text is unchanged): cloze braces and numbers,
  math source (mono, tinted, with the delimiters muted), Markdown markers muted, `media:` references shortened to a
  chip-like label. It reads the same `Markdown` tokens as the renderer, so what is highlighted is what renders.
- **A formatting toolbar** (`MarkdownToolbar`) above the keyboard on a phone and above the field on the desktop:
  bold, italic, code, bulleted and numbered list, inline math, display math, cloze (cloze notes; the next number,
  like `wrapCloze`), link, image, sound. Each wraps the selection or inserts at the cursor with the cursor placed
  inside. Keys: `Shortcuts` entries for bold (primary + B), italic (primary + I), inline math, display math and the
  existing cloze key, listed in the `?` sheet. **No menu-bar items** for them (`CLAUDE.md`: the menus hold no
  editing commands).
- **Small typing helpers:** Enter in a list item continues the list (Enter on an empty item ends it); no sentence
  capitalisation right after `\` or inside math and code (switch `KeyboardCapitalization` by the cursor's span, or
  turn it off for the back field and keep it on the front).
- **Preview where it can be seen:** on a wide window (`LocalWindowLayout`), editor and preview side by side, the
  preview following the field that has focus (front field → front side, back → back). On a phone, a collapsible
  preview pinned under the field being edited (the owner's choice in E0).
- Keep `editorFieldColors()`, the existing labels and strings; new strings go in `:feature:create` and `:core:ui`
  `strings.xml`.

**Done when** the note editor, the Smart Extract queue edit and Co-Author use `CardTextField`; undo and redo work
on Android and the desktop; the toolbar and keys are covered by Compose tests (`androidHostTest` and a desktop test
for the keys); `create_editor_*` screenshots are re-recorded; `DesktopAppTest`'s editor path still passes.

**Status (2026-12-07):** built; open: the check on a real phone's keyboard (`qa.md` §1.7) and the desktop pass
(`docs/desktop/qa.md` §5.6). As built (ADR 0016 "As built (E6)"): `Markdown.spans` (`:core:model`, the parser's own
tokens with their offsets), `CardTextField` / `MarkdownHighlight` / `MarkdownToolbar` / `MarkdownEdits` in
`:core:ui/editor`, `NoteEditorUiState`'s fields are `TextFieldState`s held by the ViewModel, the preview is pinned
under the field edited last on a narrow window and beside the editor on a wide one, and the keys are
`Shortcuts.Bold` / `Italic` / `InlineMath` (⌘⇧M) / `DisplayMath` (⌘⇧D). **Co-Author has no card-text field** (its
suggestions are added or discarded, not edited, and its message box is a chat message), so it keeps its field. Tests:
`MarkdownSpansTest`, `MarkdownEditsTest`, `HighlightPlanTest`, `CardTextFieldKeysTest` (desktop), `NoteEditorScreenTest`
(Robolectric); new screenshots `create_editor_highlight_{light,dark}` and `create_editor_wide_light`.

---

## E7: Help with typing math

**Build**

- **Live formula preview:** when the cursor is inside a math span, a small rendered preview of that formula (the
  platform's `MathText`) shows under the field, so a TeX mistake shows at once without scrolling to the card
  preview. On the desktop it can be a popup next to the cursor.
- **A symbol row on phones** while the cursor is in math: `\`, `{ }`, `^`, `_`, `\frac{}{}`, `\sqrt{}`, Greek
  letters (a second page), `\cdot`, `\le`, `\ge`, `\infty`. Each inserts with the cursor in the first empty brace.
- Optional, if time allows: autocomplete of `\` commands from the list of TeX commands KaTeX supports.

**Done when** a formula typed on a phone with the symbol row shows its preview while typing, the preview hides
outside math, and a Compose test covers the row's insertions.

**Status (2026-12-07):** built; open: the check on a real phone (`qa.md` §1.8) and the desktop pass
(`docs/desktop/qa.md` §5.6). As built (ADR 0016 "As built (E7)"): `MarkdownEdits.formulaAt` (the formula at the cursor,
from `Markdown.spans`, or one still being typed; `isTexOrCode` now uses it), `FormulaPreview` under every
`CardTextField` while it has the focus and its cursor is in a formula (the platform's `RenderFormula`, after a 200 ms
pause; on both platforms under the field, no desktop popup), and `MathSymbolRow` under `MarkdownToolbar` on a phone
(`MarkdownEdits.insertTex`: the selection goes into the first brace, the cursor into the first empty one, a command
gets a space after it; Greek letters on a second page). **No autocomplete** of `\` commands (optional, not built).
Tests: `MarkdownEditsTest`, `MathAssistTest` (Robolectric), `FormulaPreviewDesktopTest` and its screenshot
`editor_formula_preview_light`.

---

## E8: QA and release 1.2.0

**Build**

- `docs/release/qa.md`: a section for this work (the E1–E3 device checks on a phone and a tablet, the editor on a
  phone keyboard, the `$` audit) and **(owner)** its results.
- `docs/desktop/qa.md`: the editor's keys and toolbar, the formula viewer, touchpad scrolling of long formulas.
- `docs/sync/help.md` / user help: nothing changes in sync; mention `$…$` and `\$` where card syntax is explained.
- `CLAUDE.md`: the new pieces (`CardTextField`, `MarkdownToolbar`, the swipe exclusions, the viewer, the `$` rule)
  in the sections they belong to; mark this roadmap done and remove it once the owner's checks are in, as with the
  earlier roadmaps.
- Release: `mnemo.versionName=1.2.0`, `mnemo.versionCode=3` in `gradle.properties`,
  `fastlane/metadata/android/en-US/changelogs/3.txt` (better editor, `$…$` math, long formulas scroll and open
  full screen, formulas no longer cut off; "write `\$` for a literal dollar sign"), then the usual
  [release routine](../release/README.md).

**Done when** the exit checks pass, the owner's QA rows are filled, and the release is tagged.

**Status (2026-12-07):** built; open: the owner's rows and the tag. As built (ADR 0016 "As built (E8)"): `qa.md` §1.6
gained a release-build note and a tablet check, and its results log rows for every E1–E7 check, the tablet, the
`$` math card and the two audits (the Anki fixtures' audit is filled in from E4); `docs/desktop/qa.md` §2.3 gained the
cut, long-formula (touchpad, Shift + wheel, mouse drag) and `$` checks, and its log rows for those, the viewer and
§5.6. Card syntax has no help page of its own: `README.md`'s feature list now names `$…$`, `\(…\)`, `$$…$$`, `\[…\]`
and `\$` (the editor's hint already did since E4); `docs/sync/help.md` is unchanged, since nothing in sync changed.
`CLAUDE.md` has the 1.2.0 pieces (project state, the `$` rule under "Data and scheduling", "Long formulas" under the
platform seams; "Card text fields" since E6). `mnemo.versionName=1.2.0`, `mnemo.versionCode=3`, `changelogs/3.txt`.
This roadmap stays until the owner's checks are in, then goes like the earlier ones.

---

## Order and size

| Step | Fixes | Size | Depends on |
|---|---|---|---|
| E0 | (all) | S | — |
| E1 | 4 | S | E0 |
| E2 | 3 | M | E1 (same files in `CardHtml`) |
| E3 | 3 | M | E2 (the "is it long" signal) |
| E4 | 2 | S | E0 |
| E5 | 1 | S (two days) | E0 |
| E6 | 1 | L | E5 |
| E7 | 1, 2 | M | E6 |
| E8 | — | S | all |

E1 → E3 (rendering) and E4 → E7 (editing) touch different modules and can go in parallel. If 1.2.0 has to be
smaller, E1, E2, E4 and E6 without the side-by-side preview fix all four problems; E3 and E7 can follow in 1.2.x.
