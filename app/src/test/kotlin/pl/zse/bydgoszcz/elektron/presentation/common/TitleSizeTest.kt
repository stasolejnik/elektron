package pl.zse.bydgoszcz.elektron.presentation.common

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Tytuł ekranu i podpowiedź wyszukiwania przy największych literach: długie maleją zamiast się urywać. */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
class TitleSizeTest {
    /** Złożony tytuł paska i ten sam napis bez dopasowywania. */
    private fun title(text: String): Pair<TextLayoutResult, TextLayoutResult> {
        fun written(content: @Composable () -> Unit) =
            ComposeHost { ElektronTheme(darkTheme = false, content = content) }.use { it.written(text) }
        return written {
            LargeTitleBar(text, navigationIcon = { IconButton({}) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Wstecz") } })
        } to written { Box { Text(text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) } }
    }

    @Test fun onlyTitlesThatWouldBeCutShrink() {
        RuntimeEnvironment.setFontScale(2f)
        val (short, full) = title("Dane")
        assertEquals(full.size.width, short.size.width)
        listOf("Pasek nawigacji", "Przedmioty i nauczyciele").forEach { name ->
            val (bar, whole) = title(name)
            assertTrue("$name: ${bar.size} z ${whole.size}", bar.size.width < whole.size.width)
            assertTrue(name, bar.lineCount == 1 && !bar.isLineEllipsized(0))
        }
    }

    /** Podpowiedź pola wyszukiwania też maleje. Dawniej na małym ekranie zostawało z niej "Szukaj w ogłosz…". */
    @Test fun searchHintIsNotCut() {
        for ((letters, hints) in listOf(1f to listOf("Numer sali lub przedmiot"), 2f to listOf("Szukaj w ogłoszeniach", "Szukaj w całej szkole"))) {
            RuntimeEnvironment.setFontScale(letters)
            hints.forEach { hint ->
                val shown = ComposeHost { ElektronTheme(darkTheme = false) { SearchField("", hint) {} } }.use { it.written(hint) }
                assertTrue("$hint przy $letters", shown.lineCount == 1 && !shown.isLineEllipsized(0))
            }
        }
    }
}
