package pl.zse.bydgoszcz.elektron.widget

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.repository.TransitJourneyRepository
import pl.zse.bydgoszcz.elektron.data.repository.TransitPreferencesRepository
import pl.zse.bydgoszcz.elektron.data.repository.TransitSchoolDay
import pl.zse.bydgoszcz.elektron.data.repository.TransitStopCatalog
import pl.zse.bydgoszcz.elektron.domain.model.TransitDestination
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings

/**
 * Android 15 odrzuca połączenia zaczęte poza działającym zleceniem, usługą albo ekranem: widżet Przejazdy sam tylko
 * decyduje, czy pytać planer, a zapytanie wykonuje WorkManager.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransitWidgetWorkTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val requests = AtomicInteger()

    private fun works(name: String): List<WorkInfo> = WorkManager.getInstance(app).getWorkInfosForUniqueWork(name).get()

    @Test fun widgetTapSchedulesOneJobInsteadOfAskingThePlannerItself() = runBlocking {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        val directory = File(app.cacheDir, "widget-${System.nanoTime()}").apply { mkdirs() }
        val job = Job()
        try {
            val prefs = TransitPreferencesRepository(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job),
                produceFile = { File(directory, "s.preferences_pb") }))
            val client = OkHttpClient.Builder().addInterceptor { requests.incrementAndGet(); throw IOException("offline") }.build()
            val timetable = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(TimetableRepository::class.java)) { _, method, _ -> error(method.name) } as TimetableRepository
            val refresher = TransitWidgetRefresher(app, prefs, TransitJourneyRepository(client, TransitStopCatalog(app, client)),
                TransitSchoolDay(FakeSettings(classId = null), timetable), WidgetUpdater(app))

            // Bez widżetu albo celu nie ma o co pytać.
            refresher.hasWidget = { false }
            refresher.refreshInBackground(force = true)
            delay(300)
            assertTrue(works(TransitWidgetWorker.WORK_FORCED).isEmpty())

            prefs.select(TransitDestination("Rondo Jagiellonów", listOf("26"), 53.1236, 18.007))
            prefs.setEnabled(true)
            refresher.hasWidget = { true }
            repeat(2) { refresher.refreshInBackground(force = true) }
            withTimeout(10_000) { while (works(TransitWidgetWorker.WORK_FORCED).isEmpty()) delay(20) }
            delay(300)
            assertEquals(1, works(TransitWidgetWorker.WORK_FORCED).size)
            assertEquals("Planer tylko ze zlecenia", 0, requests.get())
            assertTrue("sprawdzam… od razu po dotknięciu", refresher.status(null).refreshing)

            // Samo z siebie bez lekcji dzisiaj - nic.
            refresher.refreshInBackground(force = false)
            delay(300)
            assertTrue(works(TransitWidgetWorker.WORK_AUTO).isEmpty())

            // Zlecenie: nieudane sprawdzenie kończy "sprawdzam…" i zostawia informację.
            assertFalse(refresher.refresh(force = true))
            assertTrue(requests.get() > 0)
            assertFalse(refresher.status(null).refreshing)
            assertTrue(refresher.status(null).failed)
        } finally {
            job.cancelAndJoin()
            directory.deleteRecursively()
        }
    }

    @Test fun onlyTheAutomaticRefreshWaitsForTheNetwork() {
        val auto = TransitWidgetWorker.request(force = false).workSpec
        assertEquals(NetworkType.CONNECTED, auto.constraints.requiredNetworkType)
        assertFalse(auto.expedited)
        val tapped = TransitWidgetWorker.request(force = true).workSpec
        assertEquals(NetworkType.NOT_REQUIRED, tapped.constraints.requiredNetworkType)
        assertTrue(tapped.expedited)
    }

    @Test @Config(sdk = [30]) fun olderAndroidGetsAnOrdinaryJob() {
        assertFalse(TransitWidgetWorker.request(force = true).workSpec.expedited)
    }
}
