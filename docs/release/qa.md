# Mnemo — Pre-launch QA (Android)

Every check below runs on the **release** build (R8 on), because that is what users get.
Debug builds skip minification, so a check that passes there proves little about missing keep rules.
Record each result in [the results log](#results-log) with the device, OS and build. When every row
is green, move the log's summary into [ADR 0008](../adr/0008-v1-polish.md) "Open" and empty that
section.

The commands that a machine can run are in `scripts/qa/device-checks.sh` (needs `adb`; run it with no
arguments for the list). The rest needs a person looking at the screen or listening to the audio.

## 0. Set up

**Devices** (the more of these, the better; the first two are the minimum):

| Role | What | Used for |
|---|---|---|
| Mid-range phone | A 60 Hz phone from the last 3–4 years (for example a Pixel 6a or Galaxy A5x) | Frame rate, TTS, dictation, most of the smoke test |
| High-refresh phone | 90/120 Hz (Pixel 8 or a Galaxy S) | 120 fps |
| Second launcher | Pixel Launcher **and** Samsung One UI | Widget, launcher icon, splash (the brand step's leftover check) |
| Tablet or foldable emulator | 10" tablet and a foldable (API 35) | Layout pass |

**Build:**

```bash
./gradlew assembleDebug testDebugUnitTest lint                                      # exit check, first
./gradlew :core:ai:test :core:anki:test :core:model:test :core:scheduler:test :core:common:test :core:sync:test
./gradlew bundleRelease                                                              # signed, see signing.md
python3 scripts/check-16kb-alignment.py app/build/outputs/bundle/release/app-release.aab
bundletool build-apks --bundle=app/build/outputs/bundle/release/app-release.aab \
  --ks=<upload keystore> --ks-key-alias=<alias> --output=mnemo.apks
scripts/qa/device-checks.sh install mnemo.apks
```

Test what Play delivers (`.apks` from the bundle), not a universal APK. If you only have an unsigned
build, `assembleRelease` plus `apksigner` with a throwaway key is enough for this pass, but then the
upgrade check (§3) needs the *same* key on both builds.

Before you start, run `scripts/qa/device-checks.sh info` and paste its output into the log.

## 1. Hardware checks (ADR 0008)

### 1.1 Frame rate: study loop and Analytics

Goal: no visible jank at 60 Hz, and at 120 Hz on a device that offers it. Use a collection with at
least a few hundred cards and 60+ days of history: `docs/release/assets/demo/seed_demo.py` builds one
(see `assets/README.md`), or restore a real backup.

For each scenario: `frames reset`, run the scenario, `frames report <label>`.

| Scenario | Do | Pass when |
|---|---|---|
| Study, basic + cloze | Answer 40 cards with taps and 20 with swipes; use undo three times | Janky frames < 5 %, 95th percentile within one frame budget more than the target (16 / 8 ms) |
| Study, math card | Open 10 cards with math (KaTeX WebView) | No blank flash between cards, no ANR |
| Study, tablet layout | Same as the first row, on the tablet | Same |
| Analytics | Open the tab, scroll it top to bottom twice, switch the range and deck filter | Janky frames < 5 %, first content < 1 s |
| Decks | Scroll a list of 100+ decks (create with `seed_demo.py` or an import) | Same |

At 120 Hz check *Settings › Developer options* isn't forcing 60 Hz, and that `info` lists 120 fps. A
failure here is a P1 if the study loop stutters; Analytics is P2 unless it drops below 30 fps.

### 1.2 TTS and audio

- [ ] Settings › Study › "Play card audio automatically" on: a card with `[sound:…]` plays as it
      appears; off: it stays silent and the 🔊 Play link works.
- [ ] A card without a sound: the speaker button reads the visible side aloud. Try English and one
      other language whose voice you have installed. If the language voice is missing, the app must
      not crash or hang (it may stay silent).
- [ ] Audio focus: start music (Spotify, YouTube Music), then flip a card with audio. Music should
      duck or pause, then resume afterwards. Then the reverse: a phone call or another app's audio
      arrives mid-card; Mnemo stops rather than talking over it.
- [ ] Bluetooth headphones: audio goes to the headset. Unplugging or disconnecting them mid-card
      doesn't crash.
- [ ] Rapid taps on the speaker button and rapid card changes: no overlapping voices.
- [ ] Leaving the study screen (Home button, back) stops the audio.

### 1.3 Dictation (Smart Extract › Dictation)

- [ ] First use: the "why" dialog appears **before** the system microphone prompt. Deny once: a
      message explains where to allow it; nothing crashes. Allow: dictation starts.
- [ ] Dictate two or three sentences. The text lands in the editable box, and can be edited.
- [ ] On a device **without** on-device or online speech recognition (or with the Google app
      disabled), the app shows a clear message instead of failing silently.
- [ ] Airplane mode: dictation either works on-device or says it can't. No crash.
- [ ] Rotate the phone and background the app mid-dictation: the recogniser is released (the
      microphone indicator goes away).

### 1.4 Widget

Do this on **Pixel Launcher and Samsung One UI**, both light and dark, and on the tablet emulator.

- [ ] It appears in the widget picker with the preview image, and adds at its default size.
- [ ] It shows the to-study count, due/new/minutes (or the streak), and the Study button.
- [ ] Study button opens the Study tab (cold and warm).
- [ ] Answer cards in the app, return to the home screen: the count updates within a few seconds.
- [ ] Change the system font size and the widget's size: text doesn't clip.
- [ ] Wait past 4 a.m. (or change the device date): the count follows the new study day. Reboot:
      the widget comes back with data, not "Loading".
- [ ] Remove it and add it again; clear the app's data and check it shows the empty state, not a crash.

### 1.5 Launcher icon and splash

- [ ] Pixel: default icon and **themed icon** (Wallpaper & style › Themed icons); dark and light splash.
- [ ] Samsung One UI: the icon isn't cropped or given an odd background; the splash isn't a blank frame.
- [ ] Android 12+ splash: no double splash, no flash of the wrong theme (start the app with the system
      in dark mode while the app is set to light, and the reverse).

### 1.6 Card math on a phone (editing roadmap E0–E4, ADR 0016)

The samples are `MathSamples` (`core/ui/src/commonTest/.../card/samples/MathSamples.kt`). Make one Basic note per
sample with the sample's text on both sides (each formula appears in a sentence and again as the card's last line),
then study them on a phone of normal width (debug or release; the last pass before 1.2.0 on the release build, which
also checks that R8 keeps the page's bridge: buttons, scrolling and the viewer would silently stop working without it).

- [ ] **Cut formulas (problem 4):** for each sample, on the prompt and the revealed answer, note any formula whose
      bottom (or top) is cut. E0's emulator run cut only the `\underbrace` label on the answer's last line; since E1
      nothing should be cut, and a card with math has no more than a few pixels of space under its last line.
- [ ] **Sideways drag (problem 3):** drag sideways on the long display formula and on the long inline formula.
      Today the card swipes (E0, emulator). After E2 the formula scrolls and the card stays; a drag on the text still
      swipes, and the card scrolls vertically from anywhere.
- [ ] **Formula viewer (E3):** on the `long_display`, `wide_inline` and `pmatrix` cards, while studying: each
      long formula (`long_display`, `wide_inline`; the matrix fits) has a small expand button at its end that opens it
      full screen without flipping the card; a tap on the formula still flips the card. In the viewer the formula
      starts fitted to the screen and stays sharp when zoomed; pinch zooms, a drag moves it, a double tap fits it
      again, the − / fit / + buttons work, Back closes it. Turn the phone while it is open: it stays open. With
      TalkBack, the card's actions include "Show formula full screen".
- [ ] The device tests: `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.yahyafati.mnemo.card`
      (`KatexHeightTest`, `KatexSwipeTest`, both pass since E2; `KatexFormulaViewerTest`, since E3). For the
      sideways drag on a real phone, also use the `wide_inline` sample: `long_inline` wraps on Android, so it has
      nothing to scroll.
- [ ] **`$…$` math (E4):** a Basic note with the front `Solve $x^2 = 4$ for $x > 0$.` and the back
      `$x = 2$. A ticket costs $5 and a book $10 ($5-$10); \$x\$ is text.` (the desktop's
      `card_math_dollar_light` screenshot is the same card). On the phone, in the editor's preview and while studying,
      `x^2 = 4`, `x > 0` and `x = 2` are typeset, and the prices and `$x$` show as text with their dollar signs. Import
      an Anki deck with prices in it (a field such as `Costs $5 and $10`): they still show as prices.
- [ ] **`$` audit of your collection (E4, owner):** before the release, run the audit on your real collections (a
      backup `.zip` from the phone, and the desktop's data folder) and record the counts below. Each listed note now
      renders a `$…$` as math; a high count reopens the migration question in ADR 0016:
      `MNEMO_DOLLAR_AUDIT=<folder, mnemo.db or backup .zip> ./gradlew :core:data:desktopTest --tests "*DollarMathAudit*" --rerun`
      (report in `core/data/build/reports/dollar-audit.txt`).
- [ ] **Tablet (E1–E3):** the cut-formula, sideways-drag and viewer checks above again on a 10" tablet or an unfolded
      foldable (real or emulator, API 35), in portrait and landscape, with the card beside its answer where the layout
      puts it there: a formula that fits the wide card has no fade (and no expand button unless it is taller than 120 dp), `long_display` still scrolls
      and opens, and unfolding or rotating mid-study keeps the card, its side and the viewer if it is open.

### 1.7 The card editor on a phone keyboard (editing roadmap E6, ADR 0016)

On a phone with Gboard, and on a Samsung phone with the Samsung keyboard if you have one (debug or release):

- [ ] **Toolbar:** Create › Manual. Tap Front: a row of buttons sits on top of the keyboard. Select a word and press
      Bold, then Bold again (it unwraps); Undo and Redo step through it. The keyboard never closes and the selection
      stays while you press buttons. Tap Back: the buttons now act on Back. Close the keyboard: the row goes.
- [ ] **Cloze note:** select a word, press the cloze button (first after Redo): `{{c1::word}}`, then `{{c2::…}}`.
- [ ] **Math:** press Formula and type `\frac{a}{b}` after a full stop (`Done. `): it stays `\frac`, not `\Frac`. Type
      a new sentence after the formula: it starts with a capital again. Note any keyboard that flickers, drops a
      letter or loses its suggestions when the cursor moves into or out of a formula (the field restarts its input
      session there).
- [ ] **Lists:** type `- milk`, Enter: `- ` is there; type `eggs`, Enter, Enter: the empty bullet goes. In a multiple
      choice card's wrong answers, Enter just starts a new line.
- [ ] **Highlighting:** clozes are tinted, TeX is in a monospace font, `**` and bullets are greyed, an attached image's
      `media:` reference is a short chip. Saved cards show exactly what was typed (open one in the browser).
- [ ] **Preview:** the preview sits under the field you are editing and shows its side (Back → the answer); fold it,
      move to another field: it stays folded. On a tablet or unfolded foldable, the preview is beside the editor.
- [ ] **Smart Extract:** edit a queued card: the same toolbar and field; Regenerate replaces the text.

### 1.8 Typing math on a phone (editing roadmap E7, ADR 0016)

Same phones and keyboards as §1.7:

- [ ] **Symbol row:** Create › Manual, tap Back, press Formula: a second row (`αβ`, `\`, `{ }`, `^`, `_`, `a/b`, `√`,
      `·` …) appears under the formatting buttons. Press `a/b`: `\frac{}{}` with the cursor in the first brace; type
      `1`, move to the second brace, type `2`. Press `αβ`: Greek letters, the switch stays at the left while the
      letters scroll; `√±` goes back. The keyboard never closes or changes page while you press keys, and Undo takes
      one key back at a time. Move the cursor out of the formula (or type `\)` past it): the row goes.
- [ ] **Preview:** while the cursor is in the formula, it is drawn under the field (KaTeX), a moment after you stop
      typing. A mistake (`\frac{a`, `\sqroot{x}`) shows in red or as its source, never as a blank or a crash. Note any
      flicker each time it redraws, and whether the preview ends up hidden by the keyboard on a long field.
- [ ] **Smart Extract:** edit a queued card's back, press Formula: the same row under the toolbar and the same preview.

## 2. Providers and Smart Extract (Phases 3–4)

Use your own keys. **Never** paste a key into an issue, a log, or this file.

- [ ] **Hosted provider** (OpenAI, OpenRouter, Groq, …): Settings › AI providers › add › **Test
      connection**. It reports the models found and the capabilities (streaming, JSON output). Then
      try a bad key (401 message, no crash) and a made-up model name.
- [ ] **Local provider** (Ollama or LM Studio on the LAN): base URL `http://<lan-ip>:11434/v1`, marked
      local. **Test connection** works over plain HTTP. Unmarking "local" must refuse HTTP. Turn the
      server off: the error is readable.
- [ ] The disclosure dialog appears before the first request to each provider.
- [ ] Smart Extract, **1,000 words in under 30 s**: paste a plain 1,000-word article (check with
      `wc -w`), tap Generate, start a stopwatch. Stop at the last card of the streamed queue. Cards
      should start appearing well before that. Accept them. Repeat with a hosted and a local model
      and record the model, since a small local model on a laptop CPU may legitimately miss 30 s;
      write that down rather than hiding it. The success criterion in PROJECT_OVERVIEW is about "any configured
      provider", so decide (and record) whether a slow local model changes the wording in the
      listing or only needs a note in the docs.
- [ ] Also once each: PDF, link and dictation sources; Explain / Example / Rewrite while studying;
      Co-Author chat and "Suggest missing cards".
- [ ] Every AI output has a **Report** button that asks first, then opens the prefilled GitHub issue.
      Check that the issue text holds the output, the feature and the model, and no key.
- [ ] To repeat these without spending tokens: `scripts/qa/device-checks.sh mock-ai` serves canned
      replies (this checks the plumbing, not real-provider behaviour).

### 2.1 Real sources (PDF, links, books)

On a phone and in the desktop window, with one hosted and one local model; a vision model for the PDF modes.
Note what read well, token use and timing in the log.

- [ ] **PDF** (ADR 0014): a scanned book chapter, handwritten notes, a maths-heavy scan, lecture slides, a
      600-page textbook by chapter, a PDF with an OCR layer, an Internet Archive scan (often JPEG 2000: blank on
      the desktop, see `docs/desktop/install.md`), a password-protected PDF. Every mode (Text, Auto, Read with AI,
      Page images), the page grid, the large view and the figure cropper, and the Android `PdfRenderer` device test
      (`./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.yahyafati.mnemo.pdf.AndroidPdfPageRendererTest`).
- [ ] **Links** (ADR 0012): about 20 real links: Wikipedia in three languages (sections picker, a `#Fragment`, a
      disambiguation page), a math-heavy article, news, blogs, documentation (MDN, Kotlin docs), a PDF link, a page
      behind a cookie wall.
- [ ] **Books** (ADR 0011): Gutenberg novels, a textbook with parts and sections, an EPUB 2 book, a Japanese book
      (chapter count, order, titles, front and back matter, word counts); a 5 MB text opens in a couple of seconds
      and a 100 MB illustrated book doesn't run out of memory; a DRM-protected book shows the DRM message; the
      chapter list with TalkBack, the keyboard, large font, dark theme and wide windows; a book run over several
      chapters.
- [ ] The AI disclosure still matches what each source sends (the source text or page images, and the queue's
      fronts; the deck's notes stay local).
- [ ] **Card quality** (ADR 0015): `scripts/qa/extract-checks.py run --url <base> --model <id>` sends the texts in
      `scripts/qa/extract` exactly as Smart Extract would (key in `MNEMO_QA_API_KEY`), and writes `cards.csv`. Label
      each card `idea`, `illustration` or `bad`, then `extract-checks.py summary <cards.csv>`. With every step on
      (C7), run it three times with the same model and density, so the changes can be told apart:
      1. `--summary off --overlap Off` (headings and paths only: C1 and C2), the baseline;
      2. the defaults (`--summary auto`; only `essay-with-headings.md` has the three parts that earn a summary);
      3. `--summary always --overlap Always`, which shows what the summary and the overlap do for the short texts.
      Record cards per text and the illustration share for each, and read the `*.summary.txt` files the run leaves:
      each should say what the text is about and what its examples illustrate, in at most 150 words.
      `--no-skip-illustrations` once on `narrative-chapter.md` should bring the anecdote cards back.
- [ ] **Long sources** (ADR 0015, C7): a book run on a real book (a chapter with a story-heavy opening, one that is
      a dense section, and a prologue), and a long Wikipedia article, in the app with a real provider. Check that
      the Context card shows a summary that is right about the chapter, that a part made of a story alone gives a
      card about its idea or none, that a prologue ends with "nothing worth remembering" and the banner's Next
      works, that Resume and Regenerate don't ask for the summary again, and that the request counts shown
      (hint, book confirmation) match the requests sent (the provider's usage log). Note any part whose path was
      wrong or missing and any summary that made a card worse; they decide whether the numbers in the ADR change
      (overlap size, three parts for a summary, its 3,000-word budget, the half-full rule).

## 3. Release smoke test (R8)

The point is to catch what R8 strips. Use the release build throughout.

1. **Fresh install**, empty collection → onboarding shows. Go through the pages, name a first deck,
   and check that it opens the editor. Uninstall, reinstall, and this time choose Import.
2. **Import a real `.apkg`** (Decks › Import Anki (.apkg)): your own collection if you have one, big, with images, audio and
   math. `scripts/qa/device-checks.sh push-apkg <file>` copies it to Downloads (with no argument it
   pushes a small one written by real Anki). Watch the progress notification (the permission "why"
   dialog comes first). Compare the deck tree, note counts and a few cards with Anki. Check images,
   audio and a math card render.
3. **Study with every card type**: Basic, Basic + Reversed, Cloze (with several numbers), Type-in
   (right and wrong answer), Multiple choice, a card with a hint, and one with audio and one with
   math. Rate with buttons and swipes, undo, and check that the next-interval labels change with the
   rating.
4. **Create** one of each kind manually, with an image and a sound attached from the picker.
5. **Analytics** and the Decks retention tiles: numbers are plausible; run **Optimize** in Settings ›
   Scheduling (it applies only if it lowers the loss; either result is fine, a crash isn't).
6. **Exports:** export a deck to `.apkg`, and open it in Anki desktop or AnkiDroid. JSON export opens.
7. **Backup → uninstall → reinstall → restore.** Settings › Data › Back up now, save to a folder.
   Uninstall, reinstall, restore from that file. Everything is back: decks, cards, history, media,
   settings. **API keys are not** (they never leave the device); providers come back without keys.
8. **Upgrade path**: install the previous internal/closed-test build, create data on it (studied
   cards, a media card, a reminder), then install the new build over it with
   `scripts/qa/device-checks.sh install app-release.apk` (`-r` keeps the data). Same signing key
   is required. Check: the app opens without onboarding, everything from step 3 is still there, the
   database migrated (no crash on the first launch), keys still work, the reminder still fires.
   If the two builds share a schema version, also do the once-only check from a v3 install on the
   last debug build that had it, since `MigrationTest` proves the SQL but not the app.
9. **R8 spot checks** (a stripped class shows up as a crash on one screen, not at launch): open every
   Settings screen including Licenses and the privacy policy, Smart Extract with a PDF (PdfBox),
   the link source, a math card, the widget, the reminder notification, the Report button.

## 4. Airplane mode

Turn on airplane mode (`scripts/qa/device-checks.sh airplane on`), then Wi-Fi and Bluetooth stay off.

- [ ] Cold-start the app, study, create, edit, browse, search, Analytics, import/export, backup and
      restore, settings, the widget, the reminder, and the licenses and privacy screens all work.
- [ ] Math cards render (KaTeX is bundled; the WebView blocks network loads).
- [ ] AI surfaces (Smart Extract, Explain/Example/Rewrite, Co-Author, Test connection, link source)
      fail with a readable message and a retry, never a crash or a spinner that runs forever.
- [ ] The app didn't ask for anything network-related on start. (A code review on 2026-09-29 found
      network code only in `:core:ai`, the link importer in `:core:ingest` and the Report button,
      which opens the browser; the card WebView sets `blockNetworkLoads`.)

## 5. Accessibility and layouts

- [ ] **TalkBack** on one phone: Decks → open a deck → study a card → reveal → rate (and the
      "Answer Again/Good" custom actions) → editor → Settings. Everything is announced, in a sensible
      order, with no unlabelled buttons. Multiple-choice options say correct/wrong after picking.
      Co-Author replies are read as they stream, without repeating.
- [ ] **Font size 200 %** (Settings › Display › Font size, and Display size at the largest): study
      screen, editor, Decks, Analytics and Settings still show every control, with nothing clipped.
- [ ] **Tablet and foldable emulators** (10" tablet, Pixel Fold or Galaxy Z Fold, API 35): navigation
      rail, Decks grid, study side by side, tabletop posture, unfolding mid-study keeps the card and
      the answer state, and rotating doesn't lose text in the editor.
- [ ] Dark and light themes, and dynamic colour on/off, look right on Decks, Study and Analytics.
- [ ] RTL (set the device language to Arabic or Hebrew): nothing breaks. Only a broad visual check.

## 6. Triage

- [ ] Every failure above is a GitHub issue labelled `P0`–`P3` (P0: data loss, crash at launch or in
      the study loop; P1: a core flow broken or a store-policy problem; P2: wrong but recoverable;
      P3: polish).
- [ ] **No open P0 or P1.** P2/P3s are listed in the release notes' known issues or deferred.
- [ ] The Android vitals and pre-launch report (Play only) are checked again when the build goes up.

---

## Results log

One row per check per device. **Result:** ✅ pass, ❌ fail (link the issue), ➖ not applicable.
Build = `versionName (versionCode)` and how it was installed.

| Check | Device | Android | Build | Result | Notes |
|---|---|---|---|---|---|
| 1.1 Frame rate, study (60 Hz) | | | | | |
| 1.1 Frame rate, study (120 Hz) | | | | | |
| 1.1 Frame rate, Analytics | | | | | |
| 1.2 TTS voices | | | | | |
| 1.2 Audio focus | | | | | |
| 1.3 Dictation | | | | | |
| 1.4 Widget, Pixel Launcher | | | | | |
| 1.4 Widget, Samsung One UI | | | | | |
| 1.5 Icon and splash, Pixel | | | | | |
| 1.5 Icon and splash, Samsung | | | | | |
| 1.6 Math samples, height (`KatexHeightTest`) | Emulator Pixel Fold | 15 (API 35) | 1.1.0 debug, `connectedDebugAndroidTest` | ❌ | E0, 2026-12-06: every TeX box fits (0–4 px spare); the answer's `\underbrace` label is cut (ink below its box, no room under the last line); the page is 7–8 px taller than the reported height. Fix: E1 |
| 1.6 Math samples, height (`KatexHeightTest`) | Emulator Pixel Fold | 15 (API 35) | 1.1.0 debug + E1, `connectedDebugAndroidTest` | ✅ | E1, 2026-12-06: nothing cut, at least 10 device px under the lowest ink, the page doesn't scroll inside its view |
| 1.6 Math samples, height (`KatexHeightTest`) | Emulator Pixel 6 | 10 (API 29, WebView 91) | 1.1.0 debug + E1, `connectedDebugAndroidTest` | ✅ | E1, 2026-12-06: as on API 35 |
| 1.6 Math samples, drag on a long formula (`KatexSwipeTest`) | Emulator Pixel Fold | 15 (API 35) | 1.1.0 debug, `connectedDebugAndroidTest` | ❌ | E0, 2026-12-06: the card moved 212 dp, the formula 0.8 px. Fix: E2 |
| 1.6 Math samples, drag on a long formula (`KatexSwipeTest`) | Emulator Pixel Fold | 15 (API 35) | 1.1.0 debug + E2, `connectedDebugAndroidTest` | ✅ | E2, 2026-12-06: display formula scrolled 448 px, wide inline 159 px, card 0 dp, no flip; a drag on the text moved the card 212 dp; a drag down from a formula scrolled the face 250 dp |
| 1.6 Math samples, drag on a long formula (`KatexSwipeTest`) | Emulator Pixel 6 | 10 (API 29, WebView 91) | 1.1.0 debug + E2, `connectedDebugAndroidTest` | ✅ | E2, 2026-12-06: as on API 35 (452 px, 163 px) |
| 1.6 Math samples, height and width (`KatexHeightTest`) | Emulators Pixel Fold API 35, Pixel 6 API 29 | 15, 10 | 1.1.0 debug + E2, `connectedDebugAndroidTest` | ✅ | E2, 2026-12-06: with `wide_inline`, no page wider than its column (the answer's `\underbrace` sample 2 px), nothing cut |
| 1.6 Formula viewer (`KatexFormulaViewerTest`) | Emulator Pixel Fold | 15 (API 35) | 1.1.0 debug + E3, `connectedDebugAndroidTest` | ✅ | E3, 2026-12-06: the card reports the long display and wide inline formulas (twice each, not the matrix) with their TeX and puts four buttons; a button opens its formula; the viewer's page is 1,322 × 71 dp, the fitted formula spans the window, 4× zoom draws it sharp (ink 54 → 198 px high) |
| 1.6 Formula viewer (`KatexFormulaViewerTest`) | Emulator Pixel 6 | 10 (API 29, WebView 91) | 1.1.0 debug + E3, `connectedDebugAndroidTest` | ✅ | E3, 2026-12-06: as on API 35 (a 1,332 × 71 dp page); `KatexHeightTest` and `KatexSwipeTest` still pass with E3 on both emulators |
| 1.6 Math samples on a real phone (owner) | | | | | |
| 1.6 Device tests on a real phone (`card` package: `KatexHeightTest`, `KatexSwipeTest`, `KatexFormulaViewerTest`) | Galaxy S22 Ultra (SM-S908U), 1080 × 2316 at density 450, dark mode | 14 (API 34, WebView 158) | 1.2.0 debug (`dev` 90ceb4f) with a local `.qa` id suffix beside the installed release, `connectedDebugAndroidTest` | ✅ | 2026-12-07: height: nothing cut on prompt or answer, 13–44 px under the lowest ink, no page scrolls inside its view; drag: display formula 449 px, wide inline 160 px, card 0 dp, no flip; drag on text moved the card 212 dp; drag down from a formula scrolled the face 250 dp; viewer: 4 buttons, page 1,322 × 71 dp, zoom ink 28 → 108 px high. First run failed the viewer's zoom check only because the phone was in dark mode (the test reads dark pixels on a light surface); the test now pins the light theme |
| 1.6 Math samples on a tablet or foldable (owner) | | | | | |
| 1.6 `$…$` math and imported prices (owner) | | | | | |
| 1.6 `$` audit, Anki fixtures (`DollarMathAuditTest`) | JVM | — | 1.1.0 + E4, `:core:anki:test` | ✅ | E4, 2026-12-06: the fixtures have no `$`; no note renders differently |
| 1.6 `$` audit, phone backup `.zip` (owner; notes listed: ) | | | | | |
| 1.6 `$` audit, desktop data folder (owner; notes listed: ) | | | | | |
| 1.7 Editor, Gboard (owner) | | | | | |
| 1.7 Editor, Samsung keyboard (owner) | | | | | |
| 1.8 Symbol row and formula preview (owner) | | | | | |
| 2 Test connection, hosted | | | | | |
| 2 Test connection, local | | | | | |
| 2 Smart Extract 1,000 words < 30 s | | | | | |
| 2.1 PDFs (list which) | | | | | |
| 2.1 `AndroidPdfPageRendererTest` | Emulator Pixel Fold | 15 (API 35) | 1.1.0 debug, `connectedDebugAndroidTest` | ✅ | 2026-12-06: 7 of 7 after the fix. The first run's blank JBIG2 page was the fixture's MMR coding, which this PDFium draws nothing of; arithmetic-coded JBIG2 (what scanners write) draws, and `scanned-jbig2.pdf` is that now (ADR 0014, "As built (P3 on a device)") |
| 2.1 `AndroidPdfPageRendererTest` | Emulator Pixel 6 | 10 (API 29) | 1.1.0 debug, `connectedDebugAndroidTest` | ✅ | 2026-12-06: 7 of 7; MMR-coded JBIG2 is blank here too, and reported blank |
| 2.1 `AndroidPdfPageRendererTest` on a real phone (owner) | | | | | |
| 2.1 Links (list which) | | | | | |
| 2.1 Books (list which) | | | | | |
| 2.1 Card quality after C1 (model, density) | | | | | |
| 2.1 Card quality after C2: parts and paths (model, density) | | | | | |
| 2.1 Card quality with every step on, three runs (model, density) | | | | | |
| 2.1 Book run and a long article with summaries | | | | | |
| 3 Fresh install and onboarding | | | | | |
| 3 Import real `.apkg` | | | | | |
| 3 Study, every card type | | | | | |
| 3 Backup, reinstall, restore | | | | | |
| 3 Upgrade from previous build | | | | | |
| 3 R8 spot checks | | | | | |
| 4 Airplane mode | | | | | |
| 5 TalkBack | | | | | |
| 5 200 % font | | | | | |
| 5 Tablet and foldable | | | | | |
| 6 No open P0/P1 | | | | | |
