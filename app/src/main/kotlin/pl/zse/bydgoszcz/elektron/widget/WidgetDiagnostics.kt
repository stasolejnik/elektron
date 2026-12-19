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
    private const val HISTORY = "history"
    private const val FIRED_HOUR = "fired_hour"
    private const val HISTORY_SIZE = 12

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Zaplanowany alarm odświeżenia ([atMs] - czas systemu), dokładny albo przybliżony. */
    fun tickPlanned(context: Context, atMs: Long, exact: Boolean) = runCatching {
        val p = prefs(context)
        p.edit().putLong(PLANNED, atMs).putBoolean(PLANNED_EXACT, exact)
            .putString(HISTORY, history(p, "plan na ${clock(atMs)}${if (exact) "" else " (przybliżony)"}${power(context)}")).apply()
    }

    /** Alarm przyszedł: zapis chwili i spóźnienia względem planu (w sekundach). */
    fun tickFired(context: Context, nowMs: Long = System.currentTimeMillis()) = runCatching {
        val p = prefs(context)
        val planned = p.getLong(PLANNED, 0L)
        val day = localDay(nowMs)
        val count = if (p.getLong(FIRED_DAY, -1L) == day) p.getInt(FIRED_TODAY, 0) + 1 else 1
        val late = if (planned > 0) (nowMs - planned) / 1000 else -1
        // Chwile alarmów z ostatniej godziny: limit alarmów "także w bezczynności" to 72 na godzinę.
        val hour = (p.getString(FIRED_HOUR, "") ?: "").split(',').mapNotNull { it.toLongOrNull() }
            .filter { nowMs - it in 0 until 3_600_000L } + nowMs
        p.edit().putLong(FIRED, nowMs).putLong(FIRED_LATE, late)
            .putLong(FIRED_DAY, day).putInt(FIRED_TODAY, count).putString(FIRED_HOUR, hour.joinToString(","))
            .putString(HISTORY, history(p, "alarm ${clock(nowMs)} (+$late s)${power(context)}", nowMs)).apply()
    }

    /** Alarm narysował widżety od razu, bez sesji Glance ([WidgetUpdater.tick]). */
    fun drawn(context: Context, count: Int, nowMs: Long = System.currentTimeMillis()) = runCatching {
        val p = prefs(context)
        p.edit().putString(HISTORY, history(p, "narysowano $count", nowMs)).apply()
    }

    /** Ostatnie [HISTORY_SIZE] zdarzeń: brak "alarm" po "plan" - alarm nie przyszedł; brak "narysowano" - widżet się nie przerysował. */
    private fun history(p: android.content.SharedPreferences, entry: String, nowMs: Long = System.currentTimeMillis()): String =
        ((p.getString(HISTORY, null)?.split('\n').orEmpty()) + "${clock(nowMs)} $entry").takeLast(HISTORY_SIZE).joinToString("\n")

    /** Stan zasilania w chwili zdarzenia: oszczędzanie energii i Doze odkładają alarmy, a przy wygaszonym ekranie alarm czeka. */
    private fun power(context: Context): String = runCatching {
        val pm = context.getSystemService(PowerManager::class.java) ?: return@runCatching ""
        listOfNotNull("oszczędzanie".takeIf { pm.isPowerSaveMode }, "Doze".takeIf { pm.isDeviceIdleMode },
            "ekran wył.".takeIf { !pm.isInteractive }).joinToString(", ").let { if (it.isEmpty()) "" else " [$it]" }
    }.getOrDefault("")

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

    private fun localDay(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    /** Linie do raportu "Zgłoś problem". */
    fun report(context: Context, nowMs: Long = System.currentTimeMillis()): List<Pair<String, String>> = runCatching {
        val p = prefs(context)
        val manager = AppWidgetManager.getInstance(context)
        val counts = WIDGETS.joinToString(", ") { (label, receiver) ->
            val n = runCatching { manager?.getAppWidgetIds(ComponentName(context, receiver))?.size ?: 0 }.getOrDefault(0)
            "$label $n"
        }
        val planned = p.getLong(PLANNED, 0L)
        val fired = p.getLong(FIRED, 0L)
        val today = if (p.getLong(FIRED_DAY, -1L) == localDay(nowMs)) p.getInt(FIRED_TODAY, 0) else 0
        buildList {
            add("Widżety na ekranie" to counts)
            add("Widżety: następny alarm" to if (planned > 0) format(planned) + (if (p.getBoolean(PLANNED_EXACT, false)) " (dokładny)" else " (przybliżony)") +
                (if (planned < nowMs) " - minął" else "") else "brak")
            add("Widżety: ostatni alarm" to if (fired > 0) format(fired) + " (spóźnienie ${p.getLong(FIRED_LATE, -1)} s, dziś $today)" else "brak")
            add("Widżety: ostatnie odświeżenie" to p.getLong(UPDATED, 0L).let { if (it > 0) format(it) else "brak" })
            p.getString(FAILURE, null)?.let { add("Widżety: ostatni błąd" to it) }
            WIDGETS.forEach { (label, _) -> p.getString("render_$label", null)?.let { add("Widżet $label" to it) } }
            val lastHour = (p.getString(FIRED_HOUR, "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.count { nowMs - it in 0 until 3_600_000L }
            add("Widżety: alarmy w ostatniej godzinie" to lastHour.toString())
            p.getString(HISTORY, null)?.let { add("Widżety: historia" to it.replace("\n", " | ")) }
        } + systemLimits(context) + exitReasons(context)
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
                        else -> when {
                            Build.VERSION.SDK_INT >= 30 && b == UsageStatsManager.STANDBY_BUCKET_RESTRICTED -> "ograniczona"
                            b == STANDBY_BUCKET_EXEMPTED -> "bez ograniczeń"
                            else -> "inna ($b)"
                        }
                    }
                } ?: "nieznana"))
                val restricted = context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true
                add("Ograniczenie pracy w tle" to if (restricted) "tak" else "nie")
            }
            val saver = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
            add("Oszczędzanie energii" to if (saver) "włączone" else "wyłączone")
        }
    }.getOrDefault(emptyList())

    /** Ostatnie zakończenia procesu aplikacji (Android 11+): zatrzymanie przez użytkownika albo nakładkę producenta kasuje alarmy. */
    private fun exitReasons(context: Context): List<Pair<String, String>> = runCatching {
        if (Build.VERSION.SDK_INT < 30) return@runCatching emptyList()
        val am = context.getSystemService(ActivityManager::class.java) ?: return@runCatching emptyList()
        val exits = am.getHistoricalProcessExitReasons(context.packageName, 0, 3)
        if (exits.isEmpty()) emptyList()
        else listOf("Zakończenia procesu" to exits.joinToString(" | ") { exit ->
            format(exit.timestamp) + " " + (EXIT_REASONS[exit.reason] ?: "inne (${exit.reason})") +
                (exit.description?.take(40)?.let { " ($it)" } ?: "")
        })
    }.getOrDefault(emptyList())

    /** Grupa czuwania "wyłączona z ograniczeń" (stała systemowa ukryta w SDK). */
    private const val STANDBY_BUCKET_EXEMPTED = 5

    /** Przyczyny zakończenia procesu (ApplicationExitInfo.REASON_*). */
    private val EXIT_REASONS = mapOf(
        1 to "zamknięcie przez aplikację", 2 to "sygnał systemu", 3 to "mało pamięci", 4 to "błąd aplikacji",
        5 to "błąd natywny", 6 to "aplikacja nie odpowiadała", 7 to "błąd uruchomienia", 8 to "zmiana uprawnień",
        9 to "nadmierne zużycie zasobów", 10 to "zatrzymana przez użytkownika", 11 to "użytkownik wylogowany",
        12 to "zależność zakończona", 13 to "inne (system)", 14 to "zamrożona", 15 to "zmiana stanu pakietu",
        16 to "aktualizacja aplikacji"
    )

    private val TIME = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss")
    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss")
    private fun clock(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(CLOCK)
    private fun format(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(TIME)

    /** Nazwy widżetów w raporcie i ich odbiorniki. */
    private val WIDGETS = listOf(
        "Plan dnia" to DayPlanWidgetReceiver::class.java,
        "Następna lekcja" to NextLessonWidgetReceiver::class.java,
        "Zastępstwa" to SubstitutionsWidgetReceiver::class.java,
        "Przejazdy" to TransitWidgetReceiver::class.java
    )
}
