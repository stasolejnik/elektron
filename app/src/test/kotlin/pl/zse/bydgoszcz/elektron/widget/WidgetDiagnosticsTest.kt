package pl.zse.bydgoszcz.elektron.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Diagnostyka widżetów w raporcie "Zgłoś problem": alarm, spóźnienie, odświeżenie, co pokazał widżet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetDiagnosticsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before fun clear() { context.getSharedPreferences("widget_diag", Context.MODE_PRIVATE).edit().clear().commit() }

    private fun report() = WidgetDiagnostics.report(context).toMap()

    @Test fun emptyReportSaysNothingHappenedYet() {
        val r = report()
        assertEquals("Plan dnia 0, Następna lekcja 0, Zastępstwa 0, Przejazdy 0", r["Widżety na ekranie"])
        assertEquals("brak", r["Widżety: następny alarm"])
        assertEquals("brak", r["Widżety: ostatni alarm"])
        assertTrue(r.containsKey("Oszczędzanie energii"))
    }

    @Test fun alarmLatenessDailyCountAndWhatTheWidgetShowed() {
        val now = System.currentTimeMillis()
        WidgetDiagnostics.tickPlanned(context, now - 95_000, exact = true)
        WidgetDiagnostics.tickFired(context, nowMs = now)
        WidgetDiagnostics.tickFired(context, nowMs = now + 1_000)
        WidgetDiagnostics.updated(context, failed = "Plan dnia: IllegalStateException")
        WidgetDiagnostics.rendered(context, "Plan dnia", "Dziś, lekcja 3 trwa, Do końca lekcji: 2 h 10 min · do 14:25")
        val r = report()
        assertTrue(r["Widżety: następny alarm"]!!, r["Widżety: następny alarm"]!!.endsWith("(dokładny) - minął"))
        assertTrue(r["Widżety: ostatni alarm"]!!, r["Widżety: ostatni alarm"]!!.contains("spóźnienie 96 s, dziś 2"))
        assertTrue(r["Widżety: ostatni błąd"]!!.startsWith("Plan dnia: IllegalStateException"))
        assertTrue(r["Widżet Plan dnia"]!!.endsWith("Do końca lekcji: 2 h 10 min · do 14:25"))
    }
}
