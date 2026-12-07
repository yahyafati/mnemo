package com.yahyafati.mnemo.feature.create

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.input.TextFieldState
import com.yahyafati.mnemo.core.ui.adaptive.LocalWindowLayout
import com.yahyafati.mnemo.core.ui.adaptive.WindowLayout
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.coroutines.EmptyCoroutineContext
import com.yahyafati.mnemo.core.data.repository.PageImages
import com.yahyafati.mnemo.core.model.SourcePart
import com.yahyafati.mnemo.core.ui.card.LocalMediaImageLoader
import com.yahyafati.mnemo.core.ui.card.MediaImageLoader
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.data.repository.PageReadFailure
import com.yahyafati.mnemo.core.model.AiCapabilities
import com.yahyafati.mnemo.core.model.ContextSummary
import com.yahyafati.mnemo.core.model.ExtractOptions
import com.yahyafati.mnemo.core.model.Overlap
import com.yahyafati.mnemo.core.model.AiFailure
import com.yahyafati.mnemo.core.model.AiProblem
import com.yahyafati.mnemo.core.model.AiProvider
import com.yahyafati.mnemo.core.model.AiRoute
import com.yahyafati.mnemo.core.model.AiTask
import com.yahyafati.mnemo.core.model.BookChapter
import com.yahyafati.mnemo.core.model.BookSource
import com.yahyafati.mnemo.core.model.ChapterKind
import com.yahyafati.mnemo.core.model.DuplicateGroup
import com.yahyafati.mnemo.core.model.FigureSide
import com.yahyafati.mnemo.core.model.GeneratedCard
import com.yahyafati.mnemo.core.model.Note
import com.yahyafati.mnemo.core.model.NoteKind
import com.yahyafati.mnemo.core.model.NoteType
import com.yahyafati.mnemo.core.model.PageRegion
import com.yahyafati.mnemo.core.model.PdfHandle
import com.yahyafati.mnemo.core.model.PdfInfo
import com.yahyafati.mnemo.core.model.PdfQuality
import com.yahyafati.mnemo.core.model.PdfReadMode
import com.yahyafati.mnemo.core.model.SourceProblem
import com.yahyafati.mnemo.feature.create.coauthor.CoAuthorMessage
import com.yahyafati.mnemo.feature.create.coauthor.CoAuthorScreen
import com.yahyafati.mnemo.feature.create.coauthor.CoAuthorUiState
import com.yahyafati.mnemo.feature.create.coauthor.SuggestedCard
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/**
 * Screenshots of Create (docs/design/ai-card-creator.html): the manual editor with the new card
 * types, and AI Co-Author. Record: ./gradlew :feature:create:recordRoborazziAndroidHostTest
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h1500dp-xxhdpi")
class CreateScreenshotTest {
    @Test
    fun editorMultipleChoice() = captureRoboImage("src/androidHostTest/screenshots/create_editor_choice.png") {
        MnemoTheme {
            NoteEditorScreen(
                uiState = NoteEditorUiState(
                    isLoading = false,
                    decks = listOf(DeckOption("d", "Neuroscience")),
                    deckId = "d",
                    kind = NoteKind.MultipleChoice,
                    front = TextFieldState("Which structure drives fear conditioning?"),
                    back = TextFieldState("Amygdala"),
                    wrong = TextFieldState("Hippocampus\nCerebellum\nThalamus"),
                    hint = "Almond-shaped",
                    tags = listOf("limbic-system"),
                    target = EditorField.Wrong,
                ),
                onAction = {},
            )
        }
    }

    /** Editing roadmap E6: clozes, TeX, Markdown markers and a media reference highlighted, the preview under the field. */
    @Test
    fun editorHighlightingLight() = captureRoboImage("src/androidHostTest/screenshots/create_editor_highlight_light.png") {
        EditorHighlighting(dark = false)
    }

    @Test
    fun editorHighlightingDark() = captureRoboImage("src/androidHostTest/screenshots/create_editor_highlight_dark.png") {
        EditorHighlighting(dark = true)
    }

    @androidx.compose.runtime.Composable
    private fun EditorHighlighting(dark: Boolean) {
        MnemoTheme(darkTheme = dark) {
            NoteEditorScreen(
                uiState = NoteEditorUiState(
                    isLoading = false,
                    decks = listOf(DeckOption("d", "Calculus")),
                    deckId = "d",
                    kind = NoteKind.Cloze,
                    front = TextFieldState("The **derivative** of \$x^2\$ is {{c1::\\(2x\\)::a function}}.\n- {{c2::\\[\\int_0^1 x\\,dx = \\tfrac12\\]}}"),
                    back = TextFieldState("![graph](media:${"3f".repeat(32)})\n`power rule`"),
                    tags = listOf("calculus"),
                ),
                onAction = {},
            )
        }
    }

    /** A wide window: the editor and, beside it, the preview of the side of the field edited last (the back). */
    @Test
    @Config(qualifiers = "w900dp-h900dp-xhdpi")
    fun editorWide() = captureRoboImage("src/androidHostTest/screenshots/create_editor_wide_light.png") {
        CompositionLocalProvider(LocalWindowLayout provides WindowLayout(wide = true)) {
            MnemoTheme {
                NoteEditorScreen(
                    uiState = NoteEditorUiState(
                        isLoading = false,
                        decks = listOf(DeckOption("d", "Neuroscience")),
                        deckId = "d",
                        front = TextFieldState("Which structure drives fear conditioning?"),
                        back = TextFieldState("The **amygdala**:\n- basolateral complex\n- central nucleus"),
                        target = EditorField.Back,
                    ),
                    onAction = {},
                )
            }
        }
    }

    @Test
    fun coAuthorLight() = captureRoboImage("src/androidHostTest/screenshots/create_coauthor_light.png") { CoAuthor(dark = false) }

    @Test
    fun coAuthorDark() = captureRoboImage("src/androidHostTest/screenshots/create_coauthor_dark.png") { CoAuthor(dark = true) }

    @Test
    fun bookImportLight() = captureRoboImage("src/androidHostTest/screenshots/create_book_import_light.png") { BookImport(dark = false) }

    @Test
    fun bookImportDark() = captureRoboImage("src/androidHostTest/screenshots/create_book_import_dark.png") { BookImport(dark = true) }

    @Test
    fun epubChaptersLight() = captureRoboImage("src/androidHostTest/screenshots/create_epub_chapters_light.png") { EpubChapters(dark = false) }

    @Test
    fun epubChaptersDark() = captureRoboImage("src/androidHostTest/screenshots/create_epub_chapters_dark.png") { EpubChapters(dark = true) }

    @Test
    fun linkSectionsLight() = captureRoboImage("src/androidHostTest/screenshots/create_link_sections_light.png") { LinkSections(dark = false) }

    @Test
    fun linkSectionsDark() = captureRoboImage("src/androidHostTest/screenshots/create_link_sections_dark.png") { LinkSections(dark = true) }

    @Test
    fun batchRunLight() = captureRoboImage("src/androidHostTest/screenshots/create_batch_run_light.png") { BatchRun(dark = false) }

    @Test
    fun batchRunDark() = captureRoboImage("src/androidHostTest/screenshots/create_batch_run_dark.png") { BatchRun(dark = true) }

    @Test
    fun pdfPagesLight() = captureRoboImage("src/androidHostTest/screenshots/create_pdf_pages_light.png") { PdfPages(dark = false, error = null) }

    @Test
    fun pdfPagesDark() = captureRoboImage("src/androidHostTest/screenshots/create_pdf_pages_dark.png") {
        PdfPages(dark = true, error = PdfPagesError.TooMany(selected = 400, limit = 300))
    }

    @Test
    fun pdfReadOptionsLight() = captureRoboImage("src/androidHostTest/screenshots/create_pdf_read_options_light.png") {
        PdfRead(dark = false, mode = PdfReadMode.Auto, pagesWithoutText = 6)
    }

    @Test
    fun pdfReadProgressDark() = captureRoboImage("src/androidHostTest/screenshots/create_pdf_read_progress_dark.png") {
        PdfRead(dark = true, mode = PdfReadMode.ReadWithAi, readState = PdfReadState.Running(done = 3, total = 12, page = 4), reading = true)
    }

    @Test
    fun pdfReadFailedLight() = captureRoboImage("src/androidHostTest/screenshots/create_pdf_read_failed_light.png") {
        PdfRead(
            dark = false,
            mode = PdfReadMode.ReadWithAi,
            readState = PdfReadState.Failed(PageReadFailure.Ai(AiFailure(AiProblem.RateLimited)), page = 4, done = 3, total = 12),
            transcribed = true,
        )
    }

    @Test
    fun pdfPageGridLight() = captureRoboImage("src/androidHostTest/screenshots/create_pdf_grid_light.png") { PageGrid(dark = false) }

    @Test
    fun pdfPageGridDark() = captureRoboImage("src/androidHostTest/screenshots/create_pdf_grid_dark.png") { PageGrid(dark = true) }

    @Test
    fun figureQueueLight() = captureRoboImage("src/androidHostTest/screenshots/create_figure_queue_light.png") { FigureQueue(dark = false) }

    @Test
    fun figureQueueDark() = captureRoboImage("src/androidHostTest/screenshots/create_figure_queue_dark.png") { FigureQueue(dark = true) }

    @Test
    fun figureCropperLight() = captureRoboImage("src/androidHostTest/screenshots/create_figure_cropper_light.png") { FigureCropper(dark = false) }

    @Test
    fun figureCropperDark() = captureRoboImage("src/androidHostTest/screenshots/create_figure_cropper_dark.png") { FigureCropper(dark = true) }

    @Test
    fun figureCropperNothingThere() = captureRoboImage("src/androidHostTest/screenshots/create_figure_cropper_blank.png") { FigureCropper(dark = false, problem = SourceProblem.BlankPage) }

    @Test
    fun pdfChaptersLight() = captureRoboImage("src/androidHostTest/screenshots/create_pdf_chapters_light.png") { PdfChapters(dark = false) }

    @Test
    fun pdfChaptersDark() = captureRoboImage("src/androidHostTest/screenshots/create_pdf_chapters_dark.png") { PdfChapters(dark = true) }

    @Test
    fun bookImportDrm() = captureRoboImage("src/androidHostTest/screenshots/create_book_import_drm.png") {
        MnemoTheme { BookImportScreen(BookImportUiState(problem = SourceProblem.Drm), onAction = {}, onClose = {}) }
    }

    /** Smart Extract with a 612-page PDF open: the Pages field (ADR 0014, P1), valid or with an error under it. */
    @androidx.compose.runtime.Composable
    private fun PdfPages(dark: Boolean, error: PdfPagesError?) {
        val provider = AiProvider(id = "p", name = "Groq", baseUrl = "https://api.groq.com/openai/v1", defaultModel = "llama-3.3-70b", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
        val text = "Mitochondria make most of the cell's ATP by oxidative phosphorylation."
        MnemoTheme(darkTheme = dark) {
            SmartExtractScreen(
                uiState = SmartExtractUiState(
                    isLoading = false,
                    route = AiRoute(AiTask.Extract, provider, "llama-3.3-70b", AiCapabilities(), usesDefault = true),
                    decks = listOf(DeckOption("d", "Cell biology")),
                    deckId = "d",
                    sourceKind = SourceKind.Pdf,
                    text = text,
                    title = "Cell biology",
                    pdf = PdfSummary(
                        handleId = "pdf",
                        title = "Cell biology",
                        pageCount = 612,
                        pages = if (error == null) "1-300" else "1-400",
                        error = error,
                        printedPages = "i–xii, 1–600",
                        chapters = pdfChapters(),
                    ),
                ),
                onAction = {},
                onSetUpAi = {},
            )
        }
    }

    /** The PDF source with a model that reads images set up (ADR 0014, P5): the mode, the quality, and where a read is. */
    @androidx.compose.runtime.Composable
    private fun PdfRead(
        dark: Boolean,
        mode: PdfReadMode,
        pagesWithoutText: Int = 0,
        readState: PdfReadState? = null,
        reading: Boolean = false,
        transcribed: Boolean = false,
    ) {
        val provider = AiProvider(id = "p", name = "Groq", baseUrl = "https://api.groq.com/openai/v1", defaultModel = "llama-4-scout", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
        val route = AiRoute(AiTask.ReadPages, provider, "llama-4-scout", AiCapabilities(vision = true), usesDefault = true)
        val text = "# Cell biology\n\nMitochondria make most of the cell's ATP by oxidative phosphorylation."
        MnemoTheme(darkTheme = dark) {
            SmartExtractScreen(
                uiState = SmartExtractUiState(
                    isLoading = false,
                    route = route.copy(task = AiTask.Extract),
                    readRoute = route,
                    decks = listOf(DeckOption("d", "Cell biology")),
                    deckId = "d",
                    sourceKind = SourceKind.Pdf,
                    text = text,
                    title = "Cell biology (scan)",
                    reading = reading,
                    pdf = PdfSummary(
                        handleId = "pdf",
                        title = "Cell biology (scan)",
                        pageCount = 12,
                        pages = "",
                        mode = mode,
                        quality = PdfQuality.High,
                        pagesWithoutText = pagesWithoutText,
                        readState = readState,
                        transcribed = transcribed,
                    ),
                ),
                onAction = {},
                onSetUpAi = {},
            )
        }
    }

    /**
     * Cards from page images (ADR 0014, P6): the grid of a 12-page deck of slides with four pages ticked, and the queue
     * under it with two cards that name their pages. The pictures are generated: a shade for each page.
     */
    @androidx.compose.runtime.Composable
    private fun PageGrid(dark: Boolean) {
        val provider = AiProvider(id = "p", name = "Groq", baseUrl = "https://api.groq.com/openai/v1", defaultModel = "llama-4-scout", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
        val route = AiRoute(AiTask.ReadPages, provider, "llama-4-scout", AiCapabilities(vision = true), usesDefault = true)
        val handle = PdfHandle("pdf", PdfInfo(12, "Cell biology slides"))
        val pages = PageImages(handle, PdfQuality.Standard, listOf(2, 3, 4))
        val files = object : PdfPageFiles {
            override suspend fun thumbnail(page: Int) = if (page == 7) null else java.io.File("p$page.jpg")

            override suspend fun page(page: Int) = java.io.File("p$page.jpg")
        }
        val loader = object : MediaImageLoader {
            // Decoded in place, so the pictures are in before the screenshot is taken.
            override val loadingContext = EmptyCoroutineContext

            override fun load(hash: String): ImageBitmap? = null

            override fun loadFile(file: java.io.File): ImageBitmap {
                if (file.name.startsWith("fig")) return diagram(300, 190)
                val page = file.name.filter { it.isDigit() }.toInt()
                val bitmap = ImageBitmap(160, 120)
                Canvas(bitmap).drawRect(Rect(0f, 0f, 160f, 120f), Paint().apply { color = Color.hsv((page * 29f) % 360f, 0.25f, 0.95f) })
                return bitmap
            }
        }
        MnemoTheme(darkTheme = dark) {
            CompositionLocalProvider(LocalMediaImageLoader provides loader) {
                SmartExtractScreen(
                    uiState = SmartExtractUiState(
                        isLoading = false,
                        route = route.copy(task = AiTask.Extract),
                        readRoute = route,
                        decks = listOf(DeckOption("d", "Cell biology")),
                        deckId = "d",
                        sourceKind = SourceKind.Pdf,
                        pdf = PdfSummary(
                            handleId = "pdf",
                            title = "Cell biology slides",
                            pageCount = 12,
                            pages = "2-4, 9",
                            mode = PdfReadMode.PageImages,
                            selectedPages = setOf(2, 3, 4, 9),
                        ),
                        generation = GenerationState.Done(2),
                        queue = listOf(
                            QueueItem(
                                GeneratedCard("1", NoteKind.Basic, "What does the arrow from the nucleus to the ribosome show?", "mRNA leaving the nucleus", listOf("cells"), page = 2),
                                part = SourcePart(""),
                                pages = pages,
                            ),
                            QueueItem(
                                GeneratedCard("2", NoteKind.Cloze, "{{c1::Ribosomes}} build proteins from amino acids.", "", page = 4),
                                part = SourcePart(""),
                                pages = pages,
                            ),
                        ),
                    ),
                    onAction = {},
                    onSetUpAi = {},
                    pageFiles = files,
                )
            }
        }
    }

    /** Two queued cards from page 2 of an open PDF: one with a figure cut for its back, one that can still get one. */
    @androidx.compose.runtime.Composable
    private fun FigureQueue(dark: Boolean) {
        val pages = PageImages(PdfHandle("pdf", PdfInfo(12, "Cell biology slides")), PdfQuality.Standard, listOf(2, 3, 4))
        val loader = object : MediaImageLoader {
            // Decoded in place, so the pictures are in before the screenshot is taken.
            override val loadingContext = EmptyCoroutineContext

            override fun load(hash: String): ImageBitmap? = null

            override fun loadFile(file: java.io.File): ImageBitmap = diagram(300, 190)
        }
        MnemoTheme(darkTheme = dark) {
            CompositionLocalProvider(LocalMediaImageLoader provides loader) {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                ) {
                    ReviewCard(
                        item = QueueItem(
                            GeneratedCard("1", NoteKind.Basic, "What does the arrow from the nucleus to the ribosome show?", "mRNA leaving the nucleus", listOf("cells"), page = 2),
                            part = SourcePart(""),
                            pages = pages,
                            figure = QueueFigure(2, PageRegion(0.1f, 0.2f, 0.9f, 0.7f), FigureSide.Back, java.io.File("fig-p2.png")),
                        ),
                        number = 1,
                        editing = false,
                        modelId = "llama-4-scout",
                        onAction = {},
                        canOpenPage = true,
                    )
                    ReviewCard(
                        item = QueueItem(GeneratedCard("2", NoteKind.Cloze, "{{c1::Ribosomes}} build proteins from amino acids.", "", page = 4), part = SourcePart(""), pages = pages),
                        number = 2,
                        editing = false,
                        modelId = "llama-4-scout",
                        onAction = {},
                        canOpenPage = true,
                    )
                }
            }
        }
    }

    /** A made-up diagram: boxes joined by an arrow, standing for a figure cut from a slide. */
    private fun diagram(width: Int, height: Int): ImageBitmap {
        val bitmap = ImageBitmap(width, height)
        val canvas = Canvas(bitmap)
        canvas.drawRect(Rect(0f, 0f, width.toFloat(), height.toFloat()), Paint().apply { color = Color.White })
        canvas.drawRect(Rect(20f, 60f, 110f, 130f), Paint().apply { color = Color(0xFF7BA7D9) })
        canvas.drawRect(Rect(190f, 60f, 280f, 130f), Paint().apply { color = Color(0xFFE0A458) })
        canvas.drawRect(Rect(110f, 92f, 190f, 98f), Paint().apply { color = Color(0xFF333333) })
        return bitmap
    }

    /** The crop screen on page 2 with a box over a made-up slide, as the page picture a loader would give. */
    @androidx.compose.runtime.Composable
    private fun FigureCropper(dark: Boolean, problem: SourceProblem? = null) {
        val files = object : PdfPageFiles {
            override suspend fun thumbnail(page: Int) = java.io.File("p$page.jpg")

            override suspend fun page(page: Int) = java.io.File("p$page.jpg")
        }
        val loader = object : MediaImageLoader {
            // Decoded in place, so the pictures are in before the screenshot is taken.
            override val loadingContext = EmptyCoroutineContext

            override fun load(hash: String): ImageBitmap? = null

            override fun loadFile(file: java.io.File): ImageBitmap {
                val bitmap = ImageBitmap(400, 300)
                val canvas = Canvas(bitmap)
                canvas.drawRect(Rect(0f, 0f, 400f, 300f), Paint().apply { color = Color(0xFFF7F4EC) })
                canvas.drawRect(Rect(30f, 25f, 370f, 50f), Paint().apply { color = Color(0xFF444444) })
                canvas.drawRect(Rect(50f, 110f, 160f, 200f), Paint().apply { color = Color(0xFF7BA7D9) })
                canvas.drawRect(Rect(240f, 110f, 350f, 200f), Paint().apply { color = Color(0xFFE0A458) })
                canvas.drawRect(Rect(160f, 150f, 240f, 158f), Paint().apply { color = Color(0xFF333333) })
                canvas.drawRect(Rect(30f, 250f, 280f, 262f), Paint().apply { color = Color(0xFF999999) })
                return bitmap
            }
        }
        MnemoTheme(darkTheme = dark) {
            CompositionLocalProvider(LocalMediaImageLoader provides loader) {
                androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.surface) {
                    FigureCropperContent(
                        edit = FigureEdit(
                            cardId = "1",
                            page = 2,
                            region = PageRegion(0.1f, 0.3f, 0.92f, 0.72f),
                            side = FigureSide.Front,
                            sides = listOf(FigureSide.Front, FigureSide.Back),
                            problem = problem,
                        ),
                        pageFiles = files,
                        onAction = {},
                        modifier = Modifier.height(640.dp),
                    )
                }
            }
        }
    }

    private fun pdfChapters() = listOf(
        PdfChapterOption(0, "Preface", 1, 13, "ii", 1),
        PdfChapterOption(1, "Part I: Foundations", 1, 14, "1", 140),
        PdfChapterOption(2, "Chapter 1: Cells", 2, 14, "1", 62),
        PdfChapterOption(3, "Chapter 2: Tissues", 2, 76, "63", 78),
        PdfChapterOption(4, "Part II: Systems", 1, 154, "141", 460),
    )

    /** The list inside Smart Extract's chapter dialog for a textbook: parts, chapters under them, two ticked. */
    @androidx.compose.runtime.Composable
    private fun PdfChapters(dark: Boolean) {
        MnemoTheme(darkTheme = dark) {
            androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh) {
                androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
                    androidx.compose.material3.Text("Chapters", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
                    PdfChapterList(pdfChapters(), selected = setOf(2, 3), onToggle = {})
                }
            }
        }
    }

    @Test
    fun advancedOpenAndNothingToLearn() = captureRoboImage("src/androidHostTest/screenshots/create_extract_advanced_light.png") { AdvancedOpen() }

    @Test
    fun advancedChangedAndClosed() = captureRoboImage("src/androidHostTest/screenshots/create_extract_advanced_changed_light.png") { AdvancedOpen(open = false, changed = true) }

    /** Smart Extract with its Advanced options open (ADR 0015) after a run on a story that had nothing to learn; or closed with settings changed (C5). */
    @androidx.compose.runtime.Composable
    private fun AdvancedOpen(open: Boolean = true, changed: Boolean = false) {
        val provider = AiProvider(id = "p", name = "Groq", baseUrl = "https://api.groq.com/openai/v1", defaultModel = "llama-3.3-70b", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
        MnemoTheme {
            SmartExtractScreen(
                uiState = SmartExtractUiState(
                    isLoading = false,
                    route = AiRoute(AiTask.Extract, provider, "llama-3.3-70b", AiCapabilities(), usesDefault = true),
                    decks = listOf(DeckOption("d", "Novels::Prologue")),
                    deckId = "d",
                    text = "The ferry to Vaasa left at six in the evening, and by half past five the queue of cars already reached back past the petrol station.",
                    showAdvanced = open,
                    options = if (changed) {
                        ExtractOptions(language = "Spanish", overlap = Overlap.Always, contextSummary = ContextSummary.Off)
                    } else {
                        ExtractOptions()
                    },
                    generation = GenerationState.Done(0),
                ),
                onAction = {},
                onSetUpAi = {},
            )
        }
    }

    @Test
    fun contextSummaryLight() = captureRoboImage("src/androidHostTest/screenshots/create_extract_context_light.png") { ContextSummaryCard() }

    /** Smart Extract after a run on a long chapter: the summary that went with every part, open above the queue (ADR 0015, C4). */
    @androidx.compose.runtime.Composable
    private fun ContextSummaryCard() {
        val provider = AiProvider(id = "p", name = "Groq", baseUrl = "https://api.groq.com/openai/v1", defaultModel = "llama-3.3-70b", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
        val text = "Loss aversion is the tendency to feel a loss more strongly than an equal gain."
        MnemoTheme {
            SmartExtractScreen(
                uiState = SmartExtractUiState(
                    isLoading = false,
                    route = AiRoute(AiTask.Extract, provider, "llama-3.3-70b", AiCapabilities(), usesDefault = true),
                    decks = listOf(DeckOption("d", "Psychology::Decisions")),
                    deckId = "d",
                    text = text,
                    title = "Choices under risk",
                    parts = 5,
                    generation = GenerationState.Done(2),
                    context = SourceContext(
                        "A chapter on how people decide under risk. It builds up prospect theory: losses weigh more than gains, and the reference point decides what counts as a loss. " +
                            "The shipwreck story illustrates loss aversion; the taxi-driver study illustrates the reference point.",
                        expanded = true,
                    ),
                    queue = listOf(
                        QueueItem(GeneratedCard("1", NoteKind.Basic, "What is loss aversion?", "Feeling a loss more strongly than an equal gain.", listOf("decisions")), SourcePart(text)),
                        QueueItem(GeneratedCard("2", NoteKind.Cloze, "The {{c1::reference point}} decides what counts as a loss.", ""), SourcePart(text)),
                    ),
                ),
                onAction = {},
                onSetUpAi = {},
            )
        }
    }

    /** Smart Extract in the middle of a book run: chapter 3 of 8 is done and waits for its review. */
    @androidx.compose.runtime.Composable
    private fun BatchRun(dark: Boolean) {
        val provider = AiProvider(id = "p", name = "Groq", baseUrl = "https://api.groq.com/openai/v1", defaultModel = "llama-3.3-70b", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
        val text = "Natural selection acts on the variation that already exists in every population."
        val chapters = listOf("Variation under domestication", "Variation under nature", "Struggle for existence", "Natural selection", "Laws of variation", "Difficulties", "Instinct", "Hybridism")
            .mapIndexed { index, title -> ChapterOption(index, title, 4000, ChapterKind.Content, false) }
        MnemoTheme(darkTheme = dark) {
            SmartExtractScreen(
                uiState = SmartExtractUiState(
                    isLoading = false,
                    route = AiRoute(AiTask.Extract, provider, "llama-3.3-70b", AiCapabilities(), usesDefault = true),
                    decks = listOf(DeckOption("d", "Origin::03 Struggle for existence")),
                    deckId = "d",
                    text = text,
                    title = "Origin — Struggle for existence",
                    batch = BookBatch(chapters, position = 2),
                    generation = GenerationState.Done(2),
                    queue = listOf(
                        QueueItem(GeneratedCard("1", NoteKind.Basic, "What does natural selection act on?", "The variation that already exists in a population.", listOf("selection")), SourcePart(text)),
                        QueueItem(GeneratedCard("2", NoteKind.Cloze, "Natural selection acts on {{c1::existing variation}}.", ""), SourcePart(text)),
                    ),
                ),
                onAction = {},
                onSetUpAi = {},
            )
        }
    }

    /** The list inside Smart Extract's chapter dialog (a dialog is its own window, which the screenshot doesn't take). */
    @androidx.compose.runtime.Composable
    private fun EpubChapters(dark: Boolean) {
        val chapters = listOf(
            ChapterOption(0, "Title page", 3, ChapterKind.FrontMatter, false),
            ChapterOption(1, "Introduction", 3100, ChapterKind.Content, false),
            ChapterOption(2, "Variation under domestication", 5200, ChapterKind.Content, false),
            ChapterOption(3, "Struggle for existence", 4100, ChapterKind.Content, true),
            ChapterOption(4, "Index", 900, ChapterKind.BackMatter, false),
        )
        MnemoTheme(darkTheme = dark) {
            androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh) {
                androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
                    androidx.compose.material3.Text(
                        "Chapters of On the Origin of Species",
                        style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                    )
                    ChapterOptionList(BookSummary("On the Origin of Species", "Charles Darwin", chapters, false), selectedId = 2, onSelect = {})
                }
            }
        }
    }

    /** The list inside Smart Extract's section dialog, for an article: the lead, sections and a subsection. */
    @androidx.compose.runtime.Composable
    private fun LinkSections(dark: Boolean) {
        val sections = SectionsSummary(
            options = listOf(
                SectionOption(0, null, 0, 180),
                SectionOption(1, "Structure", 2, 640),
                SectionOption(2, "Hemispheric specializations", 3, 310),
                SectionOption(3, "Function", 2, 1250),
                SectionOption(4, "Clinical significance", 2, 980),
            ),
            selected = setOf(0, 1, 2, 3),
        )
        MnemoTheme(darkTheme = dark) {
            androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh) {
                androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
                    androidx.compose.material3.Text("Sections of Amygdala", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
                    SectionOptionList(sections, onToggle = {})
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun BookImport(dark: Boolean) {
        fun chapter(id: Int, title: String, words: Int, kind: ChapterKind = ChapterKind.Content) =
            BookChapter(id, title, "word ".repeat(words), kind)
        val book = BookSource(
            title = "On the Origin of Species",
            author = "Charles Darwin",
            chapters = listOf(
                chapter(0, "Title page", 12, ChapterKind.FrontMatter),
                chapter(1, "Variation under domestication", 5200),
                chapter(2, "Variation under nature", 3100),
                chapter(3, "Struggle for existence", 4100),
                chapter(4, "Natural selection", 7300),
                chapter(5, "Glossary and index", 900, ChapterKind.BackMatter),
            ),
        )
        MnemoTheme(darkTheme = dark) {
            BookImportScreen(
                uiState = BookImportUiState(
                    book = book,
                    wordCounts = book.chapters.associate { it.id to it.wordCount },
                    bookName = book.title,
                    checked = setOf(1, 2, 3, 4),
                    existing = setOf(1),
                ),
                onAction = {},
                onClose = {},
            )
        }
    }

    @androidx.compose.runtime.Composable
    private fun CoAuthor(dark: Boolean) {
        val now = Instant.EPOCH
        fun note(id: String, front: String) = Note(id, "d", NoteType.Basic.id, listOf(front, "ATP"), createdAt = now, updatedAt = now)
        MnemoTheme(darkTheme = dark) {
            CoAuthorScreen(
                uiState = CoAuthorUiState(
                    isLoading = false,
                    decks = listOf(DeckOption("d", "Biology::Cells")),
                    deckId = "d",
                    messages = listOf(
                        CoAuthorMessage.User("1", "What topics am I missing?"),
                        CoAuthorMessage.Reply("2", "You have nothing on **enzymes** or the **cell cycle** yet.", done = true),
                        CoAuthorMessage.Suggestions(
                            "3", "enzymes",
                            listOf(
                                SuggestedCard(GeneratedCard("g1", NoteKind.Basic, "What do enzymes lower?", "Activation energy")),
                                SuggestedCard(GeneratedCard("g2", NoteKind.Cloze, "Enzymes bind substrates at the {{c1::active site}}.", "")),
                            ),
                            done = true,
                        ),
                        CoAuthorMessage.Duplicates(
                            "4",
                            listOf(DuplicateGroup(listOf(note("a", "What do mitochondria make?"), note("b", "What do **mitochondria** make?")), 1.0)),
                        ),
                    ),
                ),
                onAction = {},
                onSetUpAi = {},
            )
        }
    }
}
