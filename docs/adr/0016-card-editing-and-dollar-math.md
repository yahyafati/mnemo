# ADR 0016: Card editing and `$` math

- **Status:** Accepted (2026-12-06); built for 1.2.0 (2026-12-07), the owner's device checks open (E8). The owner agreed to the roadmap's proposed defaults (every point marked
  **(owner)**) and chose the preview pinned under the field on a phone. "As found (E0)" is what the reproductions
  showed; "As found (E5)" is why no third-party editor was adopted.
- **Date:** 2026-12-06
- **Context for:** steps E0–E8 ([`../editing/ROADMAP.md`](../editing/ROADMAP.md)); ADR 0002 (the Markdown subset);
  ADR 0004 (KaTeX on Android); ADR 0010 (JLaTeXMath on the desktop)

## The problem

The owner found four problems while using 1.1.0:

1. **The note editor is weak.** It is a set of plain text fields: Markdown, clozes and math are typed by hand and
   only checked in a preview far below the form.
2. **`$math$` isn't math.** Only `\(…\)`, `\[…\]` and `$$…$$` are, so `$x^2$` (what most people and many AI models
   write) shows as text.
3. **Long equations can't be read while studying.** Dragging sideways on a formula that is wider than the card
   swipes the card (Again or Good) instead of scrolling the formula.
4. **The bottom of equations is cut off,** even when there is room on the card.

## Decision

| Question | Decision | Rejected |
|---|---|---|
| `$…$` support **(owner)** | **Parse it** in `Markdown` with Pandoc's rule: an opening `$` is followed by a non-space, a closing `$` follows a non-space and is not followed by a digit, and `\$` is a literal dollar. "$5 and $10" and "$5-$10" stay text; `$x^2$` is math. A `$` inside code stays text | **Normalise on save** (the editor rewrites `$…$` to `\(…\)`): only cards typed in Mnemo's editor would benefit, not imports, AI output or Smart Extract queue edits |
| Old cards whose meaning changes **(owner)** | **No data migration.** A card with two loose `$` that now pair up shows as math; `\$` fixes it. E4 audits the Anki fixtures and a real collection first, and the release notes say so | A one-time migration that escapes every `$`: it rewrites synced rows on every device, so only if the audit finds many hits |
| Editor | **In-house:** the stored text stays Markdown and the field gets better (toolbar, highlighting, undo, preview; E6 as written). The E5 spike tried Compose Rich Editor 1.2.1 and **didn't adopt it**: 13 of 56 card texts came back changed, 7 of them so that the card shows something else ("As found (E5)") | Compose Rich Editor: its Markdown dialect isn't ours, it shows clozes and math as raw source anyway, and it needs Kotlin 2.4 and Material3 1.12 |
| Preview on a phone **(owner)** | A collapsible preview **pinned under the field being edited**, showing the side that field belongs to. Wide windows show editor and preview side by side | A Preview tab in the editor's top bar; keeping the preview below the whole form |
| Long formulas while studying | **Both:** a formula wider than the card scrolls sideways and the swipe ignores drags that start on it (E2); a full-screen **formula viewer** with zoom (E3) is the route that always works, opened by a button, a key and an accessibility action | Only the viewer |
| Long inline `\(…\)` | **Laid out like display math** (a scrolling line of its own) when it is wider than the text column | Scaling it down |
| Android math renderer | **Keep KaTeX in the WebView** and fix it | A JLaTeXMath port on Android (unmaintained); revisit after 1.2.0 |
| New dependencies | **None** (E5 adopted no editor) | |

### Why `$` becomes math

`Markdown`'s class comment says "a single `$` is literal text (prices are common on cards)". That was the right
default for hand-typed cards, but it fails where most new card text comes from: AI models write `$x^2$` even when
the prompt asks for `\(…\)`, and so do people who know LaTeX from anywhere else. Pandoc's rule keeps the common
price patterns as text (a `$` followed by a digit doesn't close, a `$` followed by a space doesn't open), and `\$`
is already escapable. Anki shows `$` literally, so an Anki import escapes every `$` (E4) and nothing imported
changes meaning. Stored text stays the ADR 0002 subset: sync, export, search and the prompts are unchanged.

### The editor's problems (confirmed by the owner)

Seen in `NoteEditorScreen` / `NoteEditorViewModel` (`:feature:create`):

- No formatting help: bold, italic, lists, math and images are typed by hand. Only Cloze has a button.
- No highlighting: `{{c1::…}}`, `\(…\)` and Markdown markers look like the rest of the text, so a missing brace
  shows only in the preview.
- The preview (`PreviewSection`) is below the whole form in one `verticalScroll`; on a phone the user scrolls past
  every field to see it and switches Front/Back by hand.
