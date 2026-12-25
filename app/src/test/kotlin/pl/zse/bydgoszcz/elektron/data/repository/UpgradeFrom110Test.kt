package pl.zse.bydgoszcz.elektron.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.domain.model.AccentColor
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.BaseLook
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import pl.zse.bydgoszcz.elektron.domain.model.LookSetting
import pl.zse.bydgoszcz.elektron.domain.model.NoteReminderSettings
import pl.zse.bydgoszcz.elektron.domain.model.NoteRetention
import pl.zse.bydgoszcz.elektron.domain.model.QuietHours
import pl.zse.bydgoszcz.elektron.domain.model.ReminderMode
import pl.zse.bydgoszcz.elektron.domain.model.ReminderSettings
import pl.zse.bydgoszcz.elektron.domain.model.StartScreen
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionColor
import pl.zse.bydgoszcz.elektron.domain.model.TimetableLook
import pl.zse.bydgoszcz.elektron.domain.model.TransitDestination
import pl.zse.bydgoszcz.elektron.domain.model.UpdateChannel
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook
import pl.zse.bydgoszcz.elektron.domain.repository.ThemeMode

/**
 * Dane zapisane przez wydaną wersję 1.1.0: nazwy kluczy i postać wartości odczytane z jej plików. Zmiana nazwy klucza
 * albo zapisu po cichu skasowałaby przy aktualizacji klasę, grupy, wygląd, przystanek, notatki albo ulubione.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpgradeFrom110Test {
    @get:Rule val folder = TemporaryFolder()

    private fun saved(vararg values: Preferences.Pair<*>) = object : DataStore<Preferences> {
        override val data = flowOf(preferencesOf(*values))
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = error("Odczyt nic nie zapisuje")
    }

    @Test fun settingsAreKept() = runBlocking<Unit> {
        val settings = SettingsRepositoryImpl(saved(
            stringPreferencesKey("selected_class_id") to "o7",
            stringPreferencesKey("selected_class_name") to "2A",
            stringPreferencesKey("class_list_changed_from") to "1A",
            stringPreferencesKey("groups_configured_for") to "o7",
            stringPreferencesKey("groups_o7") to "j.angielski\t1/2\nZaj.Prakt_1\t1/3\nwf\tj1",
            stringPreferencesKey("theme_mode") to "DARK",
            booleanPreferencesKey("dynamic_color_v2") to true,
            stringPreferencesKey("accent_color") to "green",
            longPreferencesKey("accent_custom") to 4280199318L,
            stringPreferencesKey("substitution_color") to "pink",
            longPreferencesKey("substitution_custom") to 4292915200L,
            stringPreferencesKey("base_look") to "ocean",
            floatPreferencesKey("base_look_hue") to 120f,
            floatPreferencesKey("base_look_tint") to 0.25f,
            booleanPreferencesKey("notif_substitutions") to true,
            booleanPreferencesKey("notif_unassigned") to true,
            booleanPreferencesKey("notif_announcements") to true,
            booleanPreferencesKey("notify_notices") to true,
            booleanPreferencesKey("notify_updates") to true,
            booleanPreferencesKey("show_next_lesson") to false,
            booleanPreferencesKey("show_substitutions") to false,
            booleanPreferencesKey("show_announcements") to false,
            booleanPreferencesKey("show_notices") to false,
            booleanPreferencesKey("show_day_end") to true,
            booleanPreferencesKey("show_following_lesson") to true,
            booleanPreferencesKey("live_notifications") to true,
            longPreferencesKey("live_hidden_day") to 20830L,
            stringPreferencesKey("start_screen") to "dashboard",
            stringPreferencesKey("reminder_mode") to "every",
            intPreferencesKey("reminder_minutes") to 15,
            booleanPreferencesKey("quiet_enabled") to true,
            intPreferencesKey("quiet_from_min") to 1290,
            intPreferencesKey("quiet_to_min") to 375,
            intPreferencesKey("widget_opacity") to 60,
            booleanPreferencesKey("widget_show_teacher") to false,
            booleanPreferencesKey("widget_show_room") to false,
            stringPreferencesKey("subject_styles") to "informatyka\tInfa\tFF1565C0",
            booleanPreferencesKey("timetable_week_view") to true,
            booleanPreferencesKey("timetable_show_room") to false,
            booleanPreferencesKey("timetable_show_teacher") to false,
            stringPreferencesKey("update_channel") to "beta",
            intPreferencesKey("last_seen_version_code") to 48,
            booleanPreferencesKey("tour_pending") to true
        ))
        assertEquals("o7", settings.selectedClassId.first())
        assertEquals("2A", settings.selectedClassName.first())
        assertEquals("1A", settings.classListChangedFrom.first())
        assertEquals("o7", settings.groupsConfiguredFor.first())
        assertEquals(mapOf("j.angielski" to "1/2", "Zaj.Prakt_1" to "1/3", "wf" to "j1"), settings.groupSelections("o7").first())
        assertEquals(ThemeMode.DARK, settings.themeMode.first())
        assertEquals(AccentSetting(AccentColor.GREEN, 4280199318L, SubstitutionColor.PINK, 4292915200L), settings.accent.first())
        assertEquals(LookSetting(BaseLook.OCEAN, 120f, 0.25f), settings.look.first())
        assertEquals(StartScreen.DASHBOARD, settings.startScreen.first())
        assertEquals(ReminderSettings(ReminderMode.EVERY, 15), settings.reminderSettings.first())
        assertEquals(QuietHours(true, LocalTime.of(21, 30), LocalTime.of(6, 15)), settings.quietHours.first())
        assertEquals(WidgetLook(opacity = 60, showTeacher = false, showRoom = false), settings.widgetLook.first())
        assertEquals(TimetableLook(showRoom = false, showTeacher = false, weekView = true), settings.timetableLook.first())
        assertEquals(mapOf("informatyka" to SubjectStyle("Infa", 0xFF1565C0)), settings.subjectStyles.first())
        assertEquals(UpdateChannel.BETA, settings.updateChannel.first())
        assertEquals(48, settings.lastSeenVersionCode.first())
        assertEquals(20830L, settings.liveHiddenDay.first())
        mapOf("kolory z tapety" to settings.dynamicColor, "zastępstwa" to settings.notificationsSubstitutions, "bez klasy" to settings.notifyUnassigned,
            "ogłoszenia" to settings.notificationsAnnouncements, "informacje szkoły" to settings.notifyNotices, "aktualizacje" to settings.notifyUpdates,
            "koniec dnia" to settings.showDayEnd, "karta Potem" to settings.showFollowingLesson, "na żywo" to settings.liveNotifications,
            "przewodnik" to settings.tourPending).forEach { (name, value) -> assertTrue(name, value.first()) }
        mapOf("następna lekcja" to settings.showNextLesson, "lista zastępstw" to settings.showSubstitutions, "lista ogłoszeń" to settings.showAnnouncements,
            "karta informacji szkoły" to settings.showNotices).forEach { (name, value) -> assertFalse(name, value.first()) }
        // Nowości z 1.2.0 nie włączają się same.
        assertFalse(settings.glass.first().enabled)
        assertTrue(settings.daysOff.first().isEmpty() && settings.hiddenLessonIds.first().isEmpty())
    }

    @Test fun travelSettingsAndTabsAreKept() = runBlocking<Unit> {
        val stop = """{"name":"Rycerska","ids":["804","805"],"lat":53.1373,"lon":17.9989}"""
        val travel = TransitPreferencesRepository(saved(
            stringPreferencesKey("destination") to stop,
            stringPreferencesKey("recent_destinations") to "[$stop]",
            booleanPreferencesKey("show_tab") to true,
            booleanPreferencesKey("show_dashboard_departure") to true,
            booleanPreferencesKey("more_enabled") to true,
            stringPreferencesKey("navigation_order_v1") to "dashboard,timetable,transit,substitutions,announcements,settings,more",
            stringPreferencesKey("more_content") to "announcements,settings"
        )).preferences.first()
        val saved = TransitDestination("Rycerska", listOf("804", "805"), 53.1373, 17.9989)
        assertEquals(saved, travel.destination)
        assertEquals(listOf(saved), travel.recentDestinations)
        assertTrue(travel.enabled && travel.showOnDashboard && travel.moreEnabled)
        // 1.1.0 nie pytała o przystanek przy szkole - "Szkoła" zostaje bez nowego pytania.
        assertTrue(travel.schoolStopChosen)
        assertEquals(listOf("dashboard", "timetable", "transit", "substitutions", "announcements", "settings", "more"), travel.navigationSlots)
        assertEquals(listOf("announcements", "settings"), travel.moreContent)
    }

    @Test fun notesAndTheirRemindersAreKept() = runBlocking<Unit> {
        val notes = LessonNotesRepository(saved(
            stringPreferencesKey("notes") to """[{"class":"o7","date":"2027-01-13","number":4,"subject":"biologia",
                "text":"Przynieść lekturę\n\"i\" zeszyt","revision":1799742047102,"reminded":false}]""",
            booleanPreferencesKey("reminders_enabled") to true,
            booleanPreferencesKey("reminder_previous_day") to false,
            intPreferencesKey("reminder_time_minutes") to 1290,
            intPreferencesKey("reminder_minutes_before") to 30
        ))
        assertEquals(listOf(LessonNote("o7", LocalDate.of(2027, 1, 13), 4, "biologia", "Przynieść lekturę\n\"i\" zeszyt", 1799742047102L)), notes.notes.first())
        assertTrue(notes.remindersEnabled.first())
        assertEquals(NoteReminderSettings(previousDay = false, time = LocalTime.of(21, 30), minutesBefore = 30), notes.reminderTiming.first())
        // Stare notatki zostają, dopóki uczeń sam nie wybierze usuwania.
        assertEquals(NoteRetention.FOREVER, notes.retention.first())
    }

    @Test fun favouriteAnnouncementsAreKept() = runBlocking<Unit> {
        val file = File(folder.root, "favorite_announcements.json")
        file.writeText("""[{"id":"https:\/\/zse.bydgoszcz.pl\/a-w1,10,1.html","title":"Dzień otwarty","url":"https:\/\/zse.bydgoszcz.pl\/a-w1,10,1.html",
            "published":1799667000,"excerpt":"Zapraszamy","cover":null,"html":"<p>Treść<\/p>","source":"RSS_LATEST"}]""")
        val entry = FavoriteAnnouncementsStore(file).read()!!.single()
        assertEquals("https://zse.bydgoszcz.pl/a-w1,10,1.html", entry.id)
        assertEquals(listOf("Dzień otwarty", "Zapraszamy", null, "<p>Treść</p>", "RSS_LATEST"), listOf(entry.title, entry.excerpt, entry.coverImageUrl, entry.fullHtml, entry.source))
        assertEquals(1799667000L, entry.publishedAtEpochSeconds)
        assertTrue(entry.isFavorite)
    }
}
