package pl.zse.bydgoszcz.elektron.presentation.transit

import android.app.Application
import android.content.ContextWrapper
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.data.repository.BusearchProtoEncoder
import pl.zse.bydgoszcz.elektron.data.repository.TransitJourneyRepository
import pl.zse.bydgoszcz.elektron.data.repository.TransitPreferencesRepository
import pl.zse.bydgoszcz.elektron.data.repository.TransitStopCatalog
import pl.zse.bydgoszcz.elektron.domain.model.TransitDestination
import pl.zse.bydgoszcz.elektron.domain.model.TransitDirection
import pl.zse.bydgoszcz.elektron.presentation.dashboard.DashboardDeparture
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Nieudane wyszukiwanie bez żadnego kursu na ekranie: przycisk, który szuka od nowa. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class TransitRetryTest {
    private val down = AtomicBoolean(true)
    private val requests = AtomicInteger()

    @Test fun failedSearchCanBeRepeatedWithTheButton() = withoutNetwork { model ->
        ComposeHost { MaterialTheme { TransitScreen(model) } }.use { host ->
            host.until("błąd wyszukiwania") { model.journeyError.value != null && !model.journeyLoading.value }
            host.frames()
            val button = host.node("Spróbuj ponownie")
            assertNotNull("${host.texts()}", host.find(model.journeyError.value!!))
            val before = requests.get()
            down.set(false)
            host.touch(button.boundsInRoot.center)
            host.until("ponowne wyszukiwanie") { model.journeyError.value == null && !model.journeyLoading.value && requests.get() > before }
            host.frames()
            assertNull("${host.texts()}", host.find("Spróbuj ponownie"))
            assertEquals(0, model.journeys.value!!.journeys.size)
        }
    }

    /** Karta obiecuje "Dotknij tutaj, aby ponowić". Dawniej zakładka otwierała się z tym samym błędem i przez minutę nie pytała. */
    @Test fun failedCardOnTheHomeScreenSearchesAgainWhenTapped() = withoutNetwork { model ->
        var opened by mutableStateOf(false)
        ComposeHost {
            MaterialTheme { if (opened) TransitScreen(model) else DashboardDeparture(model, TransitDirection.FROM_SCHOOL) { opened = true } }
        }.use { host ->
            host.until("błąd na karcie") { model.journeyError.value != null && !model.journeyLoading.value }
            host.frames()
            val card = host.node("Nie udało się sprawdzić połączeń. Dotknij tutaj, aby ponowić.")
            val before = requests.get()
            down.set(false)
            host.touch(card.boundsInRoot.center)
            host.until("wyszukiwanie po dotknięciu karty") { opened && model.journeyError.value == null && !model.journeyLoading.value && requests.get() > before }
            host.frames()
            assertNull("${host.texts()}", host.find("Spróbuj ponownie"))
        }
    }

    /** Zapisany cel, serwer przejazdów nie odpowiada, dopóki [down]. */
    private fun withoutNetwork(test: (TransitViewModel) -> Unit) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val directory = File(app.cacheDir, "transit-retry-${System.nanoTime()}").apply { mkdirs() }
        val files = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = files, produceFile = { File(directory, "settings.preferences_pb") }))
        val client = OkHttpClient.Builder().addInterceptor(BusearchProtoEncoder.FromJson).addInterceptor { chain ->
            requests.incrementAndGet()
            if (down.get()) throw IOException()
            val json = if (chain.request().url.encodedPath.endsWith("/stops")) """{"stops":[{"id":24,"name":"A","lat":53.12340,"lon":18.02664}]}"""
                else if (chain.request().url.host == "routing.openstreetmap.de") """{"code":"Ok","durations":[[120]],"distances":[[100]]}"""
                else """{"journeys":[]}"""
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(json.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val cache = object : ContextWrapper(app) { override fun getCacheDir() = directory }
        val catalog = TransitStopCatalog(cache, client)
        val saved = files.launch { prefs.select(TransitDestination("Cel", listOf("99"), 53.1236, 18.007)); prefs.setEnabled(true); prefs.setShowOnDashboard(true) }
        val end = System.nanoTime() + 10_000_000_000
        while (!saved.isCompleted && System.nanoTime() < end) Thread.sleep(5)
        val model = TransitViewModel(prefs, catalog, TransitJourneyRepository(client, catalog))
        val store = ViewModelStore().apply { put("transit", model) }
        try {
            test(model)
        } finally {
            val jobs = listOf(model.viewModelScope.coroutineContext[Job]!!, files.coroutineContext[Job]!!)
            store.clear(); files.cancel()
            val stop = System.nanoTime() + 10_000_000_000
            while (jobs.any { !it.isCompleted } && System.nanoTime() < stop) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            directory.deleteRecursively()
        }
    }
}
