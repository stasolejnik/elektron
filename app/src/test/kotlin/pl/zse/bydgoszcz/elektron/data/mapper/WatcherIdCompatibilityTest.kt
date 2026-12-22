package pl.zse.bydgoszcz.elektron.data.mapper

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.data.remote.parser.ZastepstwaParser

/**
 * ID zastępstw z aplikacji muszą być identyczne z ID z watch.py (repozytorium
 * elektron-push-watcher) - inaczej to samo zastępstwo przychodzi dwa razy: z pusha
 * i z synchronizacji. Plik *.watcher.ids wygenerował watch.py (fetch_substitutions)
 * z tej samej zapisanej strony; po zmianie parsera lub formatu ID w którymkolwiek
 * repozytorium wygeneruj go ponownie i porównaj.
 */
class WatcherIdCompatibilityTest {

    @Test
    fun appIdsMatchPushWatcherIds() {
        val doc = javaClass.getResourceAsStream("/zastepstwa/2026-10-01.html")!!
            .use { Jsoup.parse(it, "ISO-8859-2", "https://zastepstwa.zse.bydgoszcz.pl/") }
        val appIds = ZastepstwaParser.parse(doc).mapNotNull(SubstitutionMapper::toEntity).map { it.id }
        val watcherIds = javaClass.getResourceAsStream("/zastepstwa/2026-10-01.watcher.ids")!!
            .use { it.readBytes().toString(Charsets.UTF_8) }.lines().filter { it.isNotBlank() }
        assertEquals(32, watcherIds.size)
        assertEquals(watcherIds, appIds)
    }

    /** Wpisy bez klasy: przedmiot jest częścią skrótu. Te same wartości sprawdza tests/test_ids.py w watcherze. */
    @Test
    fun classlessIdsMatchPushWatcherIds() {
        val ids = listOf("Wychowanie fizyczne", "Religia", "").map { subject ->
            SubstitutionMapper.toEntity(SubstitutionDto("12.01.2027", "Anna Wzorowa", 4, "", null, "Zajęcia Świetlicowe", null, null, subject))!!.id
        }
        assertEquals(listOf("89a808e1", "7dca0cd8", "e44c45f7").map { "20830|Anna Wzorowa|4||0|$it" }, ids)
    }
}
