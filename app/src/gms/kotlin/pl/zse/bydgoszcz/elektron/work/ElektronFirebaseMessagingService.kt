package pl.zse.bydgoszcz.elektron.work

import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.AnnouncementSource
import pl.zse.bydgoszcz.elektron.domain.repository.AnnouncementsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.NotificationsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionNotice
import pl.zse.bydgoszcz.elektron.domain.model.SyncOutcome
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.domain.repository.observeClassShort
import pl.zse.bydgoszcz.elektron.domain.sync.SyncCoordinator
import pl.zse.bydgoszcz.elektron.domain.sync.SyncRequest
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Funkcja #7: odbiornik pushy z zewnętrznego "watchera" (GitHub Actions + FCM Topics —
 * patrz DEWELOPER.md, sekcja „Powiadomienia push”). Appka NIE ma własnego backendu — to jedyny element sieciowy,
 * który przychodzi z zewnątrz zamiast być przez appkę pobierany.
 *
 * Watcher publikuje na temat "elektron-subs-zse-bydgoszcz" / "elektron-anns-zse-bydgoszcz"
 * z pełnymi danymi w payloadzie (data message, nie "notification") — appka sama decyduje,
 * czy to jej dotyczy (klasa) i czy w ogóle pokazać powiadomienie (przełączniki w
 * Ustawieniach), tak samo jak przy zwykłym SyncWorker.
 *
 * Idempotentność: sprawdzamy "seen" set (pod tą samą blokadą co SyncWorker — patrz
 * NotificationsRepository.withNotifyLock) zanim pokażemy powiadomienie — jeśli periodyczny
 * SyncWorker (15 min) już wykrył to samo zastępstwo niezależnie, push go nie zduplikuje.
 */
@AndroidEntryPoint
class ElektronFirebaseMessagingService : FirebaseMessagingService() {

    @Inject lateinit var coordinator: SyncCoordinator
    @Inject lateinit var syncScheduler: SyncScheduler
    @Inject lateinit var timetableRepo: TimetableRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var announcementsRepo: AnnouncementsRepository
    @Inject lateinit var notificationsRepo: NotificationsRepository
    @Inject lateinit var sink: NotificationSink
    @Inject lateinit var pushTopics: PushTopics

    /**
     * Nowy token (np. po przywróceniu kopii zapasowej albo odświeżeniu przez Google): subskrypcje tematów są
     * przypisane do tokenu. Dawniej odnawiane dopiero przy następnym starcie aplikacji, a proces potrafi żyć
     * tygodniami - do tego czasu telefon nie dostawał pushy.
     */
    override fun onNewToken(token: String) {
        pushTopics.start()
    }

    // Odbiornik działa na wątku biblioteki FCM. Sprawdzenie zastępstw ma limit 8 s;
    // przy braku połączenia lub przekroczeniu limitu WorkManager kontynuuje później.
    // Payload zastępstwa nigdy nie nadpisuje nowszego odczytu strony szkoły.
    override fun onMessageReceived(message: RemoteMessage) = runBlocking(Dispatchers.IO) {
        val data = message.data
        val type = data["type"] ?: return@runBlocking
        try {
            when (type) {
                "substitution" -> handleSubstitution(data)
                "announcement" -> handleAnnouncement(data)
                "notice" -> handleNotice(data)
                else -> Log.w(TAG, "Nieznany typ push: $type")
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Błąd przetwarzania push", e)
        }
    }

    private suspend fun handleSubstitution(data: Map<String, String>) {
        // Wpis bez klasy (watcher od 1.0.5): "unassigned" = "1", klasa pusta albo pominięta.
        val unassigned = data["unassigned"] == "1"
        if (data["id"].isNullOrBlank() || (data["classShortName"].isNullOrBlank() && !unassigned)) return
        val date = runCatching { LocalDate.parse(data["date"]) }.getOrNull() ?: return
        if ((data["lessonNumber"]?.toIntOrNull() ?: return) !in 0..12) return
        if (date < LocalDate.now(AppClock.schoolZone).minusDays(1)) return
        val selected = settings.selectedClassId.first() ?: return
        val short = timetableRepo.observeClassShort(selected, settings).first() ?: return
        if (unassigned) {
            // Zajęcia łączone bez klasy na stronie: sprawdzenie przypisze je z planu (może to być Twoja klasa)
            // albo zapisze w części "Bez przypisanej klasy". Bez żadnych powiadomień o zastępstwach - nic do roboty.
            if (!settings.notificationsSubstitutions.first() && !settings.notifyUnassigned.first()) return
        } else if (!data.getValue("classShortName").equals(short, ignoreCase = true)) return
        if (!SubstitutionNotice.shouldSync(data, notificationsRepo.getSeenSubstitutionIds())) return
        // FCM może dostarczyć stary wpis już usunięty ze strony. Payload jest sygnałem do
        // sprawdzenia, a nie źródłem prawdy; zapis, powiadomienia i alarmy wykonuje koordynator.
        val outcome = withTimeoutOrNull(8_000) {
            coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS), pushSignal = true)
        }
        // Niepełna strona (kilka nieczytelnych wierszy) jest już zapisana - bez ponownego pobierania.
        if (outcome == null || outcome.shouldRetry) syncScheduler.syncSubstitutionsNow()
    }

    /**
     * Nowa albo zmieniona informacja szkoły na stronie zastępstw: sygnał do pobrania strony - powiadomienie
     * (gdy włączone) wysyła koordynator po porównaniu z zapisaną treścią, jak przy zwykłej synchronizacji.
     */
    private suspend fun handleNotice(data: Map<String, String>) {
        val date = runCatching { LocalDate.parse(data["date"]) }.getOrNull() ?: return
        if (date < LocalDate.now(AppClock.schoolZone)) return
        if (settings.selectedClassId.first() == null) return
        val outcome = withTimeoutOrNull(8_000) {
            coordinator.sync(SyncRequest.of(SyncOutcome.SUBSTITUTIONS), pushSignal = true)
        }
        if (outcome == null || outcome.shouldRetry) syncScheduler.syncSubstitutionsNow()
    }

    private suspend fun handleAnnouncement(data: Map<String, String>) {
        val id = data["id"] ?: return
        val title = data["title"] ?: return
        // Ogłoszenie tylko ze strony szkoły (jak w RSS) - inny adres z pusha jest pomijany.
        val url = data["url"]?.takeIf(SafeUrls::isSchoolUrl) ?: return
        val publishedAt = runCatching { Instant.parse(data["publishedAt"]) }.getOrDefault(Instant.now())
        val source = runCatching { AnnouncementSource.valueOf(data["source"] ?: "") }.getOrDefault(AnnouncementSource.RSS_NEWS)
        val ann = Announcement(
            id = id, title = title, url = url, publishedAt = publishedAt,
            excerpt = data["excerpt"], coverImageUrl = SafeUrls.schoolImage(data["coverImageUrl"]),
            fullHtml = null, source = source
        )
        announcementsRepo.upsertOne(ann)

        if (!settings.notificationsAnnouncements.first()) return

        notificationsRepo.withNotifyLock {
            val seen = notificationsRepo.getSeenAnnouncementIds()
            if (id in seen) return@withNotifyLock
            sink.postAnnouncement(ann)
            notificationsRepo.setSeenAnnouncementIds(seen + id)
        }
    }

    companion object { private const val TAG = "ElektronFcmService" }
}
