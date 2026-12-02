package pl.zse.bydgoszcz.elektron.widget

import android.app.ActivityManager
import android.app.usage.UsageStatsManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PowerManager
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Diagnostyka widżetów do raportu "Zgłoś problem": kiedy zaplanowano i kiedy przyszedł alarm odświeżenia,
 * kiedy widżet ostatnio wczytał dane i co pokazał, ile widżetów jest na ekranie i jak system traktuje aplikację
 * w tle. Bez tego zgłoszenie "czas na widżecie się nie zmienia" nie mówiło, czy alarm nie przyszedł, czy widżet
 * nie przerysował się mimo alarmu. Zapis w SharedPreferences (kilka liczb i krótki napis), bez danych osobowych.
 */
object WidgetDiagnostics {
    private const val PREFS = "widget_diag"
    private const val PLANNED = "tick_planned"
    private const val PLANNED_EXACT = "tick_exact"
    private const val FIRED = "tick_fired"
    private const val FIRED_LATE = "tick_late_s"
    private const val FIRED_TODAY = "tick_count"
    private const val FIRED_DAY = "tick_day"
    private const val UPDATED = "updated"
    private const val FAILURE = "failure"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Zaplanowany alarm odświeżenia ([atMs] - czas systemu), dokładny albo przybliżony. */
    fun tickPlanned(context: Context, atMs: Long, exact: Boolean) = runCatching {
        prefs(context).edit().putLong(PLANNED, atMs).putBoolean(PLANNED_EXACT, exact).apply()
    }

    /** Alarm przyszedł: zapis chwili i spóźnienia względem planu (w sekundach). */
    fun tickFired(context: Context, nowMs: Long = System.currentTimeMillis()) = runCatching {
        val p = prefs(context)
        val planned = p.getLong(PLANNED, 0L)
        val day = (nowMs + ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(nowMs)).totalSeconds * 1000L) / 86_400_000L
        val count = if (p.getLong(FIRED_DAY, -1L) == day) p.getInt(FIRED_TODAY, 0) + 1 else 1
        p.edit().putLong(FIRED, nowMs).putLong(FIRED_LATE, if (planned > 0) (nowMs - planned) / 1000 else -1)
            .putLong(FIRED_DAY, day).putInt(FIRED_TODAY, count).apply()
    }

    /** Odświeżenie wszystkich widżetów zlecone ([updateNow]); [failed] - nazwa widżetu, który się nie odświeżył. */
    fun updated(context: Context, failed: String? = null, nowMs: Long = System.currentTimeMillis()) = runCatching {
        prefs(context).edit().putLong(UPDATED, nowMs).apply {
            if (failed != null) putString(FAILURE, "$failed ${format(nowMs)}")
        }.apply()
    }

    /** Widżet wczytał dane: [widget] - nazwa, [summary] - co pokazuje (np. "lekcja 3, Do końca lekcji: 2 h 10 min"). */
    fun rendered(context: Context, widget: String, summary: String, nowMs: Long = System.currentTimeMillis()) = runCatching {
        prefs(context).edit().putString("render_$widget", "${format(nowMs)} · ${summary.take(80)}").apply()
    }

    /** Linie do raportu "Zgłoś problem". */
    fun report(context: Context): List<Pair<String, String>> = runCatching {
        val p = prefs(context)
        val manager = AppWidgetManager.getInstance(context)
        val counts = WIDGETS.joinToString(", ") { (label, receiver) ->
            val n = runCatching { manager?.getAppWidgetIds(ComponentName(context, receiver))?.size ?: 0 }.getOrDefault(0)
            "$label $n"
        }
        val planned = p.getLong(PLANNED, 0L)
        val fired = p.getLong(FIRED, 0L)
        buildList {
            add("Widżety na ekranie" to counts)
            add("Widżety: następny alarm" to if (planned > 0) format(planned) + (if (p.getBoolean(PLANNED_EXACT, false)) " (dokładny)" else " (przybliżony)") +
                (if (planned < System.currentTimeMillis()) " - minął" else "") else "brak")
            add("Widżety: ostatni alarm" to if (fired > 0) format(fired) + " (spóźnienie ${p.getLong(FIRED_LATE, -1)} s, dziś ${p.getInt(FIRED_TODAY, 0)})" else "brak")
            add("Widżety: ostatnie odświeżenie" to p.getLong(UPDATED, 0L).let { if (it > 0) format(it) else "brak" })
            p.getString(FAILURE, null)?.let { add("Widżety: ostatni błąd" to it) }
            WIDGETS.forEach { (label, _) -> p.getString("render_$label", null)?.let { add("Widżet $label" to it) } }
        } + systemLimits(context)
    }.getOrDefault(emptyList())

    /** Jak system ogranicza aplikację w tle: grupa czuwania, ograniczenie w tle, oszczędzanie energii. */
    private fun systemLimits(context: Context): List<Pair<String, String>> = runCatching {
        buildList {
            if (Build.VERSION.SDK_INT >= 28) {
                val bucket = context.getSystemService(UsageStatsManager::class.java)?.appStandbyBucket
                add("Grupa czuwania aplikacji" to (bucket?.let { b ->
                    when (b) {
                        UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "aktywna"
                        UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "używana"
                        UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "częsta"
                        UsageStatsManager.STANDBY_BUCKET_RARE -> "rzadka"
                        else -> if (Build.VERSION.SDK_INT >= 30 && b == UsageStatsManager.STANDBY_BUCKET_RESTRICTED) "ograniczona"
                            else "inna ($b)"
                    }
                } ?: "nieznana"))
                val restricted = context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true
                add("Ograniczenie pracy w tle" to if (restricted) "tak" else "nie")
            }
            val saver = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
            add("Oszczędzanie energii" to if (saver) "włączone" else "wyłączone")
        }
    }.getOrDefault(emptyList())

    private val TIME = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss")
    private fun format(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(TIME)

    /** Nazwy widżetów w raporcie i ich odbiorniki. */
    private val WIDGETS = listOf(
        "Plan dnia" to DayPlanWidgetReceiver::class.java,
        "Następna lekcja" to NextLessonWidgetReceiver::class.java,
        "Zastępstwa" to SubstitutionsWidgetReceiver::class.java,
        "Przejazdy" to TransitWidgetReceiver::class.java
    )
}
