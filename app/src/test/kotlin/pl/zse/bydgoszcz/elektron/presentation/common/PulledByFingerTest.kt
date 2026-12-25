package pl.zse.bydgoszcz.elektron.presentation.common

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Arkusz i kółko odświeżania idą za palcem. Przewijanie bez palca (czytnik ekranu, klawiatura, mysz) tylko przewija treść. */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class PulledByFingerTest {
    private val looks = listOf(GlassSetting(enabled = false), GlassSetting(enabled = true))

    @Composable private fun Lines() = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { repeat(60) { Text("Wiersz $it.") } }

    private fun ComposeHost.top() = node("Wiersz 0.").positionInWindow.y

    /**
     * Dawniej strona w dół i dwie w górę wysuwały arkusz poza ekran: niewidoczny, zasłaniał aplikację, a Wstecz go nie
     * zamykał. Tak przewija czytnik ekranu.
     */
    @Test fun sheetStaysOpenWhenScrolledWithoutAFinger() = looks.forEach { look ->
        var closed = 0
        ComposeHost {
            ElektronTheme(darkTheme = false, glass = look) { ElektronSheet({ closed++ }, rememberExpandedSheetState()) { Lines() } }
        }.use { host ->
            val top = host.top()
            host.scrollText("Wiersz 0.", 100f); assertEquals("$look", top - 100, host.top(), 1f)
            host.scrollText("Wiersz 0.", -4000f); assertEquals("$look", top, host.top(), 1f)

            assertTrue("$look", host.readerScroll("Wiersz 0.", forward = true))
            assertTrue("$look ${host.top()}", host.top() < top - 200)
            repeat(3) { host.readerScroll("Wiersz 0.", forward = false) }
            assertEquals("$look", top, host.top(), 1f)
            assertEquals("$look", 0, closed)

            ShadowDialog.getLatestDialog().onBackPressed(); host.frames()
            assertEquals("$look", 1, closed)
        }
    }

    @Test fun fingerStillClosesTheSheet() = looks.forEach { look ->
        var closed = 0
        ComposeHost {
            ElektronTheme(darkTheme = false, glass = look) { ElektronSheet({ closed++ }, rememberExpandedSheetState()) { Lines() } }
        }.use { host ->
            val line = host.node("Wiersz 2.").boundsInWindow.center
            // Krótki ruch: arkusz wraca na miejsce.
            val top = host.top()
            host.drag(line, line + Offset(0f, 40f))
            assertEquals("$look", top, host.top(), 1f)
            assertEquals("$look", 0, closed)
            host.drag(line, line + Offset(0f, 450f))
            assertEquals("$look", 1, closed)
        }
    }

    /** Dawniej kółko odświeżania zostawało po takim przewinięciu na ekranie, a następne dotknięcie listy odświeżało dane. */
    @Test fun listIsRefreshedOnlyByAFinger() = looks.forEach { look ->
        var refreshed = 0
        ComposeHost {
            ElektronTheme(darkTheme = false, glass = look) { ElektronRefreshBox(false, { refreshed++ }, Modifier.fillMaxSize()) { Lines() } }
        }.use { host ->
            fun pulled() = host.nodes().any { SemanticsProperties.ProgressBarRangeInfo in it.config }
            val top = host.top()
            host.scrollText("Wiersz 0.", 100f); host.scrollText("Wiersz 0.", -4000f)
            assertEquals("$look", top, host.top(), 1f)
            assertFalse("$look", pulled())
            host.readerScroll("Wiersz 0.", forward = true); repeat(3) { host.readerScroll("Wiersz 0.", forward = false) }
            assertFalse("$look", pulled())
            val line = host.node("Wiersz 2.").boundsInWindow.center
            host.touch(line)
            assertEquals("$look", 0, refreshed)

            host.press(line); host.frames(2)
            for (step in 1..10) { host.moveTo(line + Offset(0f, 40f * step)); host.frames(2) }
            assertTrue("$look", pulled())
            host.release(line + Offset(0f, 400f)); host.frames()
            assertEquals("$look", 1, refreshed)
            assertFalse("$look", pulled())
        }
    }
}
