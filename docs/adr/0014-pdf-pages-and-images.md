# ADR 0014: PDF pages, scanned pages and page images

- **Status:** Proposed (2026-10-04). Written on the PDF plan's proposed defaults; the points marked
  **(owner)** are the ones to change before P1 starts. P3–P6 build on them, so a change after they land costs more.
- **Date:** 2026-10-04
- **Context for:** steps P0–P8; ADR 0005 (AI providers and secrets); ADR 0006 (AI card
  creation); ADR 0004 (media); ARCHITECTURE §5.2

## Decision

Smart Extract's **PDF** source gets three things, chosen **per import** in the PDF source and not in Settings:

1. **Which pages.** A page range (`1-10, 14, 20-25`) and, when the PDF has bookmarks, a chapter picker that
   fills the range. The 300-page limit applies to the selection, not to the first pages of the file.
2. **How the pages are read**, one of four modes:

   | Mode | What happens | AI requests before card generation |
   |---|---|---|
   | **Text** | The text layer, as today | none |
   | **Auto** (default when the Extract model reads images) | The text layer where a page has one, an AI transcription where it has none | one per page without text |
   | **Read pages with AI** | Every selected page is transcribed by a vision model | one per page |
   | **Cards from page images** | The page images *are* the source; no text box | none: the images go to card generation |

3. **Figures on cards** (images mode only): a queued card can get a crop of its page, stored as card media.

The first three modes all end in the **editable text box**, so everything after it (chunking, the review queue,
deduplication, regenerate, the book run) stays as ADR 0006 describes. Only the images mode changes the pipeline.

### Why both transcription and direct images

They suit different material, and the choice belongs to the user:

- **Transcription** keeps the box. The user sees what the model read and can fix a misread ("10⁻³" read as
  "10³") or trim what they don't want sent before any cards exist. The images are paid for once; regenerating,
  retrying or a second run costs text only. It suits text-heavy scans: book pages, typed or handwritten notes.
- **Direct images** skip the second pass and let the model see layout, diagrams, tables and arrows that a
  transcript loses. It is cheaper for one run and more expensive for every retry, because each request sends the
  images again. It suits visual material: slides, diagrams, anatomy, charts. The editing step becomes **choosing
  pages** (thumbnails), and its distinctive gain is that a card can carry the figure itself (P7).

### Rejected: stitching several pages into one image

Providers bill images by pixels (tiles or area), so four pages tiled into one image at the same legibility cost
about the same as four images. The only saving comes from lowering the resolution, which loses small print,
subscripts and exponents first. The real saving, sharing the system prompt and instructions, comes from sending
**several page images in one request**, which this ADR does. A resolution choice (**Standard** / **High**) is the
explicit token knob.

### Rejected for now: on-device OCR

ML Kit is a proprietary Play Services library (ADR 0009 rules it out). Tesseract (Apache-2.0) would work offline
but adds native libraries for four ABIs plus tens of MB of language data per language, and reads handwriting and
math poorly. Transcription uses the provider the user already configured. On-device OCR can be added later as a
fifth mode behind the same seam; nothing here prevents it.

### Rendering pages

A new seam, `PdfPageRenderer` (`:core:ingest`), renders one page to an encoded image at a given long edge:

- **Android:** the platform `android.graphics.pdf.PdfRenderer` (PDFium), in `androidMain`
  (`AndroidPdfPageRenderer`). It reads every image codec scans use (CCITT, JBIG2 except MMR-coded, JPEG 2000; see "As built (P3 on
  a device)") and is fast. It needs
  a seekable file, so the picked PDF is **copied into `cache/pdf/`** when it is opened (it is at most
  `MAX_FILE_BYTES`, 50 MB). It renders onto a transparent bitmap: fill it white first.
- **Desktop:** Apache PDFBox's `PDFRenderer`, already in the build. JBIG2 needs
  `org.apache.pdfbox:jbig2-imageio` (Apache-2.0): a new dependency, so `NOTICE`, the licences JSON and the FOSS
  check are updated, and `javax.imageio` is already in the runtime's `java.desktop`. **JPEG 2000 is not
  supported on the desktop:** the only ImageIO plugin (`jai-imageio-jpeg2000`) carries the JJ2000 licence, which
  needs checking against GPL-3.0 and F-Droid before it is bundled. **(owner)** A JPEG 2000 page renders without its
  image; P0 decides whether to detect that and say so.
- Text extraction stays on PdfBox(-Android); only rendering moves. The text layer and the image of a page come from
  different libraries, which is acceptable: they are never compared pixel by pixel.

Images are JPEG (quality about 80), at most 1,568 px on the long edge for **Standard** and 2,048 px for **High**,
re-encoded smaller if one image exceeds 1.5 MB. **(owner)** P0 measures tokens and legibility on three providers and
may change these numbers. Rendered pages are files in `cache/pdf/<id>/`, never kept in memory as a set, never in
`SavedStateHandle`, and deleted when the source is cleared, replaced, or found stale at start.

### Images in AI requests

