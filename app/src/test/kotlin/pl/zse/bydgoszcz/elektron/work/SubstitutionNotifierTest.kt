package pl.zse.bydgoszcz.elektron.work

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf
import pl.zse.bydgoszcz.elektron.domain.model.LessonLinks
import pl.zse.bydgoszcz.elektron.domain.model.LessonTarget
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.local.LessonEntity
import pl.zse.bydgoszcz.elektron.data.local.LessonGroupEntity
import pl.zse.bydgoszcz.elektron.data.local.SubstitutionEntity
import pl.zse.bydgoszcz.elektron.data.remote.dto.ClassListItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.LessonCellDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.LessonGroupDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.TimetableDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.TimetableSource
import pl.zse.bydgoszcz.elektron.data.repository.TimetableRepositoryImpl
import pl.zse.bydgoszcz.elektron.data.repository.inMemoryDb
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Powiadomienia o zastępstwach po synchronizacji (także wywołanej pushem FCM). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubstitutionNotifierTest {

    private class RecordingSink : NotificationSink {
        val removed = mutableListOf<String>()
        override suspend fun postWithdrawal(sub: Substitution, end: LocalTime?) { removed += sub.id }
        val posted = mutableListOf<Pair<Substitution, String?>>()
        var lastEnd: LocalTime? = null
        override suspend fun postSubstitution(sub: Substitution, originalSubject: String?, end: LocalTime?) {
            lastEnd = end
            posted += sub to originalSubject
        }
        override suspend fun postAnnouncement(ann: Announcement) {}
        override suspend fun postGeneric(title: String, body: String, deepLink: String?) {}
    }

    private lateinit var db: AppDatabase
    private val settings = FakeSettings()
    private val sink = RecordingSink()
    private lateinit var notifier: SubstitutionNotifier
    // Następny tydzień: lekcje na pewno jeszcze się nie odbyły.
    private val nextMonday = LocalDate.now().with(DayOfWeek.MONDAY).plusWeeks(1)

    @Before fun setUp() = runBlocking {
        db = inMemoryDb()
        val timetableRepo = TimetableRepositoryImpl(object : TimetableSource {
            override suspend fun fetchSidebar() = listOf(
                ClassListItemDto("o3", ClassListItemDto.Kind.CLASS, "1D 1D PBŚ", "1D", "https://plan.zse.bydgoszcz.pl/plany/o3.html"))
            override suspend fun fetchTimetable(classId: String) = TimetableDto(classId, "1D 1D PBŚ", null, null,
                listOf(LessonCellDto(3, "09:50", "10:35", 1,
                    listOf(LessonGroupDto("ang-1/2", "Ab", null, "105", null, null, null),
                        LessonGroupDto("niem-2/2", "Cd", null, "106", null, null, null)), null)))
        }, db.schoolClassDao(), db.teacherDao(), db.roomDao(), db.lessonDao(), db.lessonGroupDao(), db.substitutionDao(), db)
        timetableRepo.syncSidebar()
        timetableRepo.syncTimetable("o3", LocalDate.now())
        notifier = SubstitutionNotifier(settings, timetableRepo, sink)
    }

    @After fun tearDown() = db.close()

    private fun sub(id: String, cls: String = "1D", group: Int? = null, date: LocalDate = nextMonday) = Substitution(
        id = id, date = date, lessonNumber = 3, classShortName = cls, groupNumber = group,
        roomOrInfo = "316", substituteTeacher = "X.Zastępca", notes = null, originalTeacher = "Y.Nauczyciel"
    )

    @Test
    fun freshSubstitutionsOnlyForOwnClassWithSubjectOfSubstitutedGroup() = runBlocking {
        notifier.notifyFresh(listOf(sub("a"), sub("b", cls = "2A"), sub("c", group = 2)))
        assertEquals(listOf("a", "c"), sink.posted.map { it.first.id })
        assertEquals(LocalTime.of(10, 35), sink.lastEnd)
        assertEquals("niem-2/2", sink.posted.single { it.first.id == "c" }.second)
    }

    @Test
    fun otherGroupAndDisabledNotificationsAreSkipped() = runBlocking {
        settings.groupSelectionsFlow.value = mapOf("ang" to "1/2", "niem" to "-")
        notifier.notifyFresh(listOf(sub("g2", group = 2)))
        assertTrue(sink.posted.isEmpty())
        settings.groupSelectionsFlow.value = emptyMap()
        settings.notifySubs.value = false
        notifier.notifyFresh(listOf(sub("a")))
        assertTrue(sink.posted.isEmpty())
    }

    @Test
    fun pastLessonIsNotNotified() = runBlocking {
        notifier.notifyFresh(listOf(sub("old", date = LocalDate.now().minusDays(1))))
        assertTrue(sink.posted.isEmpty())
    }

    @Test fun notificationExpiresAtTheBellAndReminderOpensTheLesson() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val posted = shadowOf(app.getSystemService(NotificationManager::class.java))
        val local = LocalNotificationSink(app, settings)
        val date = LocalDate.now(AppClock.schoolZone).plusDays(1)
        val end = LocalTime.of(10, 35)
        val expires = date.atTime(end).atZone(AppClock.schoolZone).toInstant().toEpochMilli()
        val before = System.currentTimeMillis()
        local.postSubstitution(sub("bell", date = date), "mat", end)
        val timeout = posted.allNotifications.single().timeoutAfter
        assertTrue(timeout in (expires - System.currentTimeMillis())..(expires - before))

        val target = LessonTarget(date, 3)
        local.postReminder(3, "Lekcja", "mat", target, 60_000L)
        val reminder = posted.allNotifications.single { it.timeoutAfter == 60_000L }
        val intent = shadowOf(reminder.contentIntent).savedIntent
        assertEquals(LessonLinks.deepLink(target), intent.getStringExtra(LessonLinks.EXTRA_LESSON))
        assertEquals(LessonLinks.uri(target), intent.dataString)
    }

    @Test fun ownCopyFromNotesSuppressesMatchingClasslessNotification() = runBlocking {
        settings.notifyUnassigned.value = true
        db.teacherDao().upsertAll(listOf(
            pl.zse.bydgoszcz.elektron.data.local.TeacherEntity("Ab", "Y.Nauczyciel", "n1.html")))
        val original = sub("a", cls = "")
        val copy = sub("b" + Substitution.FROM_NOTES_ID_SUFFIX)
        notifier.notifyFresh(listOf(original, copy))
        assertEquals(listOf(copy.id), sink.posted.map { it.first.id })
    }

    @Test fun withdrawalsRespectGroupsDateClassAndNotificationSwitch() = runBlocking {
        settings.groupSelectionsFlow.value = mapOf("ang" to "1/2", "niem" to "-")
        notifier.notifyWithdrawn(listOf(sub("own"), sub("other", cls = "2A"), sub("group", group = 2),
            sub("past", date = LocalDate.now().minusDays(1))))
        settings.notifySubs.value = false
        notifier.notifyWithdrawn(listOf(sub("disabled")))
        assertEquals(listOf("own"), sink.removed)
    }

    /** Dwie lekcje zamienione miejscami: powiadomienie nazywa przedmiot, którego dotyczy wpis, a nie ten, który jest tam teraz. */
    @Test fun swappedLessonsKeepTheSubjectOfTheirEntry() = runBlocking {
        val id = "o3|${nextMonday.toEpochDay()}|5"
        db.lessonDao().upsertAll(listOf(LessonEntity(id, "o3", "1D", nextMonday.toEpochDay(), 1, 5, "11:40", "12:25", null)))
        db.lessonGroupDao().upsertAll(listOf(LessonGroupEntity(id, 0, "fizyka", "Ko", null, null, "210", null, null, null)))
        val date = nextMonday.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
        fun moved(id: String, number: Int, group: Int?, to: Int) = sub(id, group = group).copy(lessonNumber = number, roomOrInfo = "przeniesiona na $date ($to)", substituteTeacher = null)
        val entries = listOf(moved("a", 3, 1, 5), moved("b", 3, 2, 5), moved("c", 5, null, 3))
        db.substitutionDao().upsertAll(entries.map { SubstitutionEntity(it.id, it.date.toEpochDay(), it.lessonNumber, it.classShortName, it.groupNumber, it.roomOrInfo, null, null, it.originalTeacher) })
        notifier.notifyFresh(entries)
        assertEquals(listOf("a" to "ang-1/2", "b" to "niem-2/2", "c" to "fizyka"), sink.posted.map { it.first.id to it.second })
        // Uczeń z grupy 1: wpis grupy 2 go nie dotyczy.
        sink.posted.clear()
        settings.groupSelectionsFlow.value = mapOf("ang" to "1/2", "niem" to "-")
        notifier.notifyFresh(entries)
        assertEquals(listOf("a" to "ang-1/2", "c" to "fizyka"), sink.posted.map { it.first.id to it.second })
    }
}
