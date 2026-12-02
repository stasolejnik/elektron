package pl.zse.bydgoszcz.elektron.work

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import pl.zse.bydgoszcz.elektron.widget.WidgetUpdater
import javax.inject.Singleton

/**
 * "Usuń wszystkie dane" w Ustawieniach - stan jak po instalacji. Najpierw porządki, które system sam by zostawił
 * (token pushy, zaplanowane zadania, powiadomienia na ekranie), potem systemowe wyczyszczenie danych aplikacji
 * ([ActivityManager.clearApplicationUserData]): baza, ustawienia, notatki, pamięć podręczna, pliki - wszystko.
 * System zamyka wtedy aplikację; po ponownym otwarciu zaczyna się od wyboru klasy.
 */
@Singleton
class AppDataReset @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pushTopics: PushTopics,
    private val syncScheduler: SyncScheduler,
    private val noteReminders: NoteReminderScheduler,
    private val widgetUpdater: WidgetUpdater
) {
    /** false - system odmówił (dane zostały); przy powodzeniu proces aplikacji kończy się w trakcie. */
    suspend fun eraseEverything(): Boolean = withContext(Dispatchers.IO) {
        runCatching { withTimeoutOrNull(PUSH_TIMEOUT_MS) { pushTopics.forget() } }
            .onFailure { Log.w(TAG, "Token push", it) }
        runCatching { WorkManager.getInstance(context).cancelAllWork().result.get() }
            .onFailure { Log.w(TAG, "Zadania w tle", it) }
        runCatching { NotificationManagerCompat.from(context).cancelAll() }
        val cleared = context.getSystemService(ActivityManager::class.java)?.clearApplicationUserData() == true
        if (!cleared) restore()
        cleared
    }

    /**
     * System odmówił (np. ograniczenia administratora urządzenia), a token pushy i zadania w tle są już skasowane:
     * bez tego do ponownego uruchomienia aplikacji nie było synchronizacji w tle ani pushy.
     */
    private suspend fun restore() {
        Log.w(TAG, "System nie wyczyścił danych - przywracam pracę w tle")
        runCatching { syncScheduler.ensurePeriodic() }.onFailure { Log.w(TAG, "Synchronizacja w tle", it) }
        runCatching { pushTopics.start() }.onFailure { Log.w(TAG, "Pushe", it) }
        runCatchingCancellable { noteReminders.reschedule(force = true) }.onFailure { Log.w(TAG, "Przypomnienia notatek", it) }
        runCatchingCancellable { widgetUpdater.updateNow() }.onFailure { Log.w(TAG, "Widżety", it) }
    }

    private companion object {
        const val TAG = "AppDataReset"
        const val PUSH_TIMEOUT_MS = 4_000L
    }
}
