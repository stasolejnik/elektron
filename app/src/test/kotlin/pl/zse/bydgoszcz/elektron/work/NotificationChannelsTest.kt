package pl.zse.bydgoszcz.elektron.work

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.openedFromRecents
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 34, 37])
class NotificationChannelsTest {
    @Test fun channelsAreCreatedOnEverySupportedAndroidVersion() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        LocalNotificationSink(context, FakeSettings())
        val manager = context.getSystemService(NotificationManager::class.java)
        val group = manager.notificationChannelGroups.single { it.name == "eLektron" }
        val channels = manager.notificationChannels.filter { it.group == group.id }
        assertEquals(setOf("Zastępstwa", "Ogłoszenia", "Informacje szkoły", "Notatki do lekcji", "Przypomnienia o lekcjach", "Na żywo: lekcje"), channels.map { it.name.toString() }.toSet())
        if (Build.VERSION.SDK_INT >= 28) assertEquals("Powiadomienia z aplikacji eLektron", group.description)
        // Recreating the sink must not duplicate or replace the user's channel settings.
        LocalNotificationSink(context, FakeSettings())
        assertEquals(channels.map { it.id }.toSet(), manager.notificationChannels.filter { it.group == group.id }.map { it.id }.toSet())
    }

    @Test @Config(sdk = [34])
    fun classReselectNoticeOpensTheAppOnTheSubstitutionsChannel() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        LocalNotificationSink(app, FakeSettings()).postGeneric("Wybierz klasę ponownie", "Lista klas się zmieniła.", "dashboard")
        val posted = Shadows.shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals(LocalNotificationSink.CHANNEL_SUBSTITUTIONS, posted.channelId)
        val intent = Shadows.shadowOf(posted.contentIntent).savedIntent
        assertEquals("dashboard", intent.getStringExtra(LocalNotificationSink.EXTRA_DEEP_LINK))
    }

    /** Przycisk w powiadomieniu nie zamyka go sam (setAutoCancel działa na dotknięcie treści) - robi to otwarta aplikacja. */
    @Test @Config(sdk = [34])
    fun showInPlanClosesItsNotification() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val sink = LocalNotificationSink(app, FakeSettings())
        val day = LocalDate.now(AppClock.schoolZone).plusDays(1)
        fun sub(lesson: Int) = Substitution("s$lesson", day, lesson, "2A", null, "105", "B. Lis", null, "Anna Wzorowa")
        sink.postSubstitution(sub(3), "matematyka", null)
        sink.postSubstitution(sub(5), "historia", null)
        val manager = app.getSystemService(NotificationManager::class.java)
        val shown = { Shadows.shadowOf(manager).allNotifications }
        assertEquals(2, shown().size)
        val third = shown().single { "3. lekcja" in it.extras.getString("android.title").orEmpty() }
        LocalNotificationSink.dismissOpened(app, Shadows.shadowOf(third.contentIntent).savedIntent)
        assertEquals("Dotknięcie treści zamyka system", 2, shown().size)
        val action = third.actions.single { it.title == "Pokaż w planie" }
        LocalNotificationSink.dismissOpened(app, Shadows.shadowOf(action.actionIntent).savedIntent)
        assertEquals(1, shown().size)
        assertTrue("5. lekcja" in shown().single().extras.getString("android.title").orEmpty())
        LocalNotificationSink.dismissOpened(app, null)
    }

    /** Aplikacja z listy ostatnich dostaje pierwszy intent zadania - to nie drugie dotknięcie powiadomienia. */
    @Test @Config(sdk = [34])
    fun openingFromRecentsIsNotANotificationTap() {
        assertFalse(openedFromRecents(null))
        assertFalse(openedFromRecents(Intent()))
        assertTrue(openedFromRecents(Intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
    }
}