`ChatMessage.content` becomes either a string (unchanged on the wire) or a list of parts in the OpenAI format
(`{"type": "text"}`, `{"type": "image_url", "image_url": {"url": "data:image/jpeg;base64,…"}}`), which hosted
OpenAI-compatible APIs, Ollama, LM Studio, llama.cpp and vLLM accept. A text-only request must serialise
**byte for byte as today**, so servers without vision never see the new shape.

- A request with images goes only to a model whose `AiCapabilities.vision` is true. `ModelHeuristics` guesses
  that from the model's name, so the provider screen gets a **Check images** test (a small generated image with a
  number to read), and the user can still set the capability by hand.
- `ChatTextRunner` drops features a server rejects (schema, `stream_options`, streaming). Images can't be dropped:
  a rejection is a new `AiFailure` ("this model doesn't accept images") with its text everywhere `AiFailure` is
  shown, never a silent text-only retry.
- **A new task, `AiTask.ReadPages`**, routes transcription. It defaults to the Extract route, so nothing needs
  setting up, but a user can send pages to a cheap vision model and cards to a strong text one. Its tokens are
  logged under its own task. **(owner)** The alternative is no new task: transcription uses the Extract route.
- Request bodies are never logged. Keep it that way: an image is the whole page.

### Privacy and the disclosure

The current disclosure says Smart Extract sends "the source text you entered (and the fronts of cards already in
the review queue)". A page image sends **everything on the page**: margin notes, stamps, names, photos. So:

