package pl.zse.bydgoszcz.elektron.data.repository

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.remote.sources.zse.ZseRssAnnouncementsSource

/** "Pokaż więcej" w Ogłoszeniach na stronie bez listy wpisów (prace serwisowe z kodem 200, zmieniony układ). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnnouncementsArchivePageTest {

    private lateinit var db: AppDatabase
    private var page = ""

    /** Prawdziwe źródło i parser, a zamiast sieci [page] z kodem 200. */
    private val source = ZseRssAnnouncementsSource(OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .header("Content-Type", "text/html; charset=utf-8").body(page.toResponseBody()).build()
    }.build())

    @Before fun setUp() { db = inMemoryDb() }
    @After fun tearDown() = db.close()

    private fun loadOlder(html: String) = runBlocking {
        page = html
        AnnouncementsRepositoryImpl(source, db.announcementDao(), db).loadOlder()
    }

    /**
     * Pierwsza strona archiwum nie może być pusta, więc brak listy to nie "Koniec archiwum ogłoszeń.".
     * Oczekiwany błąd z możliwością ponowienia, jak przy kodzie 503 i przy kanale RSS bez <rss><channel>.
     */
    @Test fun pageWithoutTheListIsNotTheEndOfTheArchive() {
        val result = loadOlder("<html><head><title>Przerwa techniczna</title></head><body><h1>Trwają prace serwisowe</h1></body></html>")
        assertFalse("koniec archiwum po stronie z przerwą techniczną", result.getOrNull()?.exhausted == true)
        assertTrue(result.isFailure)
    }

    /** Kontrola: zwykła strona z listą dodaje wpis. */
    @Test fun ordinaryPageStillAddsAnEntry() {
        val url = "https://zse.bydgoszcz.pl/przyklad-w1,10,1.html"
        val result = loadOlder("<div><h3>Przykład</h3><p>Opis</p><a href=\"$url\">Czytaj więcej!</a></div><p>Opublikowano: 2026-10-05 10:00</p>")
        assertEquals(1, result.getOrThrow().added)
    }
}
