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

    private fun report(nowMs: Long = System.currentTimeMillis()) = WidgetDiagnostics.report(context, nowMs).toMap()

    @Test fun emptyReportSaysNothingHappenedYet() {
        val r = report()
        assertEquals("Plan dnia 0, Następna lekcja 0, Zastępstwa 0, Przejazdy 0", r["Widżety na ekranie"])
        assertEquals("brak", r["Widżety: następny alarm"])
        assertEquals("brak", r["Widżety: ostatni alarm"])
        assertTrue(r.containsKey("Oszczędzanie energii"))
    }

    @Test fun alarmLatenessDailyCountAndWhatTheWidgetShowed() {
        val now = 1_700_049_600_000L
        WidgetDiagnostics.tickPlanned(context, now - 95_000, exact = true)
        WidgetDiagnostics.tickFired(context, nowMs = now)
        WidgetDiagnostics.tickFired(context, nowMs = now + 1_000)
        WidgetDiagnostics.updated(context, failed = "Plan dnia: IllegalStateException")
        WidgetDiagnostics.rendered(context, "Plan dnia", "Dziś, lekcja 3 trwa, Do końca lekcji: 2 h 10 min · do 14:25")
        val r = report(now + 1_000)
        assertTrue(r["Widżety: następny alarm"]!!, r["Widżety: następny alarm"]!!.endsWith("(dokładny) - minął"))
        assertTrue(r["Widżety: ostatni alarm"]!!, r["Widżety: ostatni alarm"]!!.contains("spóźnienie 96 s, dziś 2"))
        assertTrue(r["Widżety: ostatni błąd"]!!.startsWith("Plan dnia: IllegalStateException"))
        assertTrue(r["Widżet Plan dnia"]!!.endsWith("Do końca lekcji: 2 h 10 min · do 14:25"))
    }

    /** Historia cykli: plan, alarm i rysowanie - brak "alarm" po "plan" znaczy, że alarm nie przyszedł (raport 02.12.2026, B10). */
    @Test fun historyShowsPlannedFiredAndDrawn() {
        val now = 1_700_049_600_000L
        WidgetDiagnostics.tickPlanned(context, now + 60_000, exact = true)
        WidgetDiagnostics.tickFired(context, nowMs = now + 61_000)
        WidgetDiagnostics.drawn(context, 2, nowMs = now + 61_500)
        val r = report(now + 61_500)
        val history = r["Widżety: historia"]!!
        assertTrue(history, history.contains("plan na") && history.contains("alarm") && history.endsWith("narysowano 2"))
        assertEquals("1", r["Widżety: alarmy w ostatniej godzinie"])
    }

    @Test fun clockCorrectionDropsAlarmsFromTheFuture() {
        val now = 1_700_049_600_000L
        WidgetDiagnostics.tickFired(context, nowMs = now + 86_400_000)
        assertEquals("0", report(now)["Widżety: alarmy w ostatniej godzinie"])
        WidgetDiagnostics.tickFired(context, nowMs = now)
        assertEquals("1", report(now)["Widżety: alarmy w ostatniej godzinie"])
    }

    @Test fun expiredAlarmsDoNotCountTowardsTheNextHourOrDay() {
        val now = 1_700_049_600_000L
        WidgetDiagnostics.tickFired(context, nowMs = now)
        assertEquals("1", report(now + 3_599_999)["Widżety: alarmy w ostatniej godzinie"])
        assertEquals("0", report(now + 3_600_000)["Widżety: alarmy w ostatniej godzinie"])
        assertTrue(report(now + 86_400_000)["Widżety: ostatni alarm"]!!.contains("dziś 0"))
    }
}
