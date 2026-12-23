package pl.zse.bydgoszcz.elektron.crash

import androidx.core.app.NotificationManagerCompat
import android.os.PowerManager
import android.net.NetworkCapabilities
import android.net.ConnectivityManager
import android.content.Context
import android.app.AlarmManager
import android.os.Build
import android.os.Process
import pl.zse.bydgoszcz.elektron.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import pl.zse.bydgoszcz.elektron.work.LiveLessonScheduler

/** Dane techniczne do raportów: logi własnego procesu i nagłówek z wersją/telefonem. */
object Diagnostics {

    /**
     * Ostatnie [maxLines] linii logcata WŁASNEGO procesu (Android pozwala aplikacji czytać
     * własne logi bez uprawnień). Widać tam np. błędy HTTP i ostrzeżenia parserów tuż przed
     * problemem. Najwyżej [timeoutMs] - raport nie może zawiesić aplikacji (ani obsługi awarii).
     */
    fun appLogs(maxLines: Int = 150, timeoutMs: Long = 1_500): String? = runCatching {
        // Szerszy zakres z logcata, potem filtr bez szumu systemowego (CrashReport.filterLogs).
        val proc = ProcessBuilder(
            "logcat", "-d", "-v", "time", "-t", "1500", "--pid=${Process.myPid()}"
        ).redirectErrorStream(true).start()
        val reader = java.util.concurrent.FutureTask {
            proc.inputStream.bufferedReader().useLines { CrashReport.filterLogs(it, APP_TAGS, maxLines) }
        }
        try {
            Thread(reader, "RaportLogcat").start()
            reader.get(timeoutMs, TimeUnit.MILLISECONDS).takeIf { it.isNotBlank() }
        } finally {
            reader.cancel(true)
            proc.destroy()
        }
    }.getOrNull()

    /** Tagi logów aplikacji (stałe TAG w klasach). */
    private val APP_TAGS = setOf(
        "AnnouncementMapper", "AnnouncementsRepositoryImpl", "ApkUpdateInstaller", "ClassSelection",
        "ElektronFcmService", "FcmTopicManager", "LessonReminders", "LocalNotificationSink", "ElektronActivity", "SubstitutionsWidget", "NextLessonWidget", "DayPlanWidget",
        "NextLessonTile", "OptivumListaParser", "OptivumTimetableParser", "RssParser", "SafeUrls",
        "SettingsViewModel", "SetupViewModel", "SubstitutionMapper", "SubstitutionsRepositoryImpl",
        "SyncCoordinator", "SyncWorker", "LiveLesson", "LessonClock", "TimetableRepositoryImpl", "WidgetUpdater", "ZastepstwaParser",
        "ZseRssAnnouncementsSource", "ZseSubstitutionsSource", "ZseTimetableSource",
        "AppIcons", "AppShortcuts", "ElektronApp", "LessonNotes", "LessonReminder", "NoteReminders",
        "SettingsRepository", "SystemEvents", "TimetableMapper", "WidgetData", "WidgetSession",
        "SchoolPlans", "SchoolSchedules", "Glass"
        // Bez logów Odjazdów (Transit*): zawierają przystanki, a cel podróży bywa adresem domowym.
    )

    /**
     * Stan telefonu ważny przy zgłoszeniach "nie przyszło powiadomienie" / "nie odświeża się":
     * powiadomienia, oszczędzanie baterii, dokładne alarmy, połączenie z internetem.
     */
    fun deviceState(context: Context): List<Pair<String, String>> = runCatching<List<Pair<String, String>>> {
        val yes: (Boolean) -> String = { b -> if (b) "tak" else "nie" }
        val power: PowerManager? = context.getSystemService(PowerManager::class.java)
        val alarms: AlarmManager? = context.getSystemService(AlarmManager::class.java)
        val cm: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)
        val caps: NetworkCapabilities? = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val kind: String = when {
            caps == null -> "brak"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "komórkowa"
            else -> "inna"
        }
        val validated: String = when {
            caps == null -> ""
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> ", internet działa"
            else -> ", bez potwierdzonego internetu"
        }
        val network: String = kind + validated
        listOf<Pair<String, String>>(
            "Powiadomienia włączone" to yes(NotificationManagerCompat.from(context).areNotificationsEnabled()),
            "Bez oszczędzania baterii" to yes(power?.isIgnoringBatteryOptimizations(context.packageName) == true),
            "Dokładne alarmy" to (if (Build.VERSION.SDK_INT >= 31) yes(alarms?.canScheduleExactAlarms() == true) else "tak"),
            "Sieć" to network
        ) + liveUpdates(context) + pl.zse.bydgoszcz.elektron.widget.WidgetDiagnostics.report(context)
    }.getOrDefault(emptyList<Pair<String, String>>())

    /** Android 16+: odliczanie powiadomienia na żywo na pasku stanu (Live Updates) - zgoda i stan teraz. */
    private fun liveUpdates(context: Context): List<Pair<String, String>> {
        val allowed = LiveLessonScheduler.canPostPromoted(context)
            ?: return listOf("Live Updates" to "Android starszy niż 16")
        val promoted = LiveLessonScheduler.isPromoted(context)
        return listOf("Live Updates" to (if (allowed) "tak" else "wyłączone w systemie") + when (promoted) {
            null -> ", powiadomienie na żywo nie jest teraz pokazane"
            true -> ", powiadomienie na żywo promowane"
            false -> ", powiadomienie na żywo niepromowane"
        })
    }

    fun now(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())

    /** Raport bez awarii ("Zgłoś problem"): nagłówek, [details], stan telefonu i logi. */
    fun feedbackReport(context: Context, details: List<Pair<String, String>>): String = CrashReport.format(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        flavor = BuildConfig.FLAVOR,
        androidVersion = Build.VERSION.RELEASE ?: "?",
        sdkInt = Build.VERSION.SDK_INT,
        device = "${Build.MANUFACTURER} ${Build.MODEL}",
        time = now(),
        stackTrace = "",
        details = details + deviceState(context),
        logs = appLogs()
    )
}
