package pl.zse.bydgoszcz.elektron.work

import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import pl.zse.bydgoszcz.elektron.ElektronActivity
import pl.zse.bydgoszcz.elektron.R
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import javax.inject.Inject
import javax.inject.Singleton
import pl.zse.bydgoszcz.elektron.domain.model.LessonLinks
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import pl.zse.bydgoszcz.elektron.domain.model.LessonTarget
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyles
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionNotice
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.widget.lessonIntent
import android.app.Notification
import android.net.Uri
import java.time.LocalDate
import java.time.LocalTime

@Singleton
class LocalNotificationSink @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository
) : NotificationSink {

    init { ensureChannels() }

    private fun ensureChannels() {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return

        mgr.createNotificationChannelGroup(
            NotificationChannelGroup(GROUP_ELEKTRON, "eLektron").apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    description = "Powiadomienia z aplikacji eLektron"
                }
            }
        )

        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_SUBSTITUTIONS, "Zastępstwa", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Nowe zastępstwa w Twojej klasie i prośba o ponowny wybór klasy po zmianie listy klas."
                group = GROUP_ELEKTRON
            }
        )
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_ANNOUNCEMENTS, "Ogłoszenia", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Nowe ogłoszenia na stronie szkoły (Ustawienia → Powiadomienia)."
                group = GROUP_ELEKTRON
            }
        )
        mgr.createNotificationChannel(NotificationChannel(CHANNEL_NOTICES, "Informacje szkoły", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Informacje dopisane na stronie zastępstw, np. skrócone lekcje albo apel (Ustawienia → Powiadomienia)."
            group = GROUP_ELEKTRON
        })
        mgr.createNotificationChannel(NotificationChannel(CHANNEL_NOTES, "Notatki do lekcji", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Przypomnienia o Twoich notatkach do przyszłych lekcji."
            group = GROUP_ELEKTRON
        })
        // Powiadomienie na żywo: ciche (bez dźwięku, wibracji i kropki na ikonie), stale widoczne w dni lekcyjne.
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_LIVE, "Na żywo: lekcje", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Co trwa teraz i co dalej - w dni lekcyjne (Ustawienia → Powiadomienia)."
                group = GROUP_ELEKTRON
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        )
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Przypomnienia o lekcjach", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Przypomnienia przed lekcją (Ustawienia → Powiadomienia)."
                group = GROUP_ELEKTRON
            }
        )
    }

    override suspend fun postSubstitution(sub: Substitution, originalSubject: String?, end: LocalTime?) {
        if (!canNotify()) return
        // Treść jak w aplikacji (SubstitutionNotice). Nazwa przedmiotu po personalizacji.
        val styles = runCatchingCancellable { settings.subjectStyles.first() }.getOrDefault(emptyMap())
        val subject = SubjectStyles.displayName(originalSubject, styles)
        val content = SubstitutionNotice.content(settings.teacherAliases.first().substitution(sub), subject)
        postLessonChange(sub, content, end)
    }

    override suspend fun postWithdrawal(sub: Substitution, end: LocalTime?) {
        if (!canNotify()) return
        val day = SubstitutionNotice.dayLabel(sub.date)
        val group = sub.groupNumber?.let { " (grupa $it)" }.orEmpty()
        val text = "Wpis zniknął ze strony szkoły. Sprawdź aktualny plan lekcji."
        postLessonChange(sub, SubstitutionNotice.Content(
            "$day, ${sub.lessonNumber}. lekcja$group: wycofano zastępstwo", text, text
        ), end)
    }

    /** Przy braku dzwonka informacja wygasa o północy czasu szkolnego. */
    private fun timeout(date: LocalDate, end: LocalTime? = null): Long {
        val until = end?.let { date.atTime(it) } ?: date.plusDays(1).atStartOfDay()
        return (until.atZone(AppClock.schoolZone).toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1L)
    }

    private suspend fun postLessonChange(sub: Substitution, content: SubstitutionNotice.Content, end: LocalTime?) {
        // Jeden wpis w panelu na lekcję: poprawione zastępstwo (nowe ID) zastępuje poprzednią wersję.
        val tag = SubstitutionNotice.tag(sub)
        val pi = PendingIntent.getActivity(
            context, tag.hashCode(), deepLinkIntent("substitutions"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showInPlan = PendingIntent.getActivity(
            context, tag.hashCode() xor 0x5A5A, lessonIntent(context,
                LessonTarget(sub.date, sub.lessonNumber)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_DISMISS_TAG, tag)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CHANNEL_SUBSTITUTIONS)
            .setSmallIcon(R.drawable.ic_stat_elektron)
            .setTimeoutAfter(timeout(sub.date, end))
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.expanded))
            .setContentIntent(pi)
            // Zastępstwa bez klasy nie ma w planie - tylko w zakładce Zastępstwa.
            .apply { if (sub.classShortName.isNotBlank()) addAction(0, "Pokaż w planie", showInPlan) }
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setSilent(isQuietNow())
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try { NotificationManagerCompat.from(context).notify(tag, SUBSTITUTION_ID, n) }
        catch (e: SecurityException) { Log.w(TAG, "Brak uprawnień", e) }
    }

    override suspend fun postAnnouncement(ann: Announcement) {
        if (!canNotify()) return
        val body = ann.excerpt ?: ann.title
        // Bezpośrednio do przeglądarki — dawniej przez ElektronActivity, która najpierw
        // uruchamiała appkę, a potem przekierowywała (mignięcie ekranu appki).
        // Tylko bezpieczne adresy http(s); inaczej otwieramy sekcję Ogłoszeń w aplikacji.
        val target = if (SafeUrls.isWebUrl(ann.url)) {
            Intent(Intent.ACTION_VIEW, Uri.parse(ann.url.trim()))
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else deepLinkIntent("announcements")
        val pi = PendingIntent.getActivity(
            context, ann.id.hashCode(), target,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ANNOUNCEMENTS)
            .setSmallIcon(R.drawable.ic_stat_elektron)
            .setContentTitle(ann.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setSilent(isQuietNow())
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        safeNotify(ann.id.hashCode(), n)
    }

    override suspend fun postGeneric(title: String, body: String, deepLink: String?) {
        if (!canNotify()) return
        val pi = deepLink?.let { link ->
            PendingIntent.getActivity(
                context, link.hashCode(), deepLinkIntent(link),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        // Kanał zastępstw (plan klasy), nie ogłoszeń: dawniej wyłączone ogłoszenia ukrywały prośbę
        // o ponowny wybór klasy, a dotknięcie nic nie otwierało (brak ekranu docelowego).
        val n = NotificationCompat.Builder(context, CHANNEL_SUBSTITUTIONS)
            .setSmallIcon(R.drawable.ic_stat_elektron)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setSilent(isQuietNow())
            .build()
        safeNotify(title.hashCode(), n)
    }

    override suspend fun postSchoolNotice(date: LocalDate, notice: SchoolNotice) {
        if (!canNotify()) return
        val day = SubstitutionNotice.dayLabel(date).replaceFirstChar { it.lowercase() }
        val text = notice.displayText.take(1000)
        val pi = PendingIntent.getActivity(context, NOTICE_ID_BASE + (date.toEpochDay() % 1000).toInt(), deepLinkIntent("substitutions"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL_NOTICES)
            .setSmallIcon(R.drawable.ic_stat_elektron)
            .setTimeoutAfter(timeout(date))
            .setContentTitle("Informacja szkoły · $day")
            .setContentText(text.lineSequence().firstOrNull { it.isNotBlank() } ?: text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setSilent(isQuietNow())
            .build()
        // Jedno powiadomienie na dzień: zmieniona treść zastępuje poprzednią.
        safeNotify(NOTICE_ID_BASE + (date.toEpochDay() % 1000).toInt(), n)
    }

    fun canPostNotes(): Boolean = canNotify() && NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(CHANNEL_NOTES)?.importance != NotificationManager.IMPORTANCE_NONE

    suspend fun postNote(note: LessonNote, subject: String, changed: Boolean = false, end: LocalTime? = null): Boolean {
        if (!canPostNotes()) return false
        val target = LessonTarget(note.date, note.number)
        val intent = deepLinkIntent("timetable").apply {
            removeExtra(EXTRA_DEEP_LINK)
            putExtra(LessonLinks.EXTRA_LESSON,
                LessonLinks.deepLink(target))
            data = Uri.parse(LessonLinks.uri(target))
        }
        val pi = PendingIntent.getActivity(context, note.key.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val day = SubstitutionNotice.dayLabel(note.date)
        val body = "$day, ${note.number}. lekcja\n" +
            (if (changed) "Plan się zmienił. Notatka zapisana dla: ${pl.zse.bydgoszcz.elektron.domain.model.LessonNote.subjectLabel(note.subject)}.\n" else "") + note.text
        val n = NotificationCompat.Builder(context, CHANNEL_NOTES).setSmallIcon(R.drawable.ic_stat_elektron)
            .setTimeoutAfter(timeout(note.date, end))
            .setContentTitle("Notatka: $subject").setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setContentIntent(pi)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setSilent(isQuietNow())
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        return try {
            NotificationManagerCompat.from(context).notify("note:${note.key}", 1, n)
            true
        } catch (e: SecurityException) { Log.w(TAG, "Brak uprawnień", e); false }
    }

    /** Przypomnienie przed lekcją (LessonReminderReceiver). Znika samo po końcu lekcji. */
    suspend fun postReminder(id: Int, title: String, body: String, target: LessonTarget, timeoutMs: Long) {
        if (!canNotify()) return
        val pi = PendingIntent.getActivity(
            context, id xor 0x3C3C, lessonIntent(context, target).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_elektron)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setSilent(isQuietNow())
            .setTimeoutAfter(timeoutMs)
            .build()
        safeNotify(REMINDER_ID_BASE + (id and 0xFFFF), n)
    }

    /** Ciche godziny z Ustawień: powiadomienie bez dźwięku i wibracji. */
    private suspend fun isQuietNow(): Boolean =
        runCatchingCancellable { settings.quietHours.first().isQuiet(LocalTime.now()) }.getOrDefault(false)

    private fun deepLinkIntent(route: String): Intent =
        Intent(context, ElektronActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DEEP_LINK, route)
        }

    private fun safeNotify(id: Int, n: Notification) {
        try { NotificationManagerCompat.from(context).notify(id, n) }
        catch (e: SecurityException) { Log.w(TAG, "Brak uprawnień", e) }
    }

    private fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    companion object {
        const val GROUP_ELEKTRON = "elektron"
        const val CHANNEL_SUBSTITUTIONS = "elektron_substitutions"
        const val CHANNEL_ANNOUNCEMENTS = "elektron_announcements"
        const val CHANNEL_NOTES = "elektron_lesson_notes"
        const val CHANNEL_REMINDERS = "elektron_reminders"
        const val CHANNEL_LIVE = "elektron_live"
        const val CHANNEL_NOTICES = "elektron_school_notices"
        private const val NOTICE_ID_BASE = 0x5D000000
        private const val REMINDER_ID_BASE = 0x7E000000
        /** Zastępstwa: rozróżnia je znacznik (SubstitutionNotice.tag), ID jest stałe. */
        private const val SUBSTITUTION_ID = 0x5B000001
        const val EXTRA_DEEP_LINK = "elektron_deep_link"
        private const val EXTRA_DISMISS_TAG = "elektron_dismiss_substitution"

        /** Przycisk "Pokaż w planie" zamyka swoje powiadomienie - setAutoCancel działa tylko na dotknięcie treści. */
        fun dismissOpened(context: Context, intent: Intent?) {
            val tag = runCatching { intent?.getStringExtra(EXTRA_DISMISS_TAG) }.getOrNull() ?: return
            NotificationManagerCompat.from(context).cancel(tag, SUBSTITUTION_ID)
        }
        private const val TAG = "LocalNotificationSink"
    }
}