- No reliable undo/redo on Android (`TextFieldValue` fields keep no history).
- Phone keyboards hide `\`, `{`, `}`, `^`, `_` on their second or third symbol page.
- `KeyboardCapitalization.Sentences` also fires inside math and code (`\Frac` after a full stop).
- The Markdown hint is one line of supporting text under Back.

## As found (E0)

The reproductions use [`MathSamples`](../../core/ui/src/commonTest/kotlin/com/yahyafati/mnemo/core/ui/card/samples/MathSamples.kt)
(`:core:ui` `commonTest`): a fraction at a line's end, `\int`, `\sum`, `\prod`, a `pmatrix`, `\underbrace`,
`\sqrt{\frac{…}{…}}`, `g_y`, a display formula and an inline formula wider than a phone, each in a sentence and again
as the card's last line. Android results are from an **emulator** (Pixel Fold API 35, a 330 dp column, debug build);
the check on a real phone is the owner's ([`../release/qa.md`](../release/qa.md) §1.6).

### Problem 1: the editor

The list above, read from the code. Nothing to reproduce.

### Problem 2: `$…$`

`Markdown.mathAt` (`:core:model/markdown`) opens math only at `\(`, `\[` and `$$`, and `containsMath` pre-filters with
`MATH_HINT = \\\(|\\\[|\$\$`. A card whose only math is `$x$` therefore never reaches the math renderer at all (on
Android it isn't even drawn by KaTeX, whose auto-render is given only `\(` and `\[`): the source shows as text. E4
must change both, and `AnkiHtml.escapeInline` (which escapes a `$` only next to another `$`).

### Problem 3: a sideways drag on a formula swipes the card

- **Android, confirmed** (`KatexSwipeTest`, `app/src/androidTest`): a 220 dp drag from the right part of a long
  display formula, inside a parent that detects horizontal drags as `SwipeableCard` does, **moved the card 212 dp and
  scrolled the formula 0.8 px**. The cause is how Compose hands touches to an `AndroidView`
  (`PointerInteropFilter`): a move is given to the view in the Initial pass *without being consumed*, the parent's
  `detectHorizontalDragGestures` consumes it in the Main pass once past the touch slop, and in the Final pass the
  filter sees it consumed and sends the WebView `ACTION_CANCEL`, unless the view had already called
  `requestDisallowInterceptTouchEvent(true)`. The test shows the outcome; the mechanism is read from the interop's
  source. Why the WebView never asks in time is an inference: Chromium likely decides to scroll asynchronously,
  after the renderer has seen the touches. So E2's plan (the card doesn't start a swipe for a drag that begins in a
  registered rectangle) is the likely fix, rather than anything the page itself does.
- **Desktop, partly** (`SwipeOnFormulaTest`, `:feature:study` `desktopTest`): a **touch** drag and a **touchpad**
  (horizontal wheel) scroll on a wide `DisplayMath` scroll the formula and leave the card, because the innermost
  scrollable gets the drag first. A **mouse** drag rates the card: Compose's scrollables ignore mouse drags on the
  desktop, so only the card's detector sees it. The mouse case is the ignored test, for E2.
- **Long inline formulas.** On Android, KaTeX breaks a long inline formula after its operators, so it wraps instead
  of overflowing; but one that can't break (an `\underbrace`, a matrix) is wider than the column and makes **the whole
  page** scroll sideways (`scrollWidth` > column) — the same race as above. On the desktop a long inline picture is
  **cut off at the right edge**, with no scroll and no wrap (`card_math_samples_long_inline`). E2's "lay it out like
  display math" covers both.

### Problem 4: the bottom of a formula is cut off

- **Desktop, confirmed** (`DesktopMathSamplesScreenshotTest`, `card_math_samples_*`): `MathInlines` gives an inline
  formula a `Placeholder` as tall as its **ascent** only, and the picture hangs below it by its depth
  (`wrapContentSize(unbounded = true)`), so the text's layout doesn't count the depth. In the middle of a paragraph
  the depth overlaps the next line (`underbrace`: "n terms" is drawn over the next line's text); on the last line it
  is cut by whatever clips the card side (the study card's `verticalScroll`, the answer's `AnimatedVisibility`):
  `underbrace` and `sqrt_fraction` lose their bottoms. Display math (`DisplayMath`) is whole. E1's desktop plan
  stands.
- **Android, a different cause than the roadmap assumed** (`KatexHeightTest`, `app/src/androidTest`). The height the
  page reports holds every formula's TeX box (KaTeX's `.katex-strut`s) with 0–4 CSS px to spare, and no display
  formula reaches outside its own `overflow-y: hidden` box. What is cut is **ink drawn below the TeX box**: the
  `\underbrace` label on the answer's last line is drawn a few pixels lower than KaTeX's box says, and the page
  reports its height with no room under the last line, so the label's bottom is cut. So E1's planned Android change
  ("report the larger of the height and the lowest `.katex` bottom") would change nothing; the fix is **slack at the
  bottom** (bottom padding on `#content`, which `display: flow-root` keeps inside it), and the test's ink check
  is how to tell it worked. The document is also **7–8 CSS px taller** than the height reported, on every sample (the
  last block's 8 px bottom margin collapses out of `#content`), so the page can scroll vertically by that much inside
  its view; `display: flow-root` fixes that too.

## Consequences

- E1 (Android) is bottom slack, not a different measurement; the roadmap's E1 says so now.
- E2 has three inputs: the Android interop race, the desktop's mouse drag, and long inline formulas on both
  platforms (a page that scrolls sideways on Android, a picture cut at the right edge on the desktop).
- The device tests `KatexHeightTest` and `KatexSwipeTest` failed until E1 and E2 (`KatexHeightTest` passes since E1);
  they are not in CI (no device), and `SwipeOnFormulaTest`'s mouse case is `@Ignore`d until E2 so `desktopTest` stays
  green.
- `:app`'s device tests no longer depend on `:core:testing`: it put Robolectric on the device classpath, whose thread
  checker broke `ActivityScenario` and `startActivitySync` on a device.

## As built (E1)

Problem 4 is fixed on both platforms; the check on a real phone is the owner's (`qa.md` §1.6).

- **Android** (`CardHtml`): `#content { display: flow-root; padding-bottom: 4px; overflow-y: clip; }`, and the last
  block of `#content` (or of the cloze's `.when-hidden` / `.when-revealed`) has no bottom margin. Tried in turn with
  `KatexHeightTest`, which also checks now that the page doesn't scroll down inside a view of the reported height
  (`scrollTop` after scrolling to the end; `scrollHeight` can't tell, being never less than the view):
  - `flow-root` alone keeps the last block's 8 px margin inside `#content`: nothing is cut and the page no longer
    scrolls, but every math card grows 8 px at the bottom, which a card without math doesn't have.
  - Without that margin and with no padding, the underbrace's ink touches the bottom again, and the page scrolls by
    4–7 px: KaTeX's invisible positioning boxes (`.pstrut` and friends) reach below the last line.
  - So a 4 px padding for the ink (every sample then has at least 10 device pixels, about 4 CSS px, under its lowest
    ink) and `overflow-y: clip`, which cuts those invisible boxes at the padding edge without making `#content` a
    scroller (as `hidden` would) or touching sideways overflow (a page wider than its column is E2's). A WebView too old
    for `overflow: clip` (before Chromium 90) ignores it and scrolls by those few pixels, as before; the ink is still
    whole. Math cards are 4 CSS px taller than in 1.1.0.
  - `.katex-display` keeps `margin: 8px 0; overflow-y: hidden` and gets no padding: no sample reaches outside it, and
    padding would change the spacing of every display formula.
- **Desktop** (`MarkdownText`): Compose has no placeholder alignment that puts a placeholder's baseline at a given
  height, so the formula's own placeholder stays as it was (`AboveBaseline`, as tall as the formula's ascent, the
  picture hanging below it by its depth) and a formula deeper than its line is followed by an empty strut: a
  zero-wide `TextTop` placeholder that reaches the formula's depth (plus a pixel for rounding) below the baseline,
  glued to the formula by a word joiner (U+2060) so a line can't break between them. `PlaceholderLine` measures, once
  per text style, where a `TextTop` placeholder's top falls and how far the line reaches below the baseline (Compose
  trims the line height's leading under a text's last line, so that is the letters' descent there). Tried first:
  one taller placeholder per formula (`TextTop` when the formula is no taller than the letters, `TextCenter`
  otherwise); `TextCenter` grows the line above as much as below, which left a gap above a deep `\underbrace`.
  A formula wider than the column takes a line of its own, and its strut wraps onto another, empty one: after layout
  (`onTextLayout`) the text looks for a strut whose placeholder starts below its formula's (`placeholderRects`; text
  offsets can't be compared, since the text stands a formula in with its whole source and the layout with one
  character) and is built again without that strut, one frame later; a new width brings the struts back. Such a
  formula stays cut at the right edge until E2. Asking `BoxWithConstraints` for the column's width instead was tried
  and dropped: a quote measures its content's intrinsic height (`IntrinsicSize.Min`, for the bar beside it), which a
  `SubcomposeLayout` can't answer, so a quote in a card with math threw.
  `InlineMathLayoutTest` (`:core:ui` `desktopTest`, a fake painter) pins it: a deep formula on the last line is inside
  the text, one in a paragraph (with a long source) ends above the next line, its baseline is the text's, a shallow one
  leaves the line as it was, one wider than the text adds no empty line, and a formula in a quote is laid out; the
  first two fail on E0's code.
- **Screenshots:** `card_math_samples_underbrace` and `_sqrt_fraction` are whole and no longer overlap the next line.
  The other samples with a deep formula, and the lines of `card_math_front_light`, `card_math_back_dark` and
  `card_math_cloze_light` that hold `\int_0^1` or a fraction are 2–5 px taller: those formulas reached below their
  line, into the next one or, on a text's last line, outside the text, which the study card clips. `long_display`, `pmatrix` and `long_inline` are unchanged. E0's samples test now
  pins the light theme (it followed the system's, so a Mac in dark mode recorded dark screenshots).

## As built (E2)

Problem 3 is fixed on both platforms; the check on a real phone is the owner's (`qa.md` §1.6).

- **The card's side** (`SwipeExclusions.kt`, `:core:ui/card`). `SwipeExclusions` is a registry of the places where a
  sideways drag belongs to the content. Content marks one with `Modifier.swipeExclusion(enabled, rects)`, a modifier
  node that keeps its `LayoutCoordinates` (`rects` are rectangles inside it, in its own pixels, for the WebView). The
  study card provides the registry through `LocalSwipeExclusions`, which is null everywhere else (the editor's preview,
  the browser), and detects its swipe with `Modifier.horizontalSwipe(exclusions, …)`: `detectHorizontalDragGestures`'
  behaviour, except that when the first finger goes down in a place it returns without consuming anything, so the
  content keeps the whole drag. The places are looked up at that moment, in window coordinates and clipped to what is
  visible (`boundsInWindow`); nothing is snapshot state, so scrolling the card recomposes nothing. A place registers
  only while it has something to scroll (`enabled`), so a formula that fits doesn't keep the card from swiping.
  `SwipeableCard` and `KatexSwipeTest` use the same detector, so the device test checks the code that ships. Every
  gesture keeps its other route: the card's Again / Good accessibility actions are unchanged, and the formula viewer
  (E3, next) is to be the way to read a long formula without dragging it.
- **Desktop** (`MarkdownText`, `sidewaysScroll`): display math, a code block and a wide inline formula (below) register
  while their `ScrollState.maxValue > 0`, fade the edge that has more (24 dp, a `DstIn` gradient on an offscreen
  layer), and **scroll under a mouse drag**, the choice the roadmap left to this step. Compose's scrollables ignore a
  mouse drag on the desktop, so without it a mouse drag on a formula would move nothing and, being consumed by no one,
  flip the card when the button goes up. A click on a formula still flips the card; a touch drag and a touchpad or
  Shift + wheel scroll were already the formula's (E0).
- **Long inline formulas, desktop**: `InlineText` reads its column's width while measuring (`readColumnWidth`, a
  `layout` modifier: `BoxWithConstraints` throws inside a quote, E1) and splits out a top-level inline formula whose
  picture is wider, one frame after the first layout. It is drawn at the text's size on a scrolling line of its own,
  so the sentence around it becomes two pieces. Inside emphasis, a link or a cloze it stays in the text and is cut at
  the right edge, as before (E1's dropped strut keeps it from adding an empty line).
- **Android** (`CardHtml`, `KatexMathRenderer`):
  - From `report()`, the page sends `onScrollers` the rectangles of every `.katex-display`, `.katex.wide` and `pre`
    whose `scrollWidth` is greater than its `clientWidth` (CSS pixels from the view's top left, only when they
    change); the view registers them in its own pixels. With the card no longer consuming the drag, the WebView
    keeps it and scrolls the formula.
  - `markWide()` gives an inline `.katex` the class `wide` when one of its pieces that KaTeX can't break
    (`.katex-base` since KaTeX 0.18, `.base` before) is wider than its block's content box: `display: block;
    overflow-x: auto; white-space: nowrap`, with 4 px under it for ink below the box (as in E1). It runs after
    rendering, on `fonts.ready`, on the window's `resize` and in `setRevealed` (the hidden half of a cloze has no
    width), and not from the `ResizeObserver`, whose callback a new class would trigger again.
  - The fade is a `mask-image` (and `-webkit-mask-image`, for WebView 91 on API 29) chosen by the classes
    `more-left` / `more-right`, kept up to date from the `scroll` event (captured on the document) and `report()`.
  - `SidewaysDragClaim`, the view's touch listener: once a drag that started in a rectangle is past the touch slop and
    more sideways than down, the view calls `requestDisallowInterceptTouchEvent(true)`, so Compose's interop consumes
    the rest of the drag for it and neither the face's `verticalScroll` nor the flip's `clickable` gets it. On the API
    35 emulator the WebView asked by itself as well (`KatexSwipeTest` passed with the listener switched off), so it
    is insurance against Chromium deciding later on a slower device, not the fix.
  - `KatexSwipeTest` (API 35 emulator): a drag on the long display formula scrolled it 448 px and on the wide inline
    one 159 px, the card moved 0 dp and didn't flip; a drag on the text moved the card 212 dp; a drag down that starts
    on a formula scrolled the face 250 dp. The same on API 29 (WebView 91): 452 px and 163 px.
- **Samples:** `long_inline` doesn't overflow on Android after all: KaTeX breaks it after its operators. The new
  `wide_inline` (an `\underbrace` of eight terms, one piece wider than a phone) is the case that made the page scroll
  sideways. `KatexHeightTest` now also fails on a page wider than its column (by more than 4 px: the answer's
  `\underbrace` sample reaches 2 px past it, a box KaTeX positions, nothing cut) and checks a `.wide` formula's box as
  it checks a display formula's.
- **Tests:** `SwipeableCardTest` (`:feature:study` `androidHostTest`: a drag inside a registered place or rectangle
  doesn't rate, one outside does, a place that stops scrolling swipes again); `SwipeOnFormulaTest` (the mouse case
  runs now, and a click on a formula flips the card, a release after a drag doesn't, a mouse drag on a formula that
  fits still swipes); `InlineMathLayoutTest` (a wide inline formula gets a scrolling line, one that fits stays in its
  line, one inside emphasis keeps E1's behaviour, and neither hangs in a quote, whose intrinsic measurement asks
  other widths: `readColumnWidth` ignores those); `KatexSwipeTest` and `KatexHeightTest` on the emulators.
- **Screenshots** (desktop): `card_math_samples_long_display` fades at the right edge of each formula;
  `card_math_samples_long_inline` puts each formula on a scrolling line of its own, faded at the right, with the
  sentence's end (", and the text goes on…") on the line below it; `card_math_samples_wide_inline` is new. The other
  baselines don't change.

## As built (E3)

The formula viewer is built on both platforms; the check on a real phone is the owner's (`qa.md` §1.6).

- **Which formulas are long** (`LongFormulas.kt`, `:core:ui/card`): a formula on a line of its own (display math, or an
  inline formula E2 put on a scrolling line) that scrolls sideways or is taller than `LongFormulas.TALL` (120 dp, so a
  three-row matrix isn't). A formula inside a line of text never is: it is never cut, since KaTeX wraps it or E2 gives
  it a line. `LongFormulas` is the card's registry, provided by the study screen through `LocalLongFormulas` (through
  `SwipeableCard`, beside the swipe exclusions) and keyed by card; content registers with `Modifier.longFormulas`.
  The list is snapshot state, written only when it changes (the accessibility action follows it); the places are plain
  `LayoutCoordinates`, read only to find the first formula in reading order (`first()`). Where no registry is provided
  (the editor's preview, the browser, the Smart Extract queue) formulas get no button and the page doesn't change, so
  no existing screenshot changed.
- **The button** (`FormulaButton`, `MnemoIcons.OpenInFull`, 36 dp, tooltip on the desktop) is at the end of the formula,
  outside what scrolls. On the desktop `DisplayMath` becomes a row (the scroller, then the button), and the button takes
  no height of its own, so a one-line formula's row doesn't grow. On Android the page gives a long formula the class
  `long` (`margin-right: 40px`, the room for the button), and sends `onFormulas` (a second bridge method, so
  `onScrollers` and the E2 tests are untouched) each one's rectangle, whether it is display math, and its TeX, read from
  the MathML annotation KaTeX writes beside the formula; the view draws Compose buttons in that room. Not an HTML button:
  a tap on the page reaches the card's `clickable` and would also flip the card. A tap on the formula itself still flips
  the card.
- **The viewer** (`FormulaViewer` / `FormulaViewerContent`, a full-screen dialog): close (Esc, Back), zoom out, fit and
  zoom in buttons (the route that isn't a gesture), a line naming the keys or the gestures, and the formula drawn at
  30 sp by `MathRenderer.RenderFormula` (new: one formula alone, as wide as it is), laid out at its own size, made
  smaller to fit the window if it is larger, centered, then scaled and moved in its drawing layer, so zooming lays out
  nothing. The gestures (`zoomGestures`: pinch and drag, the wheel, a double tap to fit) are on a box drawn over the
  formula, so the WebView under it never gets a touch. The keys: + / − / 0, and the arrows move it (with or without
  Shift; there are no pages to turn). The open formula is `rememberSaveable`, so it stays open when the phone turns.
  - Desktop: JLaTeXMath paints the picture at twice the size it is shown at, so it stays sharp at 2× and is still clean
    at the 5× limit.
  - Android: a WebView of its own (`CardHtml.formula`: `width: max-content`, a 12 px margin for ink outside KaTeX's box)
    sends its size (`onSize`), which becomes the view's. Tried first on the emulator: a WebView scaled by Compose's
    `graphicsLayer` draws all of its page even where the view is outside the window (the fitted formula of
    `long_display` is a 1,322 dp page shown 400 dp wide), and Chromium draws it again at the new scale, so 4× is as
    sharp as the card. Zooming inside the page (CSS) was the fallback and wasn't needed.
- **`ZoomState`** moved from `:feature:create` to `:core:ui/zoom`, with the PDF viewer's keys (`onKey`: + / − / 0, Shift +
  arrows when zoomed in; false for anything else, so the PDF viewer still turns pages with ← and →) and gestures
  (`zoomGestures`, which also brings the double tap to fit to the PDF page). `PdfPageKeysTest` passes unchanged.
- **The routes that aren't the button:** `Shortcuts.OpenFormula` (F, a typed character, so ⌘F stays Find and typing an
  answer doesn't fire it) opens the first long formula of the card; it is in the `?` sheet under Studying. The card's
  accessibility actions start with "Show formula full screen" while it has a long formula (before the answer shows
  too), then Again and Good once it is revealed: one `customActions` list on `SwipeableCard`'s node, since a second
  assignment would replace the first. The study screen takes the focus back when the viewer closes, or its keys would
  stop working.
- **Tests:** `FormulaViewerTest` (`:core:ui` `desktopTest`: the buttons, the keys, a double click, Close, the card's
  buttons only on long formulas and only with a registry; screenshots `formula_viewer_long`, `_zoomed`, `_matrix` and
  `card_math_formula_buttons`, new); `FormulaViewerStudyTest` (`:feature:study` `desktopTest`: the button opens the
  viewer without flipping the card, a click on the formula flips it, F opens it and E works after it closes, F does
  nothing when every formula fits, the accessibility action); `KatexFormulaViewerTest` (`app/src/androidTest`: the card
  reports its long formulas and their TeX, its buttons open them; the viewer's page takes the formula's size, fits and
  zooms it), on the API 35 and API 29 emulators.

## As built (E4)

`$…$` is math on both platforms; the check on a real phone and the audit of the owner's collections are the owner's
(`qa.md` §1.6).

- **The rule** (`Markdown.dollarMathAt`, `:core:model/markdown`), Pandoc's: after `\(`, `\[` and `$$` are tried, a `$`
  followed by a non-space opens an inline formula, and **only the first** unescaped `$` after it can close it: if that
  one follows a space (a newline included) or is followed by a digit, the opening `$` is text and the scan moves on.
  So "costs $5, see $x$" is text then `x`, not the formula `5, see $x`; "$5 and $10", "$5-$10" and "$5⏎$10" stay text.
  Any backslash pair inside is skipped, so `\$` never closes a formula and `$a\\$` does. An unclosed `$$` is two
  literal dollars (its second `$` doesn't open an inline formula). Code spans and fenced blocks keep their dollars
  (`MarkdownTest`: `dollarMath`, `pricesStayText`, `dollarMathInContext`). `MATH_HINT` matches a single `$`, so
  `containsMath` sends a `$x$`-only card to the math renderer (and a card with a price to the parser, which is cheap).
- **Rendering needed no change:** a `$…$` is an `Inline.Math` like `\(…\)`, so the desktop draws it with JLaTeXMath and
  `MarkdownHtml` writes it as `\(…\)` for KaTeX and for Anki export. KaTeX's auto-render delimiters stay `\(` and `\[`:
  a `$` left in the HTML (a price, an escaped `\$`) is always shown as a dollar (`MarkdownHtmlTest`). `plainText` keeps
  the TeX source, as for `\(…\)`.
- **Anki:** `AnkiHtml.escapeInline` escapes every `$` on import (Anki shows them as dollars), so an imported price stays
  a price; Anki's `[$]…[/$]`, `[$$]…[/$$]` and `[latex]$…$[/latex]` still become `\(…\)` / `\[…\]` first, and code keeps
  its dollars. Export needs nothing: `\$` is a `$` in the text. `AnkiHtmlTest.dollarsStayDollars` and the round trip
  of `\$` pin it. A package Mnemo exported keeps its Markdown in the note's `data` and reimports it as it was, so it
  behaves like a note already in the collection.
- **The audit.** `Markdown.parse(text, dollarMath = false)` reads text as 1.1.0 did; a note "changes" when the two
  parses differ.
  - **Anki fixtures** (`DollarMathAuditTest`, `:core:anki`): none of the four packages' fields has a `$` outside Anki's
    LaTeX tags, so nothing changes. The fixtures were written for structure, not prices, so this says little about
    real decks.
  - **A real collection:** `DollarMathAudit` (`:core:data` `desktopTest`, skipped unless `MNEMO_DOLLAR_AUDIT` names a
    data folder, a `mnemo.db` or a backup `.zip`) copies the database to a temporary folder, reads the notes with
    plain SQL (never Room, whose start-up writes) and lists each note whose rendering changes with the TeX that is now
    math. Tried on the backup and database fixtures (one note each, no dollar) and on a copy edited to hold a price
    (not listed) and two formulas (listed). **The owner's collections are not audited yet**; their counts go in
    `qa.md`, and a high count reopens the migration row of the decision table.
- **Help text:** the editor's Markdown hint names `$math$` and `\$` for a dollar sign (`feature_create_markdown_hint`,
  shown under Back except on multiple-choice notes, so no screenshot changed). ADR 0004's list of math delimiters
  names `$…$`. The user help and the changelog are E8.
- **Tests:** `card_math_dollar_light` (`DesktopCardScreenshotTest`, new: `$…$` typeset beside prices and an escaped
  `\$x\$`). No Android test is new: the Android path is the shared parser and `MarkdownHtml`, both tested on the JVM;
  the phone check is in `qa.md`.

## As found (E5)

The rich-text editor spike. Compose Rich Editor is **not adopted**; E6 is built in-house as the roadmap describes.

- **What was tried:** `com.mohamedrejeb.richeditor:richeditor-compose` **1.2.1** (Apache-2.0, the newest release,
  30 September 2026) in `:feature:create`, on the branch `spike/e5-rich-editor`, which is not merged.
  `RichEditorRoundTripTest` (`desktopTest`) runs `RichTextState().setMarkdown(x).toMarkdown()` on 56 card texts.
  These are the ADR 0002 subset, every cloze form, `\(…\)`, `\[…\]`, `$$…$$`, `$…$`, `\$`, prices, `![](media:…)`,
  `[sound:media:…]`, five of the `MathSamples` and the 15 fields of the Anki fixtures as Mnemo stores them after
  import. The fields come from `AnkiHtml.toMarkdown`, dumped once; the four packages hold the same notes. The
  branch keeps the full report (`docs/editing/e5-round-trip.md`) and records each case's input, its output and the
  text the editor shows.
- **The bar was identity on the first pass,** not "the same after one normalisation". Suppose a user opens a card
  and saves it without editing it. If the text comes back rewritten, that is a real edit: a `sync_changes` row on
  every device and a note that no longer matches its Anki original. A library that "mostly preserves" the text
  does not pass.
- **Result: 43 of 56 unchanged, 13 changed.** Every cloze form came back whole, including the hint, formatting
  inside, a formula inside and a nested cloze. So did `\(…\)` and `\[…\]` whose TeX has no `_` or `*` pair, the
  `media:` image, `[sound:…]`, `\$`, and all 15 Anki fields. The changes:

  | Changes what the card shows (7) | In → out |
  |---|---|
  | `$…$` math | `Energy: $E = mc^2$` → `Energy: E = mc^2` (the formula becomes text) |
  | Prices | `$5 and $10` → `5 and 10` (the dollars are deleted) |
  | `_` in TeX | `\(\underbrace{…}_{n \text{ terms}}\)` → `…}*{n …` (the `underbrace` sample, both occurrences); `$$\sum_{i=1}^{n} i$$` → `\sum*{i=1}…` |
  | Escaped `*` | `2 \* 3 = 6` → `2 \ *3 = 6` |
  | Quote | `> A quote` → `A quote` |
  | Fenced code | ```` ```⏎val x = 1⏎``` ```` → `val x = 1⏎` |

  | Same card, other bytes (6) | In → out |
  |---|---|
  | Emphasis markers | `_ATP_` → `*ATP*`, `__ATP__` → `**ATP**` |
  | Bullets | `* one` → `- one`; a nested item's indent 2 → 4 spaces |
  | Hard break | `Line one␣␣⏎line two` → `Line one⏎line two` (Mnemo breaks on a single newline anyway) |
  | `*` in TeX | `\(a * b * c\)` → `\(a *b* c\)` (same TeX; the editor shows `\(a b c\)` with `b` in italics) |

  The cause is the library's parser, JetBrains' `org.jetbrains:markdown` (CommonMark/GFM). It doesn't know
  clozes or math: it reads `\(` as an escaped parenthesis, so the TeX after it is Markdown to the parser. Its
  serializer writes only its own dialect, and it has no quote or code-block paragraph.
- **What the editor would show:** a cloze, `\(…\)`, `$$…$$` and `[sound:…]` stay raw source, as in today's field.
  An image is a placeholder character until the app supplies an image loader that understands `media:` URIs. So
  WYSIWYG would render bold, italic, lists, headings and links. It would not help with clozes and math, which
  are most of the owner's problem list.
- **Wrapping it doesn't fix it.** Math, clozes and `$` could be swapped for placeholders before `setMarkdown` and
  swapped back after `toMarkdown`. That would fix the TeX rows, but not the dialect rows (emphasis markers,
  bullets, quotes, fences, hard breaks). Fixing those means forking the parser and serializer, which is more work
  than E6's field, and the requirements below would remain.
- **What it would cost** (found while resolving it, so true for any version):
  - Every release from 1.0.0 is built with Kotlin 2.4: 1.2.1 requires `kotlin-stdlib` 2.4.10. Gradle raised
    Mnemo's stdlib from 2.3.21 to 2.4.10 without a warning. The pinned 2.3.21 compiler still compiled
    `:feature:create` for Android and the desktop, but Kotlin's pin (KSP, Room) would in practice have to move
    with it.
  - 1.2.x requires Material3 1.12.0-alpha03 and Material (2) 1.12.0, against ADR 0010's Material3 pin of 1.9.0.
    The spike excluded both. `RichTextState` and `BasicRichTextEditor` compiled without them; the library's
    Material3 editors weren't tried.
  - New transitive libraries: `org.jetbrains:markdown` 0.7.9, `ksoup-html` and `ksoup-entities` 0.6.0.
- **Not measured, since the round trip already rejected it:** the size added to the APK and the desktop image, R8
  rules, `scripts/fdroid/check-foss-deps.py`, `:desktop:suggestRuntimeModules`, and keyboard (IME) behaviour on
  Gboard and Samsung. No device was used.
- **Consequences:** E6 is built as written: `CardTextField` on `BasicTextField(TextFieldState)`, with highlighting
  through an `OutputTransformation` that never changes the text, so the stored Markdown is byte for byte what was
  typed. The dependency table is unchanged, with no `NOTICE` or `app/config/libraries` entry.

## As built (E6)

The editor field is in-house, as decided after E5. The check on a real phone's keyboard is the owner's (`qa.md` §1.7),
and so is the desktop pass (`docs/desktop/qa.md` §5.6).

- **Highlighting reads the renderer's tokens.** `Markdown.spans(text)` (`:core:model/markdown`) runs the same
  `parseBlocks` / `parseInline` as `parse`, with an optional sink that records each piece of syntax and where it is in
  the source (a paragraph inside a quote maps its characters back through a table, since the parser reads it without
  the `>`). Kinds: markers (emphasis delimiters, `#`, bullets, `>`, fences, a link's brackets and address, an escaping
  `\`), bold / italic / strike text, code, TeX and its delimiters, a whole cloze, its `{{cN::` / `::` / `}}`, its hint,
  and a `media:` source. Without the sink nothing changes (`MarkdownTest` is untouched; `MarkdownSpansTest` pins the
  spans, the quote mapping and that spans stay inside the text).
- **`CardTextField`** (`:core:ui/editor`): Material3's `OutlinedTextField(state = TextFieldState)`, so undo and redo
  come from `TextFieldState.undoState` on both platforms (the field's own ⌘Z / Ctrl+Z, and buttons on the toolbar).
  `MarkdownHighlight` is an `OutputTransformation`: it styles the spans (markers muted, TeX in JetBrains Mono and the
  tertiary color, clozes on a light primary tint with their braces in the primary color, code on a grey ground) and
  shows a `media:<sha256>` as `media:` plus 8 characters and `…` on a chip. That is the only display change, and the
  stored text is never touched: what is saved, synced and exported is what was typed. `HighlightPlan` holds the
  arithmetic (`HighlightPlanTest`).
- **Toolbar** (`MarkdownToolbar`): undo, redo, cloze (cloze notes), inline math `\(…\)`, display math `\[…\]`, bold,
  italic, bulleted and numbered list, code, link, image, sound, in that order so a phone shows the cloze and math
  without scrolling the row. Each action is a pure `MarkdownEdits` function returning one `TextEdit` (one step of
  undo): wraps toggle (pressing Bold on `**word**` unwraps it; spaces at the ends of a selection stay outside), lists
  toggle line by line, a link puts the cursor where the address goes. The buttons have `canFocus = false`, so a click
  never takes the focus, the cursor or the phone's keyboard from the field. One toolbar per form acts on the field
  edited last: above the fields on a computer (`keyboardAndMouse`), above the keyboard while a card field has the
  focus elsewhere. The hint field is plain text (no toolbar actions but image and sound).
- **Keys** (`Shortcuts`, in the `?` sheet, no menu items): Bold ⌘B / Ctrl+B, Italic ⌘I / Ctrl+I, inline math ⌘⇧M /
  Ctrl+Shift+M, display math ⌘⇧D / Ctrl+Shift+D (⌘M would minimise a macOS window), and the existing cloze key. They
  are `previewShortcuts` on the field itself (`formatKeys`).
- **Typing helpers:** `ListContinuation`, an `InputTransformation`, continues a `-`, `*`, `+`, `1.` or `1)` item when a
  line break is typed in one and removes the bullet of an empty item, which ends the list (not in the multiple choice
  card's wrong answers, one per line). On a phone the field turns sentence capitalisation off while the cursor is
  right after `\`, inside a formula or code span, or after a `\(` / `\[` / `$$` not yet closed in its paragraph
  (`MarkdownEdits.isTexOrCode`). Changing the keyboard options restarts the input session, which is why the computer,
  whose keyboard capitalises nothing by itself, never switches; whether every phone keyboard takes the restart
  smoothly is part of the device check.
- **The note editor:** `NoteEditorUiState.front` / `back` / `wrong` are `TextFieldState`s created with the ViewModel's
  state and kept by it, so text and history outlive a configuration change as before (nothing of the text was ever
  in `SavedStateHandle`). The text-changed actions are gone; the ViewModel writes the cloze, attachments, a loaded
  note and the cleared form into the states, and clears their history after loading or adding a note.
  `EditorField.Wrong` is new (the wrong answers take the toolbar and attachments).
- **Preview:** a narrow window pins a collapsible preview (`PinnedPreview`) under the field edited last, showing its
  side (the back field → back, every other field → front); folded stays folded as it moves. A wide window
  (`LocalWindowLayout.wide`) shows the editor and the preview side by side, each scrolling on its own; the preview
  turns to the side of the field edited last and can still be turned by hand.
- **Smart Extract's queue edit** uses two `CardTextField`s and the toolbar (cloze for cloze cards, no attachments). The
  queue keeps strings, so `rememberCardTextState` bridges: it reports each change and takes a new value it didn't
  produce (a regenerated card) as its text.
- **Co-Author has no card-text field.** Its suggestions are added or discarded, not edited, and its message box is a
  chat message sent as plain text, so it keeps its field. A field for editing a suggestion would use `CardTextField`.
- **Tests:** `MarkdownSpansTest` (`:core:model`), `MarkdownEditsTest` and `HighlightPlanTest` (`:core:ui` `commonTest`),
  `CardTextFieldKeysTest` (`desktopTest`: the four keys, undo and redo by key and by button without losing the focus,
  Enter in a list), `NoteEditorScreenTest` (Robolectric: the toolbar appears with the focus and acts on the right
  field, the pinned preview follows and stays folded, the cloze button), `NoteEditorViewModelTest` on the states.
  Screenshots: `create_editor_choice` re-recorded (fields now use the card field), `create_editor_highlight_{light,dark}`
  and `create_editor_wide_light` are new.

## As built (E7)

Help with typing math, on top of E6's field. The check on a real phone's keyboard is the owner's (`qa.md` §1.8), and so
is the desktop pass (`docs/desktop/qa.md` §5.6).

- **One answer to "is the cursor in a formula?"** `MarkdownEdits.formulaAt(text, cursor)` returns the formula's TeX
  and range, and whether it is display math. A finished formula comes from `Markdown.spans` (so `$…$` follows Pandoc's
  rule and nothing inside code counts, exactly as it renders; both ends of the TeX are inside, the delimiters are
  not). A formula still being typed is a `\(`, `\[` or `$$` with no closing one yet in its paragraph, up to the
  cursor; that also covers the Formula button's empty `\(\)`, since the parser takes no empty formula. A lone `$`
  never opens one there: it is far more often a price. `isTexOrCode` (E6's capitalisation switch) now calls it, so
  capitalisation, the symbol row and the preview always agree.
- **Live preview** (`FormulaPreview`): while a `CardTextField` has the focus and its cursor is in a non-empty formula,
  the formula is drawn under the field by the platform's `MathRenderer.RenderFormula` (E3's: KaTeX on Android,
  JLaTeXMath on the desktop), in the title size, scrolling sideways when wider than the field. It sits in the field's
  supporting-text slot, so a caller's modifier (focus requester, focus listener, width) stays on the field. A change
  shows after a 200 ms pause in typing (`PREVIEW_DELAY_MS`): Android loads a page for every new formula. A half-typed
  formula shows KaTeX's red error or, on the desktop, its source (JLaTeXMath draws nothing for it). The same place on
  both platforms; the desktop popup by the cursor that the roadmap allowed was not built. `formulaPreview = false`
  turns it off.
- **Symbol row** (`MathSymbolRow`): under `MarkdownToolbar`'s buttons while the toolbar's field has its cursor in a
  formula, on a phone only (`mathSymbols`, by default `!keyboardAndMouse`: a computer's keyboard has every symbol).
  Keys: `\`, `{}`, `^{}`, `_{}`, `\frac{}{}`, `\sqrt{}`, `\cdot`, `\times`, `\pm`, `\le`, `\ge`, `\ne`, `\infty`, `\to`;
  a second page has twelve lowercase and eight capital Greek letters. The page switch (`αβ` / `√±`) stays at the left
  while the keys scroll. Each key is `MarkdownEdits.insertTex`, one `TextEdit` and so one undo step: a selection goes
  into the snippet's first `{}` (`\sqrt{x}`), the cursor into the first empty `{}` left (else after the snippet), and
  a snippet ending in a command's name gets a space, so the next letter typed doesn't extend `\alpha` to `\alphax`.
  The keys have `canFocus = false`, like the toolbar's buttons, and a content description each (the Greek ones by
  name, "Capital sigma"). Because the row is part of the toolbar, the note editor's bar above the keyboard and Smart
  Extract's queue edit get it without changes of their own.
- **Not built:** autocomplete of `\` commands (optional in the roadmap).
- **Tests:** `MarkdownEditsTest` (`formulaAt`: spans and their edges, display or not, `$x$`, a cloze, formulas being
  typed, prices, code; `insertTex`), `MathAssistTest` (Robolectric: the row and the preview follow the cursor into
  and out of a formula, keys keep the focus, the Greek page, one undo step), `FormulaPreviewDesktopTest` (the
  JLaTeXMath picture under the field, no row on a computer; new screenshot `editor_formula_preview_light`).

## As built (E8)

QA and release 1.2.0. The device and desktop rows are the owner's; nothing here was checked on a real phone.

- **R8:** `rules.keep` still named `HeightBridge`, which E2 renamed to `CardBridge`. Release builds kept working only
  because AGP's default rules keep every `@JavascriptInterface` method. The rule now names `CardBridge` and
  `FormulaBridge`.
- **Runbooks:** `docs/release/qa.md` §1.6 asks for the last pass on the release build, so R8 is part of the check, and
  adds a tablet or foldable check;
  its results log has a row for every check of §1.6–1.8 and for each audit. `docs/desktop/qa.md` §2.3 checks that no
  formula is cut, that a long formula scrolls by touchpad, Shift + wheel and mouse drag without moving the card, and
  the `$` card; its log has rows for those, the viewer and §5.6.
- **Old cards (the defaults' second row):** no migration. The Anki fixtures have no `$` (`DollarMathAuditTest`); the
  audit of real collections is the owner's (`qa.md` §1.6). The changelog says that a pair of loose `$` may now show as
  math and that `\$` keeps a dollar sign.
- **Help:** there is no separate card-syntax page; `README.md` names the math delimiters and `\$`, and the editor's
  hint names `$math$` and `\$` (E4). Sync help is unchanged.
- **Release:** `mnemo.versionName=1.2.0`, `mnemo.versionCode=3`, `fastlane/.../changelogs/3.txt`. The tag is the
  owner's.
