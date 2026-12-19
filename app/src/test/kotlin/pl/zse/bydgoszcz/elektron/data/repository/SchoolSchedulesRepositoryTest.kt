package pl.zse.bydgoszcz.elektron.data.repository

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.domain.model.SchoolPageChangedException
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.SchoolPlansViewModel
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.net.SocketTimeoutException
import java.io.IOException

/** Plany nauczycieli i sal: zapis na dobę, zmiana układu strony szkoły i plany wielu sal naraz. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SchoolSchedulesRepositoryTest {

    private val realPage = javaClass.getResourceAsStream("/plany/s9.html")!!.use { String(it.readBytes(), Charsets.UTF_8) }
    /** Nowy układ eksportu: sześć kolumn dni. */
    private val changedPage = realPage.replace("<td class=\"l\">", "<td class=\"l\">&nbsp;</td><td class=\"l\">")

    private fun repo(directory: File, page: () -> String, requests: MutableList<String> = mutableListOf()): SchoolSchedulesRepository {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request().url.encodedPath
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(page().toResponseBody("text/html; charset=utf-8".toMediaType())).build()
        }.build()
        return SchoolSchedulesRepository(context, client)
    }

    @Test fun storedPlanIsUsedForADayAndMarkedWhenTheNewPageHasAnUnknownLayout() = runBlocking {
        val directory = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "schedules-${System.nanoTime()}").apply { mkdirs() }
        try {
            var page = realPage
            val requests = mutableListOf<String>()
            val first = repo(directory, { page }, requests).get("s9")
            assertFalse(first.offline)
            assertEquals("108 polski - Gi, Dm", first.schedule.title)
            // Nowa instancja (np. po ponownym uruchomieniu) w ciągu doby - z zapisu, bez pobierania.
            requests.clear()
            assertEquals(first.schedule, repo(directory, { page }, requests).get("s9").schedule)
            assertTrue(requests.isEmpty())
            // Szkoła zmienia eksport: odświeżenie zostawia zapisany plan z przyczyną "zmiana strony", nie "brak internetu".
            page = changedPage
            val refreshed = repo(directory, { page }).get("s9", force = true)
            assertTrue(refreshed.offline && refreshed.pageChanged)
            assertEquals(first.schedule, refreshed.schedule)
        } finally { directory.deleteRecursively() }
    }

    @Test fun unchangedPageComesAs304AndStoredPlansAreReadWithoutNetwork() = runBlocking {
        val directory = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "schedules-${System.nanoTime()}").apply { mkdirs() }
        try {
            val app = ApplicationProvider.getApplicationContext<Context>()
            val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
            val conditional = mutableListOf<String?>()
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val tag = chain.request().header("If-None-Match")
                conditional += tag
                val builder = Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).header("ETag", "\"abc\"")
                if (tag == "\"abc\"") builder.code(304).message("Not Modified").body("".toResponseBody(null)).build()
                else builder.code(200).message("OK").body(realPage.toResponseBody("text/html; charset=utf-8".toMediaType())).build()
            }.build()
            val repository = SchoolSchedulesRepository(context, client)
            val first = repository.get("s9")
            // Odświeżenie (jak przycisk albo plan starszy niż doba): zapytanie warunkowe z zapisanym ETag.
            val later = System.currentTimeMillis() + 5_000
            val second = SchoolSchedulesRepository(context, client).get("s9", force = true, now = later)
            assertEquals(listOf(null, "\"abc\""), conditional)
            assertEquals(first.schedule, second.schedule)
            assertEquals(later, second.fetchedAt)
            assertFalse(second.offline)
            // Zapisane plany w dowolnym wieku, bez zapytań; brak zapisu - pominięty.
            conditional.clear()
            val cached = SchoolSchedulesRepository(context, client).cachedAll(listOf("s9", "s10"))
            assertEquals(setOf("s9"), cached.schedules.keys)
            assertEquals(1, cached.failed)
            assertTrue(conditional.isEmpty())
        } finally { directory.deleteRecursively() }
    }

    @Test fun withoutAStoredPlanTheLayoutChangeIsReportedClearly() = runBlocking {
        val directory = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "schedules-${System.nanoTime()}").apply { mkdirs() }
        try {
            val repository = repo(directory, { changedPage })
            try {
                repository.get("s9"); fail("plan w nieznanym układzie nie może być pokazany")
            } catch (e: SchoolPageChangedException) {
                assertEquals(SchoolPlansViewModel.PAGE_CHANGED, SchoolPlansViewModel.errorMessage(e))
            }
            val batch = repository.getAll(listOf("s9", "s10"))
            assertTrue(batch.schedules.isEmpty())
            assertEquals(2, batch.failed)
            assertTrue(batch.pageChanged)
        } finally { directory.deleteRecursively() }
    }

    /**
     * Sieć, która nie odpowiada: po pierwszych przekroczeniach czasu pozostałe sale bez zapytań (raport 02.12.2026, B3).
     * Dawniej 72 sale x 2 próby po 15 s - ok. 6 min postępu w Wolnych salach.
     */
    @Test fun deadNetworkStopsAfterTheFirstTimeouts() = runBlocking {
        val directory = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "schedules-${System.nanoTime()}").apply { mkdirs() }
        try {
            val app = ApplicationProvider.getApplicationContext<Context>()
            val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
            val calls = AtomicInteger()
            val client = OkHttpClient.Builder().addInterceptor { calls.incrementAndGet(); throw SocketTimeoutException("connect timed out") }.build()
            val batch = SchoolSchedulesRepository(context, client).getAll((1..72).map { "s$it" })
            assertTrue(batch.schedules.isEmpty())
            assertEquals(72, batch.failed)
            assertTrue("zapytań: ${calls.get()}", calls.get() <= 6)
        } finally { directory.deleteRecursively() }
    }

    /** Zerwane ponownie użyte połączenie ("unexpected end of stream") - jedna ponowna próba; przekroczony czas - bez niej. */
    @Test fun onlyABrokenReusedConnectionIsRetried() = runBlocking {
        val directory = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "schedules-${System.nanoTime()}").apply { mkdirs() }
        try {
            var attempts = 0
            val first = repo(directory, { if (attempts++ == 0) throw IOException("unexpected end of stream on https://plan.zse.bydgoszcz.pl/...") else realPage })
            assertEquals("108 polski - Gi, Dm", first.get("s9").schedule.title)
            assertEquals(2, attempts)
            assertTrue(SchoolSchedulesRepository.networkDown(IOException("x", SocketTimeoutException())))
            assertFalse(SchoolSchedulesRepository.brokenReusedConnection(SocketTimeoutException("timeout")))
            assertFalse(SchoolSchedulesRepository.brokenReusedConnection(IOException("Plan s9: HTTP 503")))
        } finally { directory.deleteRecursively() }
    }

    /** Lista planów bez nowego eksportu od ostatniego sprawdzenia: plany sal aktualne bez 72 zapytań; nowy eksport - zwykłe sprawdzenie. */
    @Test fun roomPlansCheckedAfterTheLastExportNeedNoRequests() = runBlocking {
        val directory = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "schedules-${System.nanoTime()}").apply { mkdirs() }
        try {
            val app = ApplicationProvider.getApplicationContext<Context>()
            val context = object : ContextWrapper(app) { override fun getCacheDir() = directory }
            val day = 24 * 60 * 60 * 1000L
            var exported = System.currentTimeMillis() - 3 * day
            val plans = mutableListOf<String>()
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                val builder = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                if (request.url.encodedPath.endsWith("lista.html")) {
                    builder.header("Last-Modified", java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(java.time.Instant.ofEpochMilli(exported).atZone(java.time.ZoneOffset.UTC)))
                        .body("".toResponseBody(null)).build()
                } else {
                    plans += request.url.encodedPath
                    builder.body(realPage.toResponseBody("text/html; charset=utf-8".toMediaType())).build()
                }
            }.build()
            SchoolSchedulesRepository(context, client).get("s9")
            File(directory, "schedules/s9.html").setLastModified(System.currentTimeMillis() - 2 * day)
            plans.clear()
            val repository = SchoolSchedulesRepository(context, client)
            repository.cachedAll(listOf("s9"))
            val export = repository.exportTime()!!
            assertEquals(exported / 1000, export / 1000)
            assertEquals(1, repository.confirmCurrent(listOf("s9"), export))
            repository.getAll(listOf("s9"))
            assertTrue(plans.isEmpty())
            // Eksport nowszy niż ostatnie sprawdzenie planu - bez odnowienia, plan sprawdzany zapytaniem.
            exported = System.currentTimeMillis() - day
            val fresh = SchoolSchedulesRepository(context, client)
            fresh.cachedAll(listOf("s9"))
            assertEquals(0, fresh.confirmCurrent(listOf("s9"), fresh.exportTime()!!))
            fresh.getAll(listOf("s9"))
            assertEquals(1, plans.size)
        } finally { directory.deleteRecursively() }
    }

    @Test fun failedRefreshKeepsInMemoryPlanAfterCacheEviction() = runBlocking {
        val directory = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "schedules-${System.nanoTime()}")
        try {
            var page = realPage
            val repository = repo(directory, { page })
            val plan = repository.get("s9")
            assertTrue(File(directory, "schedules/s9.html").delete())
            page = changedPage
            val result = repository.get("s9", force = true)
            assertTrue(result.offline && result.pageChanged)
            assertEquals(plan.schedule, result.schedule)
            assertTrue(repository.cachedAll(listOf("s9")).pageChanged)
        } finally { directory.deleteRecursively() }
    }

    @Test fun futureTimestampAfterClockCorrectionDoesNotSuppressRefresh() = runBlocking {
        val directory = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "schedules-${System.nanoTime()}")
        try {
            val requests = mutableListOf<String>()
            val repository = repo(directory, { realPage }, requests)
            val first = repository.get("s9")
            repository.get("s9", now = first.fetchedAt - 60_000)
            assertEquals(2, requests.size)
            val progress = mutableListOf<Pair<Int, Int>>()
            repository.getAll(listOf("s9", "s9")) { done, total -> progress.add(done to total) }
            assertEquals(listOf(1 to 1), progress)
        } finally { directory.deleteRecursively() }
    }
}
