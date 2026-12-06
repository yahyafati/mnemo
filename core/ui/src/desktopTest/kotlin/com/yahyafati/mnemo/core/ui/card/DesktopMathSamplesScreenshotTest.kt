package com.yahyafati.mnemo.core.ui.card

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.model.CardSides
import com.yahyafati.mnemo.core.ui.card.samples.MathSamples
import com.yahyafati.mnemo.core.ui.platform.desktop.ProvideDesktopPlatform
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Each of [MathSamples] on a phone-width card, the prompt above and the answer below, framed the way the study
 * screen frames a card (`FlashCard`: a surface whose content scrolls, which clips what is drawn outside it). First
 * recorded before the fixes of editing roadmap E1–E2 (E0), so the history of each screenshot shows what changed. Since
 * E1 no formula's bottom is cut or drawn over the next line; since E2 a formula wider than the card (`long_display`,
 * `long_inline`, `wide_inline`) is on a line of its own that scrolls sideways, faded at the edge that has more.
 *
 * Record:  ./gradlew :core:ui:recordRoborazziDesktop --tests "*DesktopMathSamplesScreenshotTest*"
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(Parameterized::class)
class DesktopMathSamplesScreenshotTest(private val sample: MathSamples.Sample) {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun theCardShowsTheWholeFormula() = runDesktopComposeUiTest(width = 400, height = 760) {
        setContent {
            ProvideDesktopPlatform(mediaDirectory = folder.newFolder("media")) {
                MnemoTheme(darkTheme = false) {
                    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shadowElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        ) {
                            // As in FlashCard: the padding is outside the scrolling face, so the scroll's clip
                            // is right under the last line.
                            Column(Modifier.padding(24.dp)) {
                                CardFace(
                                    sides = CardSides(front = sample.card, back = sample.card),
                                    revealed = true,
                                    modifier = Modifier.verticalScroll(rememberScrollState()),
                                )
                            }
                        }
                    }
                }
            }
        }
        waitForIdle()
        onRoot().captureRoboImage("src/desktopTest/screenshots/card_math_samples_${sample.id}.png")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun samples(): List<MathSamples.Sample> = MathSamples.all
    }
}
