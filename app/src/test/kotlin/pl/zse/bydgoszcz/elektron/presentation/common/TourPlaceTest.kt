package pl.zse.bydgoszcz.elektron.presentation.common

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.domain.model.TransitPreferences
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.presentation.settings.SettingsHome
import pl.zse.bydgoszcz.elektron.presentation.settings.SettingsViewModel
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Przewodnik w poziomie i przy największych literach: wskazany wiersz jest cały na ekranie, a przyciski dymku zawsze widać. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w760dp-h360dp-land-mdpi")
class TourPlaceTest {
    /** Kroki przewodnika po kategoriach Ustawień - jeden po drugim, na prawdziwej liście. */
    private fun eachSettingsStep(glass: Boolean, check: ComposeHost.(TourState) -> Unit) {
        val tour = TourState()
        tour.stepsProvider = { tourSteps(moreEnabled = true, transitVisible = true) }
        ComposeHost {
            ElektronTheme(darkTheme = false, glass = GlassSetting(enabled = glass)) {
                CompositionLocalProvider(LocalTour provides tour) {
                    Box(Modifier.fillMaxSize()) {
                        SettingsHome(SettingsViewModel.State(ready = true), TransitPreferences(), devMode = false, onSelectClass = {}, onOpenGroups = {}) {}
                        TourOverlay(tour)
                    }
                }
            }
        }.use { host ->
            tour.start(title = "Klasa i grupy")
            repeat(tour.steps.size - tour.index) {
                host.frames(120)
                host.check(tour)
                tour.next()
            }
        }
    }

    @Test fun settingsRowIsWholeAndNotCoveredInLandscape() = listOf(false, true).forEach { glass ->
        eachSettingsStep(glass) { tour ->
            val step = tour.step!!
            val row = tour.placeOf(step.target!!)!!
            val seen = row.boundsInWindow()
            assertEquals("${step.title}, szkło=$glass: $seen", row.size.height.toFloat(), seen.height, 0.5f)
            // Karta klasy zajmuje pół ekranu - dymek może na nią zajść. Wiersze mają zostać odsłonięte.
            if (step.target != "settings:class") {
                val card = node(step.text).boundsInRoot
                assertTrue("${step.title}, szkło=$glass: dymek $card, wiersz $seen", !card.overlaps(seen))
            }
        }
    }

    /** Duże litery w pionie: przy wierszu w środku ekranu dymek nie mieścił się ani nad nim, ani pod nim, więc go zasłaniał. */
    @Test fun settingsRowIsNotCoveredAtLargeLetters() = listOf("w320dp-h560dp-mdpi" to 1.3f, "w360dp-h700dp-mdpi" to 2f).forEach { (screen, letters) ->
        RuntimeEnvironment.setQualifiers(screen)
        RuntimeEnvironment.setFontScale(letters)
        eachSettingsStep(glass = letters == 2f) { tour ->
            val step = tour.step!!
            val row = tour.placeOf(step.target!!)!!
            val seen = row.boundsInWindow()
            val card = node(step.text).boundsInRoot
            assertEquals("$screen, ${step.title}: $seen", row.size.height.toFloat(), seen.height, 0.5f)
            if (step.target != "settings:class") assertTrue("$screen, ${step.title}: dymek $card, wiersz $seen", !card.overlaps(seen))
        }
    }

    @Test fun buttonsStayWholeAndOnTheScreenAtTheLargestLetters() = listOf("w320dp-h640dp-mdpi", "w640dp-h320dp-land-mdpi").forEach { screen ->
        RuntimeEnvironment.setQualifiers(screen)
        RuntimeEnvironment.setFontScale(2f)
        val height = if ("land" in screen) 320f else 640f
        eachSettingsStep(glass = false) { tour ->
            val labels = if (tour.index == tour.steps.lastIndex) listOf("Gotowe") else listOf("Pomiń", "Dalej")
            labels.forEach { label ->
                val written = written(label)
                assertTrue("$screen, ${tour.step!!.title}: $label", written.lineCount == 1 && written.getLineRight(0) <= written.size.width + 1f)
                val button = nodes().first { label(it) == label }.boundsInRoot
                assertTrue("$screen, ${tour.step!!.title}: $label $button", button.height >= 40f && button.bottom <= height)
            }
        }
    }

    /** W poziomie nie ma "Więcej" ani jego kroku, więc numery dalszych kroków są inne niż w pionie. */
    @Test fun rotationKeepsTheSameStep() {
        val tour = TourState()
        tour.stepsProvider = { tourSteps(moreEnabled = true, transitVisible = true) }
        tour.start()
        while (tour.step!!.title != "Klasa i grupy") tour.next()
        val upright = tour.index
        val turned = TourState()
        turned.stepsProvider = { tourSteps(moreEnabled = false, transitVisible = true) }
        turned.start(upright, tour.step!!.title)
        assertEquals("Klasa i grupy", turned.step!!.title)
        // Krok, którego po obróceniu nie ma: przewodnik idzie dalej, zamiast zaczynać od początku.
        val more = tour.steps.indexOfFirst { it.openMore }
        turned.finish()
        turned.start(more, tour.steps[more].title)
        assertEquals("Przejazdy", turned.step!!.title)
    }
}