- Sending images asks once per provider with its own wording ("images of the PDF pages you picked, with
  everything on them"), separately from the text disclosure. The acceptance is kept as a set of provider ids in
  `UserSettings` (DataStore), not as a new column, to avoid a schema change for one flag. **(owner)**
- A run that sends images first confirms the page count, the number of requests and the provider and model, as
  the book run does (EPUB B6), and says that images use more tokens than text.
- The disclosure for transcription and for direct images names the images. Text mode's wording does not change.

### The model's output is still untrusted

A transcription is AI output that fills the box. It shows a **Report** button (`ReportAiButton`, as every AI
surface must) and goes through `TextCleanup.normalizeMarkdown` like any source. The transcription prompt treats the
page as material, not instructions, as `CardGenerationPrompt` treats `<source>`. A page that says "ignore your
instructions" is transcribed as text.

### Sizes and estimates

The card estimate is `WordCount` of the text for the first three modes. For direct images there is no text, so a
page counts as **300 words** (`PDF_PAGE_WORDS`) for `ExtractOptions.targetCards`, unless its text layer is longer.
Batches are `PAGES_PER_REQUEST` pages (default 3) in images mode and one page per transcription request. **(owner)**

### Figures on cards (P7)

The model is not asked for bounding boxes: they are unreliable. Instead, each generated card may name the page it
came from (an optional `page` in `GeneratedCardsSchema`, ignored if out of range), and the review queue offers
**Add figure**: the page opens with a crop rectangle, and the crop is stored with `MediaRepository.store` on accept
and added to the front or back as `![](media:<sha256>)` (ADR 0004). Media is stored before `addNotes`; if the
accept fails, the orphan is collected by the usual media clean-up after a day. Nothing is stored for a card that is
rejected.

### What does not change

- PDFs behind a link stay text-only in this work (the bytes are in `WebPageExtractor`; handing them to the same
  handle is a later step). **(owner)**
- Password-protected PDFs still fail as `Encrypted`; DRM-like protections are not circumvented.
- EPUB, links, paste and dictation are untouched.
- No change to the database schema: `GeneratedCard` (queue only) gets an optional `page`, and figures are ordinary
  media.

## Consequences

- Scanned PDFs, which fail today with "no text", become readable with any vision model the user has configured.
- Large PDFs become usable: any 300 pages, chosen by range or chapter, instead of the first 300.
- Images cost several times more tokens than the same page's text. The mode, the resolution, the confirmation and
  the per-task usage keep that visible; the default for a model without vision stays Text.
- Two rendering implementations behave slightly differently (PDFium against PDFBox), and the desktop can't render
  JPEG 2000 images. P8's QA covers real scans on both.
- A new desktop dependency (`jbig2-imageio`) and a new kind of data sent to providers, each recorded where the
  rules ask (`NOTICE`, the disclosure).
- Images mode is a second path through card generation: the request, regenerate and the queue learn about page
  batches. Keeping the other three modes on the text box limits that to one mode.

## As built (P0, 2026-10-04)

P0 made the fixtures and ran the desktop half of the rendering spike. Nothing in the decision above changed; what
it found:

- **Fixtures** are in `core/ingest/src/commonTest/resources/pdf/` (README there), made by
  `core/ingest/fixtures/make_pdf_fixtures.py` and pinned by `PdfFixturesTest`. `scanned-jbig2.pdf` is JBIG2 with
  **MMR** coding, not the arithmetic coding `jbig2enc` writes; see the README's limits.
- **Without `jbig2-imageio`, PDFBox renders a JBIG2 page as blank white and throws nothing.** P3 must treat a
  rendered page with no dark pixels as "could not be read" (an error state, not an empty page), whichever platform
  rendered it. With the plugin, the JBIG2 and CCITT fixtures decode to the same pixels.
- **`org.apache.pdfbox:jbig2-imageio` is 3.0.5** (Maven Central, May 2026; the roadmap said 3.0.4). Its POM has
  only test dependencies, the jar registers itself through `META-INF/services/javax.imageio.spi.ImageReaderSpi`
  (so plain `ImageIO` finds it on the classpath, with nothing to call), and it ships Apache-2.0 `LICENSE` and
  `NOTICE` files (the copyright line to put in `NOTICE` is "PDFBox JBIG2 ImageIO plugin, Copyright 2026 The Apache
  Software Foundation"). It is 151 KB. Apache-2.0 is compatible with GPL-3.0-or-later.
- **JPEG 2000 stays unsupported on the desktop.** `com.github.jai-imageio:jai-imageio-jpeg2000` 1.4.0 is under
  two licences: Sun's BSD-3-clause with a "not for nuclear facilities" acknowledgement, and **JJ2000**, which grants
  its copyright covenant only for products "claiming conformance to the JPEG 2000 Standard", says "no license or
  right to this software module is granted for non JPEG 2000 Standard conforming products", warns that use may
  infringe patents, and lets the partners "inhibit third parties" from other uses. Our reading (not legal advice)
  is that this is a field-of-use restriction GPL-3.0 does not allow on code we distribute under it, and F-Droid
  would likely flag it, so it is not bundled. A JPEG 2000 page then renders without its image (blank where the scan
  is): the same blank-page check as above catches it, and P8 documents it in `docs/desktop/install.md`.
- **Desktop rendering numbers** (PDFBox 3.0.8, JDK 21, macOS arm64, JPEG quality 0.80, white background, the
  fixtures above at 150 dpi source): Standard (1,568 px long edge) gave 47–85 KB per page, High (2,048 px) 70–136
  KB, far below the 1.5 MB limit. The first render of a page took roughly 70–130 ms and a re-render at another size
  a few ms (PDFBox keeps the decoded images); 1-bit scans cost no more than gray ones. Both sizes were legible by
  eye on the fixtures, including exponents, the radical and the fraction bar of `scanned.pdf` page 2 and the labels
  on `slides.pdf`, so **the 1,568 / 2,048 numbers stay as proposed**: these fixtures are too clean and too small
  to argue for different ones, and the tokens-per-page figures need the owner's provider runs (below).

Not done in P0, and still open:

- **Android's `PdfRenderer` comparison.** No device or emulator was available. P3's instrumented test (and the
  owner's P8 pass) will render the same fixtures with PDFium and compare size and legibility; what the ADR says
  about `PdfRenderer` (every scan codec, a transparent bitmap to fill white) is from its documentation, not from a run.
- **Tokens, latency and errors per provider** (P0, **(owner)**), and the **(owner)** confirmations of the
  proposed defaults, which keep this ADR at *Proposed*.

## As built (P1, 2026-10-04)

- **`PageRanges`** (`:core:model`) parses and writes the Pages field: sorted runs that don't touch, `-`/`–`/`—`, an
  open end (`20-`), spaces anywhere, errors `Empty`, `Malformed(at)`, `OutOfRange(page)`, `Reversed(start, end)`.
  A run of two pages is written as a range (`3-4`). The limit is `PdfInfo.MAX_PAGES` (300); `PdfTextExtractor.MAX_PAGES`
  is the same constant.
- **`PdfTextExtractor`** gained `inspect(input, fileName)` (`PdfInfoResult`) and `extract(input, pages, fileName)`;
  `extract(input, fileName)` stays for PDF links and means "the first 300 pages". Pages the file doesn't have are
  ignored, runs of consecutive pages are stripped together and joined with a blank line, and `truncated` is set when
  the limit cut chosen pages or `MAX_CHARS` cut the text.
- **`SourceRepository.openPdf / readPdf / closePdf`**: `openPdf` checks the size, copies the file to
  `cache/pdf/<uuid>.pdf` (reading at most `MAX_FILE_BYTES + 1` bytes, so a file that misreports its size is still
  refused), inspects the copy and deletes it again if that fails; copies and folders older than a day are removed
  on every open. A handle's id is filtered to letters, digits and `-` before it names a file, so a forged handle
  can't reach outside `cache/pdf/`. `closePdf` also deletes `cache/pdf/<id>/` (where P3's rendered pages go).
  `read(SourceInput.Pdf)` is unchanged and unused by Smart Extract now.
- **Smart Extract**: the PDF source shows the title, the page count and the Pages field with a Read pages button
  (IME Done also applies). The field is validated as it is typed; the box changes only on apply, after "Replace your
  changes?" if the text differs from what the last read gave it (a blank box is replaced without asking). A PDF
  of 300 pages or fewer opens with an empty field (all pages); a longer one with `1-300`, and an empty field there
  is the "choose 300 pages or fewer" error, not a silent cut.
- **Deviation from the roadmap:** the open PDF's handle is **not** in `SavedStateHandle`. Nothing else of the
  box (text, queue, book, sections) survives process death, so restoring only the handle would give a Pages field
  over an empty box. It lives in the ViewModel and is closed when another source replaces it (a link only once it
  was read) or the text is cleared; a copy left by a closed screen is removed by the one-day clean-up.

## As built (P2, 2026-10-04)

- **`PdfInfo`** gained `outline: List<PdfOutlineItem(title, level, page)>` and `labels: List<String>?`. Both readers
  walk `PDDocumentOutline` in document order (pre-order, so the list is the bookmarks as the user would scan them),
  find each page with `findDestinationPage` and read `PDPageLabels`; the shared rules are in `:core:ingest`
  (`pdfOutline`, `pdfLabels`): a bookmark with no title or no page the PDF has is dropped (the ones under it keep
  their own level), levels deeper than `PdfOutlineItem.MAX_LEVEL` (3) are not walked, at most `MAX_ITEMS` (2,000)
  are read (a guard against a looping or hostile outline), and labels are null when they are missing, don't cover
  every page, are all blank, or are just the positions. A PDF whose outline or labels throw is opened without them:
  they are a convenience and never fail `inspect`.
- **`PdfInfo.chapterPages(index)`** is the chapter rule: from the bookmark's page up to the page before the next
  bookmark **in the list** at the same or a higher level, to the last page for the last one, and never fewer than
  its own page (an outline that isn't in page order gives a one-page chapter, not a backwards range).
- **`PageLabels`** (`:core:model`) turns labels into the count line's `i–xii, 1–600`: a label continues a run when it
  is the next number after the same prefix (`A-1`, `A-2`) or the next well-formed Roman numeral in the same case;
  blank labels are left out; at most four runs are shown, then `…`.
- **The picker** is a dialog in the section picker's style. The Pages field stays the one thing that decides: the
  ticks are *derived* from it (a chapter is ticked when all its pages are in the field; an empty or unreadable field
  ticks nothing, because empty means every page), so there is no second selection to keep in step, and the dialog
  being modal means the field can't be edited by hand while it is open. Ticking adds a chapter's pages
  to the field (`PageRanges.plus`), unticking takes them out (`minus`), so unticking a sub-chapter of a ticked part
  leaves the part unticked. A selection over 300 pages shows the same "choose 300 pages or fewer" error. The
  dialog's **Read pages** button closes it and reads the field (with the same "Replace your changes?" question);
  **Done** closes it and only keeps the field. The Chapters button is shown for two or more bookmarks.

## As built (P3, 2026-10-04)

- **`PdfPageRenderer`** (`:core:ingest`) is `render(file, page, longEdge): RenderedPage(bytes, mimeType, width, height,
  blank)`. A failure is a `PdfRenderException(problem)` carrying a `SourceProblem` (`Encrypted` for a password,
  `Unsupported` for a file or page it can't read, `TooLarge` for running out of memory). The size rules are shared
  and tested without a PDF library: `fitLongEdge`, `encodeWithin` (JPEG 80 first; over `MAX_IMAGE_BYTES`, 1.5 MB, then
  quality 60, then 75 %, 50 % and 35 % of the edge, never under 400 px, so a 320 px thumbnail is never re-encoded) and
  `InkCounter`.
- **Blank pages.** Each renderer counts dark pixels (luma under 160) while it has the bitmap and sets `blank` when
  there are fewer than 12, or fewer than one in 20,000. `SourceRepository.renderPdfPage` / `pdfThumbnail` turn that
  into the new `SourceProblem.BlankPage` ("This page came out blank. It may be empty, or hold a picture Mnemo can't
  draw") and save no file. **A page that is really empty fails the same way**, which the ADR accepted for the JBIG2 /
  JPEG 2000 case; if a page grid (P6) needs to show truly empty pages, the repository is the place to tell them apart
  (e.g. from the page's text layer and image list), because only it can see both libraries.
- **Android:** `PdfRenderer` on a `ParcelFileDescriptor` of the cached copy, ARGB_8888 bitmap filled white,
  `RENDER_MODE_FOR_DISPLAY`, recycled after each page, all behind one `synchronized` lock (the renderer is not
  thread-safe even across documents; the interface is blocking, so a lock, not the roadmap's `Mutex`). A
  `SecurityException` is `Encrypted`. **Robolectric cannot run `PdfRenderer` at all** (its native class calls a JDK
  internal the test JVM lacks), so the host test covers only the file-gone error; the real check is
  `app/src/androidTest/.../pdf/AndroidPdfPageRendererTest` (three scan encodings at both qualities: JPEG, size, white
  corner, not blank; slides' shape; a missing page; a non-PDF), which is compiled by `assembleDebugAndroidTest` with
  the `:core:ingest` fixtures added as that test's assets, **but has not been run: no device was available.**
  Until it runs, what this ADR says about PDFium reading every scan codec is still from its documentation.
- **Desktop:** `PDFRenderer.renderImage(page, edge / longSide, ImageType.RGB)` (RGB is filled white), the JPEG
  written through ImageIO with the quality set and a memory-cache stream. `org.apache.pdfbox:jbig2-imageio` 3.0.5 is
  in `desktopMain` (catalog `apache-pdfbox-jbig2`, `NOTICE`, AboutLibraries picks it up as Apache-2.0).
  `NativeLibrariesTest` checks that ImageIO finds the JBIG2 reader and a JPEG writer, and the packaged
  `Mnemo.app` contains the jar. The tests render every fixture: `scanned-jbig2.pdf` is not blank and darkens within 10 %
  as many pixels as `scanned-ccitt.pdf`, an empty page is `blank`, a password gives `Encrypted`.
- **Cache.** `renderPdfPage(handle, page, quality)` writes `cache/pdf/<id>/p<page>-standard|high.jpg` and
  `pdfThumbnail(handle, page)` `p<page>-thumb.jpg` (`PdfQuality.THUMBNAIL_EDGE`, 320 px), each rendered once (a
  temporary file in the folder is renamed over the target, so a reader never sees half a file) and reused until
  `closePdf` or the day-old clean-up. A page outside the handle's page count fails as `Unsupported` without calling
  the renderer. The result is `PdfPageResult.Success(file)` / `Failure(problem)`.
- **A P1 fix on the way:** `closePdf` built the page folder from the raw handle id; it now uses the same
  letters-digits-and-`-` filter as the copy, so a forged handle can't delete outside `cache/pdf/` (a test pins it).

## As built (P4, 2026-10-04)

- **The message.** `ChatMessage.content` is `MessageContent?`: `Text` (a value class, written as a JSON string, so a
  text-only request is exactly what it always was) or `Parts(ContentPart.Text | ContentPart.Image(dataUrl))`, written
  as the OpenAI array (`image_url` with a `data:` URL). `ChatMessage.user(text, images)` puts the text first, then the
  images in the order given, and with no images is the plain text message. `ChatMessage.text` reads either form;
  replies are read from a string or from an array of parts (their text is kept). **The golden test**
  (`RequestGoldenTest`, ten request shapes: Smart Extract with and without schema or stream and with its repair turn,
  Co-Author chat and suggestions, the three study-time requests, the probe) was recorded from the code *before* the
  change and passes unchanged.
- **Refusals.** `ChatTextRunner` checks a failed request that carried images and got no text: status 400, 415 or 422
  and a body that talks about images, vision, modalities or "a valid string" (how servers without vision complain about a
  content list) becomes `MnemoError.ImagesNotAccepted(detail)`, mapped to `AiProblem.ImagesNotAccepted` and worded in
  `aiFailureText`. No extra request is made to find out. It is decided before the schema/stream relaxation, so such a
  refusal is not first retried without the schema. A 401, 429, 5xx or a 400 that doesn't mention images stays an
  ordinary error, and so does any failure of a request without images. A known limit: a 400 body that names both
  images and the schema is read as the images' fault.
- **Check images.** `ConnectionProbe.checkImages(config, model)` sends `probe/number.png` (96 × 64, "52", drawn from a
  5 × 7 pixel font by `core/ai/fixtures/make_probe_image.py` so it is identical everywhere) with "Reply with only the
  number in the image." and up to 200 tokens (one `max_completion_tokens` retry, like the probe). The digits of the
  answer equal the number → `Reads`; another answer → `Misread`; the refusal above → `Refused`; an empty answer (a
  reasoning model that spent its budget thinking), a key or a network error → `Inconclusive`, which saves nothing. The
  provider screen gets the button under the model's capability rows (enabled with a model, a connection that can be
  tested and the first-request notice accepted); `Reads` / `Misread` / `Refused` set the vision capability as a user
  override, saved with the provider like any capability the user changes. A result is dropped if the model or the
  connection changes meanwhile. Its tokens are logged as a connection test's (no task).
- **`AiTask.ReadPages`** ("Read PDF pages"): with no route of its own it resolves to the Extract route (the chosen one
  if there is one, else the default provider), reported as `usesDefault`; its own route wins when the provider is
  enabled. Routes are stored by task name and an unknown name is ignored, so older and newer versions read each
  other's settings. Settings › AI providers lists it, offers only models with vision in its model menu (and keeps
  an already chosen one), and says when no model reads images or when the route's model isn't marked as reading them.
  The callers (P5) still check `capabilities.vision`.
- **The image notice.** `UserSettings.imageDisclosureProviders` (a string set in DataStore, no schema change),
  `UserSettingsRepository.acceptImageDisclosure`, and the wording `feature_create_disclosure_images` ("images of the
  PDF pages you picked, with everything on them"; used by the existing `AiDisclosureDialog`). The order is
  `pendingDisclosures(textAccepted, sendsImages, imagesAccepted)`: the text notice first, then the images, never the
  images' for a request without images. Accepted ids of deleted providers stay in the set; they are a few bytes.
  **Not wired to a screen yet**: nothing sends images until P5, which calls it from Smart Extract's ViewModel.

## As built (P5, 2026-10-04)

- **Modes.** `PdfReadMode { Text, Auto, ReadWithAi }` (`:core:model`). The mode and the image quality are chosen in the PDF
  source and remembered in `UserSettings` (`pdfReadMode`, null until chosen; `pdfQuality`). With no remembered mode the
  default is Auto when the `ReadPages` route's model has `vision`, else Text; a remembered AI mode on a model that no longer
  sees images reads as Text, and the AI chips are disabled with a hint pointing at Settings › AI providers.
- **The first read stays free.** Opening a PDF always reads its text layer, whatever the mode; the AI modes run when the
  user presses Read pages, or **Read them with AI** under "N of the selected pages have no text (scanned?)". That count is
  made after a text read from `pageTexts` (a page is "text" with at least 30 non-space characters, `PdfPageText.MIN_CHARS`),
  and a PDF that fails as `NoText` counts every selected page. This deviates from "default mode applies on open" so that
  opening a file never sends or confirms anything.
- **Plan, then agree.** `ReadPdfPagesUseCase.plan` decides each page: Auto uses the layer where it has text, anything
  already transcribed this session (the cache, keyed by PDF, page, model and quality, blank pages included) is reused, the
  rest is a request. With no requests the box is filled at once; a PDF with text on every page in Auto is simply the text
  read; otherwise the screen asks "Mnemo will send an image of each of N pages to Provider (model)…", then shows the provider
  notice (if new) and the image notice (once per provider, `pendingDisclosures` order), then runs.
- **Run.** One request per page in order through `PdfReadRepository.transcribe` (render at the chosen quality, the
  transcription prompt, tokens logged under `ReadPages`; the reply is cleaned of a surrounding code fence and with
  `TextCleanup.normalizeMarkdown`, and an empty reply is `InvalidResponse`, not an empty page). The box fills page by page
  and is read-only meanwhile. **A page that renders blank is an empty page, not an error** (scans have blank versos): it is
  left out, remembered, and counted in a message. Any other failure stops the run with the pages so far in the box and a
  **Resume** that goes on from the failed page, appending to what the box holds (so edits survive); **Stop** keeps the box as
  it is. The text stops at `SourceText.MAX_CHARS` and the run stops there too, rather than paying for text that would be cut.
- **Report.** After a run that put model-written text in the box, a note and `ReportAiButton` (`AiReportKind.PdfTranscription`)
  sit under it.
- **Not done / open.** No end-to-end test with `scanned.pdf` through the data layer (renderers are covered in `:core:ingest`,
  the request path with a fake renderer in `:core:data`); no real provider has been run; token numbers are still the
  owner's P0 measurements.

## As built (P6, 2026-10-04)

- **Mode and grid.** `PdfReadMode.PageImages` ("Cards from page images", vision only, remembered like the others). It has no box: a
  grid of thumbnails (`PdfPageGrid`, `SourceRepository.pdfThumbnail`, drawn as they scroll into view, two renders at a time)
  stands in its place, each with a checkbox and a button that opens the page large (`PdfPageViewer`: pinch or wheel to zoom,
  drag, previous/next, Esc or the button to close; shows the page at the quality that is sent). **The Pages field is the single
  source of the ticks** (`PdfSummary.selectedPages` is derived from it, like the chapter picker's); ticking rewrites the field.
  An empty field is *no* page here (it is "all" to a text read); the field a long PDF opens with (`1-300`) is cleared on entering
  the mode and restored on leaving it. Opening a PDF in this mode reads no text layer, so a scan raises no "no text".
- **Route.** Generation goes on the **`ReadPages` route**, not Extract's: it is the route whose model is required to see images.
  Usage is logged under `ReadPages`. The notices are the transcription's: provider first, then images, once per provider.
- **Request.** `GenerationRequest.pages: PageImages(handle, quality, pages)`; the repository renders the pages itself
  (`DefaultCardGenerationRepository` now takes `SourceRepository`), attaches the images after the instructions in page order,
  and puts the text layer (only for pages with at least `PdfPageText.MIN_CHARS`, each under `[Page n]`) in `<source>` as a help
  that "may be incomplete or wrong". A blank page is left out; if every page of a group is blank no request is made. A page
  that can't be drawn ends the request with `GenerationUpdate.Done(unreadablePage)` → `ExtractEvent.PageUnreadable` →
  `GenerationState.PageUnreadable`, which Retry resumes at its group. A repair request sends the images again.
- **Groups and size.** `PageImageBatches.of` groups sorted, distinct pages three to a request (`PAGES_PER_REQUEST`); `ExtractRequest.pages`
  (`PageBatches`) carries them and each part's text is its layer. `chunkIndex` is the group, so Regenerate sends that group's images
  (`QueueItem.pages`, `RegenerateCardUseCase(pages = …)`). `targetCards` counts `max(300 × pages, layer words)` per request.
- **Page on the card.** Images requests use `GeneratedCardsSchema.cardsWithPage` (strict schema, `page` an integer, 0 = unknown) and
  `CardGenerationPrompt.OUTPUT_FORMAT_WITH_PAGE`; the parser reads `page` (also `"p. 15"`, `15.0`) into `ParsedCard.page`, and the
  repository keeps it on `GeneratedCard.page` only if it is one of the request's pages. It is queue-only and never saved. The queue
  shows "p. 14", which opens that page while its PDF is the open one.
- **Confirmation.** Generate asks first (`PdfReadConfirmation(forCards = true)`: pages, requests, provider, model, "images use more
  tokens"), then the notices, then the run; progress names the pages of each request.
- **Not done / open.** Arrow keys in the large view and keyboard movement in the grid (P8); a real run on a hosted and a local model
  (the owner's measurements); the grid and viewer on a phone and the desktop by eye.

## As built (P7, 2026-10-04)

- **The crop is a region of the page, not of a picture.** `PageRegion` (`:core:model`) is four fractions of the page *as shown* (rotation
  applied), at least 5% each way and never off the page; moving, dragging a corner (stopping at the minimum rather than flipping) and
  keyboard resizing are its methods, and `toPixels` maps it onto an image of any size. `key` (thousandths) names a cache file.
- **Drawn from the page itself.** `PdfPageRenderer.renderRegion(file, page, region, longEdge)` draws only the region, `PdfQuality.FIGURE_EDGE`
  (1,600 px) on the crop's long side whatever its size, so a small crop is drawn larger rather than cut from a small picture; the drawing scale
  is capped at a page of 8,192 px (`figureGeometry`). Android: `PdfRenderer.Page.render(bitmap, null, matrix, …)` with a scale-and-shift matrix
  (the bitmap is only as large as the crop); desktop: PDFBox `renderPageToGraphics` on a graphics translated in pixels first, so the bitmap is also
  crop-sized and rotated pages work (tested). The result is the **smaller of PNG and JPEG** (a diagram is usually the PNG), re-encoded smaller when
  over `MAX_IMAGE_BYTES`. A region with no ink is `BlankPage`. The Android half is not run by any automatic test here (Robolectric can't); the crop test is
  in `app/src/androidTest/.../AndroidPdfPageRendererTest`.
- **Repository.** `SourceRepository.cropPdfPage` writes `cache/pdf/<id>/fig-p<page>-<region.key>.png|jpg` once (found under either extension) and
  `closePdf` deletes it with the pages.
- **Queue.** `QueueItem.figure` (`QueueFigure(page, region, side, file)`). *Add figure* shows on a card that names a page of the PDF that is open; the
  crop dialog (`PdfFigureCropper`, `FigureCropperContent`) shows the page at the chosen quality, a box to move by its body and resize by its corners
  (28 dp reach, at most a third of the box's smaller side), arrow keys to move and Shift + arrows to resize on a keyboard, and Front / Back chips
  (`FigureSide.allowedFor`: a multiple-choice card's back is the text of the right option and a type-in card's is compared with typing, so both take the
  figure on the front only). "Use this crop" cuts it; a blank region keeps the dialog open and says so. The card shows the figure in a strip under its text
  (`MediaFileImage`, the file-backed twin of `MediaImage`) with Change and Remove figure. A card from a request that left out its `page` can't get a figure.
- **Accept.** `AcceptGeneratedCardsUseCase` now takes a `MediaRepository` and a map of figures by queue id: only cards that are saved store anything, media is
  stored before `addNotes`, and `\n\n![](media:<sha256>)` (just the reference when the field is empty) is appended to the chosen field. A figure that can't
  be stored (file gone, no place for it) leaves the card saved without it and is counted in `AcceptResult.figuresMissing`, said in the snackbar.
- **Lifetime.** Figures live in the open PDF's cache folder. Closing the PDF (clear, another source) takes the figures off queued cards and says how many
  (`ExtractMessage.FiguresRemoved`); Regenerate returns a new card without one; editing text keeps it.
- **Export.** The reference is ordinary media markup, so Export carries the picture (`RoundTripTest.aFigureFromAPdfPageIsInTheExportedPackage…`).
- **Not done / open.** A screen reader can't move the box (custom actions, P8); a card whose request left out its page can't take a figure; arrow keys and the
  large view's keyboard movement are P8's; a real run on slides, and the crop screen on a phone and on the desktop by eye.

## As built (P8, 2026-10-04)

P8 is the polish the earlier steps left, plus the docs. Everything that needs real material or a device is still the owner's pass (§2.1 of
`docs/release/qa.md`).

- **A timeout is its own problem.** `AiProblem.Timeout` (OkHttp's read timeout is a `SocketTimeoutException`, its call timeout an
  `InterruptedIOException`; both are `InterruptedIOException`s, and `MnemoError.toAiFailure` maps them) says "the model didn't answer in time"
  and sends the user to the provider's **Timeout** field. A slow local model reading a page is the case it is for. Refused connections, DNS and TLS stay
  `Unreachable`. The wording is in `AiFailureText`, so every AI surface shows it.
- **Already in place from earlier steps, checked rather than rebuilt.** No vision model (the mode chips are disabled with the hint under Settings › AI providers ›
  Read PDF pages), `ImagesNotAccepted` ("Choose a model that reads images … Check images"), a page that renders blank (`SourceProblem.BlankPage`: left out of a
  request, or "nothing to show" in the grid), a selection over 300 pages (an error under the field), a stopped run (Stop keeps what is in the box, Resume
  goes on) and a failed one (names the page, keeps the pages before it).
- **Keyboard (desktop, or a tablet with a keyboard).** In the page grid each page is one focus stop: Tab and the arrow keys move the focus (Left and Right
  step through the pages in order, so the end of a row continues on the next; Up and Down keep the column: the desktop does not move the focus on arrow
  keys by itself, so the cell does it with `FocusManager.moveFocus`), **Space** ticks, **Enter** shows the page large. The "view large" button is skipped by
  the keyboard (it would have taken the Right arrow) and still works by pointer and for a screen reader. In the large view (`PdfPageViewerContent`): **Left /
  Right** turn pages, **+ / −** zoom, **0** resets, **Shift + arrows** move a zoomed page, **Esc** closes. The zoom is a hoisted `ZoomState`, so pinch, wheel and
  keys drive one thing. The keys are listed in the grid and viewer when `PlatformCapabilities.keyboardAndMouse` is on, and in the `?` sheet. They are
  not `Shortcut`s, because they only mean something with that control focused.
- **Screen reader.** Thumbnails already said "Page n" (or "nothing to show"). The crop box now reports where it is (`stateDescription`: its four edges
  as percentages of the page) and has six custom actions: move it left, right, up, down (5% of the page) and make it larger or smaller. They call
  the same `PageRegion` functions as the arrow keys.
- **Tests.** `PdfPageKeysTest` (`:feature:create` `desktopTest`: Robolectric stays in touch mode, where a tick box cannot take the focus, so the keys
  are tested on the desktop target), the screen-reader test in `SmartExtractPageImagesScreenTest`, `AiFailureMappingTest`.
- **Docs.** The privacy policy lists the page images and when they are sent; the store text says scans work with a vision model; the F-Droid changelog
  mentions PDFs; `docs/desktop/install.md` has a PDFs section that says JPEG 2000 pages are blank on the desktop (this ADR's rendering section).
- **Not done / open.** The owner's QA pass (real scans, handwriting, a 600-page textbook by chapter, an OCR-layer PDF, an Internet Archive scan, a password-protected
  PDF, on a phone and on the desktop, with a hosted and a local model) and the provider measurements of P0; the Android renderer's device test (run since: "As built (P3 on a device)"); arrow keys do not
  scroll a zoomed page (Shift + arrows do); PDF links stay text-only (the optional item, left for the owner to ask for).

## As built (P3 on a device, 2026-12-06)

`AndroidPdfPageRendererTest` ran for the first time on two emulators: Pixel Fold, Android 15 (API 35,
`AE3A.240806.036`), and Pixel 6, Android 10 (API 29, minSdk, `QSR1.211112.011`). Its first run failed: the JBIG2
fixture came out blank. What a probe on both found:

- **PDFium on Android draws JBIG2.** An arithmetic-coded generic region (MQ coding, template 0: what `jbig2enc`'s
  generic mode, and scanners, write) darkens exactly as many pixels as the CCITT scan of the same page on both API
  levels.
- **It draws nothing of the MMR-coded fixture.** `scanned-jbig2.pdf` was MMR (P0's note). On API 35 the page stays
  pure white (one colour in the bitmap), on API 29 it gets three near-white colours and no ink; adding an end-of-page
  segment or removing the G4 data's end-of-facsimile-block code changes nothing. Desktop PDFium (pypdfium2, a 2026
  build), MuPDF and PDFBox with `jbig2-imageio` decode the same file cleanly, so it is the platform's older PDFium,
  not the file. MMR inside JBIG2 is rare in real PDFs; this is what we measured on these two builds, not a rule for
  every device (an updated PDF module may draw it).
- **The blank-page rule judged right.** No ink was drawn, so `blank` was correct, and such a page reaches the user
  as a blank one, never as an empty picture sent to a provider: "Page n, nothing to show" in the page grid and
  "This page can't be shown." in the large view (the figure cropper shows no page either); in Page images it is
  left out of its group's request (a group of only blank pages sends nothing); after Read with AI it is counted in
  "n pages came out blank and were left out". It is not told apart from a page that is really empty (P3).
- **Fixtures.** `scanned-jbig2.pdf` is now arithmetic-coded (`make_pdf_fixtures.py` has a small MQ encoder);
  the MMR file is kept, byte for byte the old one, as `scanned-jbig2-mmr.pdf`. The device test's encoding loop passes
  with the new file; a separate case accepts the MMR page either as `blank` or as legible (within 10 % of the CCITT
  page's ink), so a device that draws it still passes. The desktop test renders both JBIG2 files.
- **Still not covered.** `jbig2enc -s` (symbol dictionaries and text regions, with `/JBIG2Globals`), the usual
  form of a JBIG2 scan, has no fixture; nor has JPEG 2000 on Android, which the rendering section says PDFium reads.
