package pl.zse.bydgoszcz.elektron.domain.model

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Telefon ma inny silnik wyrażeń regularnych (ICU) niż testy na komputerze. Klasa znaków zaczęta od dwukropka to dla niego
 * początek nazwy "[:alpha:]": gdy dalej jest ":]", odrzuca cały wzorzec i aplikacja się wywala. Silnik Javy taki zapis
 * przyjmuje, więc żaden zwykły test tego nie wykryje - dlatego sprawdzamy źródła.
 */
class AndroidRegexTest {
    @Test fun noCharacterClassStartsWithColon() {
        val sources = listOf("main", "gms", "foss").flatMap { File("src/$it").walkTopDown() }.filter { it.extension == "kt" }
        assertTrue("Brak źródeł w ${File("").absolutePath}", sources.size > 100)
        val wrong = sources.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line -> "${file.name}:${i + 1}".takeIf { "[:" in line && !line.trimStart().startsWith("//") } }
        }
        assertEquals("Dwukropek zapisz dalej w klasie, np. [.:] zamiast [:.]", emptyList<String>(), wrong)
    }
}
