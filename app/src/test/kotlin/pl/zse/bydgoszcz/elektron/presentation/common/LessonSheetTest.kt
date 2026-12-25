package pl.zse.bydgoszcz.elektron.presentation.common

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsProperties
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Szczegóły lekcji w czytniku ekranu. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class LessonSheetTest {
    /** Uchwyt arkusza da się dotknąć (zamyka okno), więc musi się nazywać. Dawniej był "bez etykiety". */
    @Test fun everyButtonHasAName() = listOf(false, true).forEach { glass ->
        ComposeHost {
            ElektronTheme(darkTheme = false, glass = GlassSetting(enabled = glass)) {
                LessonSheet("fizyka", LocalDate.of(2027, 1, 12), 3, LocalTime.of(9, 50) to LocalTime.of(10, 35), onDismiss = {}) { Text("Treść") }
            }
        }.use { host ->
            assertTrue("szkło=$glass", SemanticsProperties.Heading in host.node("fizyka").config)
            host.node("Uchwyt do przeciągania")
            assertEquals("szkło=$glass", emptyList<String>(), host.unnamed().map { "${it.boundsInWindow} ${it.config}" })
        }
    }
}
