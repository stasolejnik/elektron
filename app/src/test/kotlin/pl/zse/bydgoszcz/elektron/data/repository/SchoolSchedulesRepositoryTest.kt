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
}
