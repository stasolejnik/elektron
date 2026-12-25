package pl.zse.bydgoszcz.elektron.presentation.announcements

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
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

/** Tabela w treści ogłoszenia przy dużych literach. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h740dp-mdpi")
class ArticleTableTest {
    private val plan = listOf(listOf("Godzina", "Wydarzenie", "Miejsce"), listOf("9:30-12:00", "Uroczyste rozpoczęcie", "Aula"),
        listOf("12:15-13:00", "Spotkanie z wychowawcami", "Sale lekcyjne"))
    private val hours = listOf(listOf("Dzień", "1", "2", "3", "4"), listOf("Poniedziałek", "matematyka", "przedsiębiorczość", "wf", "informatyka"))

    /** Słowa i godziny zostają w całości. Dawniej "Wydarz|enie" i "9:30-1|2:00", bo tabela zawsze mieściła się na ekranie. */
    @Test fun wordsAreNotBroken() = listOf(plan, hours).forEach { rows ->
        for (letters in listOf(1f, 1.3f, 2f)) {
            RuntimeEnvironment.setFontScale(letters)
            ComposeHost {
                ElektronTheme(darkTheme = false) {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        ArticleBlockViews.TableBlock(ArticleBlocks.Table(rows.map { row -> row.map { listOf(ArticleBlocks.Span(it)) } })) {}
                    }
                }
            }.use { host ->
                rows.flatten().forEach { assertEquals("$it x$letters", emptyList<String>(), host.broken(it)) }
                // Tabela, która się mieści, zajmuje całą szerokość i się nie przesuwa. Szersza ma komórki poza ekranem, do przesunięcia.
                val scrolls = host.nodes().any { SemanticsProperties.HorizontalScrollAxisRange in it.config }
                assertEquals("$rows x$letters", rows === hours || letters > 1f, scrolls)
            }
        }
    }

    /** Długi adres strony łamie się, zamiast przesuwać całą tabelę poza ekran. */
    @Test fun longAddressDoesNotPushTheTableAway() {
        val address = "https://example.org/" + "dokument".repeat(8)
        ComposeHost {
            ElektronTheme(darkTheme = false) {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    ArticleBlockViews.TableBlock(ArticleBlocks.Table(listOf(listOf("Regulamin", address).map { listOf(ArticleBlocks.Span(it)) }))) {}
                }
            }
        }.use { host ->
            assertEquals(emptyList<String>(), host.broken("Regulamin"))
            assertTrue(host.written(address).lineCount > 1)
            assertTrue(host.nodes().none { SemanticsProperties.HorizontalScrollAxisRange in it.config })
        }
    }

    @Test fun columnsHoldTheirWordsAndShareTheRest() {
        fun widths(available: Float, vararg columns: Triple<Float, Float, Float>) =
            columnWidths(available, columns.map { it.first }, columns.map { it.second }, columns.map { it.third })
        // Wszystko się mieści: wolne 100 dp po równo albo według udziałów.
        assertEquals(listOf(100f, 200f), widths(300f, Triple(50f, 50f, 1f), Triple(120f, 150f, 1f)).map { Math.round(it / 100) * 100f })
        assertEquals(300f, widths(300f, Triple(50f, 50f, 1f), Triple(120f, 150f, 3f)).sum(), 0.01f)
        // Mieszczą się same słowa: zdania się zawijają, nic się nie przesuwa.
        val tight = widths(300f, Triple(100f, 400f, 1f), Triple(90f, 500f, 1f), Triple(80f, 90f, 1f))
        assertEquals(300f, tight.sum(), 0.01f)
        assertTrue("$tight", tight[0] >= 100f && tight[1] >= 90f && tight[2] >= 80f)
        // Nie mieszczą się słowa: tabela jest szersza od ekranu.
        assertEquals(listOf(140f, 160f, 140f), widths(300f, Triple(110f, 400f, 1f), Triple(160f, 500f, 1f), Triple(100f, 140f, 1f)))
        // Więcej kolumn: do 140 dp, a wąskie mają tyle, ile potrzebują; żadna nie jest szersza od ekranu.
        assertEquals(listOf(140f, 40f, 140f, 300f), widths(300f, Triple(50f, 400f, 1f), Triple(30f, 40f, 1f), Triple(60f, 500f, 1f), Triple(900f, 900f, 1f)))
    }
}
