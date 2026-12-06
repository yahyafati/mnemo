# ADR 0016: Card editing and `$` math

- **Status:** Accepted (2026-12-06). The owner agreed to the roadmap's proposed defaults (every point marked
  **(owner)**) and chose the preview pinned under the field on a phone. "As found (E0)" is what the reproductions
  showed.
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
| Editor | **In-house first:** the stored text stays Markdown and the field gets better (toolbar, highlighting, undo, preview). A WYSIWYG editor is a two-day spike (E5), adopted only with a byte-for-byte round trip of clozes, math, `media:` images and `[sound:…]`; **decided in E5** | Adopting Compose Rich Editor now: its Markdown dialect isn't ours |
| Preview on a phone **(owner)** | A collapsible preview **pinned under the field being edited**, showing the side that field belongs to. Wide windows show editor and preview side by side | A Preview tab in the editor's top bar; keeping the preview below the whole form |
| Long formulas while studying | **Both:** a formula wider than the card scrolls sideways and the swipe ignores drags that start on it (E2); a full-screen **formula viewer** with zoom (E3) is the route that always works, opened by a button, a key and an accessibility action | Only the viewer |
| Long inline `\(…\)` | **Laid out like display math** (a scrolling line of its own) when it is wider than the text column | Scaling it down |
| Android math renderer | **Keep KaTeX in the WebView** and fix it | A JLaTeXMath port on Android (unmaintained); revisit after 1.2.0 |
| New dependencies | **None**, unless E5 adopts an editor | |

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
