package pl.zse.bydgoszcz.elektron.presentation.dashboard

import android.content.Context
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.LessonEntity
import pl.zse.bydgoszcz.elektron.data.local.LessonGroupEntity
import pl.zse.bydgoszcz.elektron.data.local.SubstitutionEntity
import pl.zse.bydgoszcz.elektron.data.remote.dto.ArchiveItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.ClassListItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.RssItemDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.data.remote.dto.TimetableDto
import pl.zse.bydgoszcz.elektron.data.remote.sources.AnnouncementsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsSource
import pl.zse.bydgoszcz.elektron.data.remote.sources.TimetableSource
import pl.zse.bydgoszcz.elektron.data.repository.inMemoryDb
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.TransitDirection
import pl.zse.bydgoszcz.elektron.domain.repository.AppUpdate
import pl.zse.bydgoszcz.elektron.domain.repository.UpdateRepository
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import pl.zse.bydgoszcz.elektron.testutil.TestCoordinator
import pl.zse.bydgoszcz.elektron.testutil.clearAndAwait
import pl.zse.bydgoszcz.elektron.work.NotificationSink
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Strona główna z lekcją przeniesioną na inną godzinę: następna lekcja, kierunek dojazdu i "Za: przedmiot" przy wpisie. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DashboardMovedLessonTest {
    private val db = inMemoryDb()
    private val day = LocalDate.of(2026, 10, 22)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() { AppClock.reset(); Dispatchers.resetMain(); db.close() }

    private suspend fun lesson(number: Int, from: String, to: String, subject: String) {
        val id = "o3|${day.toEpochDay()}|$number"
        db.lessonDao().upsertAll(listOf(LessonEntity(id, "o3", "1D", day.toEpochDay(), day.dayOfWeek.value, number, from, to, null)))
        db.lessonGroupDao().upsertAll(listOf(LessonGroupEntity(id, 0, subject, "Ko", null, null, "105", null, null, null)))
    }
    private suspend fun moved(from: Int, to: Int, notes: String) = db.substitutionDao().upsertAll(listOf(SubstitutionEntity(
        "$from", day.toEpochDay(), from, "1D", null, "przeniesiona na 22.10.2026 ($to)", null, notes, "Jan Kowalski")))

    private fun stateAt(time: String): DashboardViewModel.State = runBlocking {
        AppClock.simulate(day.atTime(LocalTime.parse(time)))
        val settings = FakeSettings("o3").apply { classNameFlow.value = "1D" }
        val t = TestCoordinator(ApplicationProvider.getApplicationContext<Context>(), db, settings, object : TimetableSource {
            override suspend fun fetchSidebar() = emptyList<ClassListItemDto>()
            override suspend fun fetchTimetable(classId: String): TimetableDto = error("bez sieci")
        }, object : SubstitutionsSource {
            override suspend fun fetchSubstitutions() = emptyList<SubstitutionDto>()
        }, object : AnnouncementsSource {
            override suspend fun fetchNewsFeed() = emptyList<RssItemDto>()
            override suspend fun fetchLatestFeed() = emptyList<RssItemDto>()
            override suspend fun fetchArticleHtml(url: String): String? = null
            override suspend fun fetchArchivePage(page: Int) = emptyList<ArchiveItemDto>()
            override suspend fun fetchArticleDate(url: String): Instant? = null
        }, object : NotificationSink {
            override suspend fun postSubstitution(sub: Substitution, originalSubject: String?, end: LocalTime?) = Unit
            override suspend fun postAnnouncement(ann: Announcement) = Unit
            override suspend fun postGeneric(title: String, body: String, deepLink: String?) = Unit
        })
        val updates = object : UpdateRepository {
            override val availableUpdate = flowOf<AppUpdate?>(null)
            override suspend fun check(force: Boolean) = Result.success<AppUpdate?>(null)
            override suspend fun dismiss(versionName: String) = Unit
        }
        val vm = DashboardViewModel(settings, t.substitutionsRepo, t.announcementsRepo, t.notificationsRepo, t.timetableRepo, updates, t.coordinator)
        val owner = ViewModelStore().apply { put("dashboard", vm) }
        try { withTimeout(10_000) { vm.state.first { it.ready && it.nextLesson != null && it.upcomingSubstitutions.isNotEmpty() } } }
        finally { owner.clearAndAwait(vm) }
    }

    @Test fun dayStartsWithTheLessonMovedToTheMorning() {
        runBlocking {
            lesson(2, "08:55", "09:40", "chemia")
            lesson(8, "14:45", "15:30", "fizyka")
            moved(8, 0, "Zajęcia przeniesione na 0 h lek. do sali 215")
        }
        val state = stateAt("06:30")
        assertEquals("dawniej 2. lekcja o 8:55", 0, state.nextLesson!!.number)
        assertEquals("fizyka" to "215", state.nextLesson.groups.single().let { it.subject to it.room })
        assertEquals(TransitDirection.TO_SCHOOL, state.departureDirection)
    }

    /** Dojazd liczył się osobno z listy zastępstw, więc przy zamianie dwóch lekcji uważał obie za odwołane. */
    @Test fun swappedLessonsAreBothHeldAndKeepTheirEntries() {
        runBlocking {
            lesson(2, "08:55", "09:40", "chemia")
            lesson(3, "09:50", "10:35", "historia")
            lesson(7, "13:40", "14:25", "fizyka")
            moved(2, 7, "na 7 h lek.")
            moved(7, 2, "na 2 h lekcyjną")
        }
        val state = stateAt("13:45")
        assertEquals(7 to "chemia", state.nextLesson!!.let { it.number to it.groups.single().subject })
        assertEquals(TransitDirection.FROM_SCHOOL, state.departureDirection)
        assertEquals("wpis przy 7. lekcji mówi o fizyce", listOf(7 to "fizyka"), state.upcomingSubstitutions.map { it.lessonNumber to it.originalSubject })
    }
}
