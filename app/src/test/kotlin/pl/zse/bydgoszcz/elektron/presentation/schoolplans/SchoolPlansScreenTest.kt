package pl.zse.bydgoszcz.elektron.presentation.schoolplans

import android.app.Application
import android.content.ContextWrapper
import android.os.Looper
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.data.remote.sources.zse.SchoolEndpoints
import pl.zse.bydgoszcz.elektron.data.repository.SchoolSchedulesRepository
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass
import pl.zse.bydgoszcz.elektron.domain.model.SchoolRoom
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.Teacher
import pl.zse.bydgoszcz.elektron.domain.repository.SubstitutionsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.TimetableRepository
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/**
 * Plan nauczyciela otwarty z planu sali pokazuje ten sam dzień, a Wstecz wraca do oglądanego dnia, nie do startowego.
 * Przy wyszukiwaniu w poziomie klawiatura nie zasłania ani nie ściska pola, widać też wynik.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w411dp-h1500dp-mdpi")
class SchoolPlansScreenTest {
    private object School : TimetableRepository {
        override suspend fun syncSidebar(): Result<Unit> = Result.success(Unit)
        override suspend fun syncTimetable(classId: String, anchorDate: LocalDate): Result<Unit> = Result.success(Unit)
        override fun observeClasses(): Flow<List<SchoolClass>> = flowOf(emptyList())
        override fun observeTeachers(): Flow<List<Teacher>> = flowOf(listOf(Teacher("Dm", "A.Nowak", SchoolEndpoints.Timetable.teacherPlan("n20"))))
        override fun observeRooms(): Flow<List<SchoolRoom>> = flowOf(listOf(SchoolRoom("s9", "108", SchoolEndpoints.Timetable.roomPlan("s9"))))
        override fun observeLessons(classId: String, from: LocalDate, to: LocalDate): Flow<List<Lesson>> = flowOf(emptyList())
        override fun observeAllLessons(from: LocalDate, to: LocalDate): Flow<List<Lesson>> = flowOf(emptyList())
        override suspend fun getLessonsOnce(classId: String, from: LocalDate, to: LocalDate): List<Lesson> = emptyList()
        override suspend fun enrichWithTeacherNames(lessons: List<Lesson>): List<Lesson> = lessons
        override suspend fun hasLessons(classId: String, from: LocalDate, to: LocalDate): Boolean = false
    }

    private class NoSubstitutions(private val notices: Flow<Map<LocalDate, SchoolNotice>>) : SubstitutionsRepository {
        override fun observeNotices(day: LocalDate) = notices
        override suspend fun syncAll(): Result<Unit> = Result.success(Unit)
        override fun observeForDay(day: LocalDate): Flow<List<Substitution>> = flowOf(emptyList())
        override fun observeFrom(day: LocalDate): Flow<List<Substitution>> = flowOf(emptyList())
        override suspend fun getForClassAndDay(classShortName: String, day: LocalDate): List<Substitution> = emptyList()
        override suspend fun getAllFrom(day: LocalDate): List<Substitution> = emptyList()
        override suspend fun upsertOne(sub: Substitution) {}
    }

    private fun heading(date: LocalDate) = java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("pl-PL"))
        .format(date).replaceFirstChar { it.titlecase(Locale.forLanguageTag("pl-PL")) }

    /** Plany szkoły z prawdziwymi stronami planów (kopie w zasobach testu). */
    private fun screen(look: GlassSetting = GlassSetting(enabled = false), notices: Flow<Map<LocalDate, SchoolNotice>> = flowOf(emptyMap()),
        start: suspend (SchoolSchedulesRepository) -> ScheduleTarget? = { null },
        check: ComposeHost.() -> Unit) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val directory = File(app.cacheDir, "plans-${System.nanoTime()}").apply { mkdirs() }
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val id = chain.request().url.pathSegments.last().removeSuffix(".html")
            val page = javaClass.getResourceAsStream("/plany/$id.html")!!.use { String(it.readBytes(), Charsets.UTF_8) }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(page.toResponseBody("text/html; charset=utf-8".toMediaType())).build()
        }.build()
        val schedules = SchoolSchedulesRepository(object : ContextWrapper(app) { override fun getCacheDir() = directory }, client)
        val loading = CoroutineScope(Dispatchers.IO).async { start(schedules) }
        val limit = System.nanoTime() + 10_000_000_000
        while (!loading.isCompleted && System.nanoTime() < limit) Thread.sleep(5)
        @Suppress("OPT_IN_USAGE") val first = loading.getCompleted()?.encoded
        val model = SchoolPlansViewModel(School, schedules, NoSubstitutions(notices))
        val store = ViewModelStore().apply { put("plans", model) }
        try {
            ComposeHost { ElektronTheme(darkTheme = false, glass = look) { SchoolPlansScreen(first, vm = model) {} } }.use { it.check() }
        } finally {
            val job = model.viewModelScope.coroutineContext[Job]!!
            store.clear()
            val end = System.nanoTime() + 10_000_000_000
            while (!job.isCompleted && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
            client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll()
            directory.deleteRecursively()
        }
    }

    @Test fun nextPlanOpensOnTheViewedDayAndBackReturnsToIt() {
        lateinit var day: LocalDate
        // Lekcja nauczyciela n20 w sali 108, nie w poniedziałek: do jej dnia dochodzimy strzałką z dnia poprzedniego.
        screen(start = { schedules ->
            val lesson = schedules.get("s9").schedule.lessons.first { it.teacherId == "n20" && it.day > 1 }
            day = LocalDate.now().plusWeeks(2).with(DayOfWeek.MONDAY).plusDays(lesson.day - 1L)
            ScheduleTarget("s9", day.minusDays(1))
        }) {
            fun seen(part: String) = nodes().any { part in label(it) && it.boundsInRoot.overlaps(SCREEN) }
            until("plan sali") { seen("Sala 108") && seen(heading(day.minusDays(1))) }
            frames()
            touch(node("Następny dzień").boundsInRoot.center)
            until("następny dzień") { frames(20); seen(heading(day)) && !seen(heading(day.minusDays(1))) }
            val card = nodes().firstOrNull { "Nowak" in label(it) && it.boundsInRoot.overlaps(SCREEN) }
                ?: throw AssertionError("Brak lekcji: ${texts()}")
            touch(card.boundsInRoot.center)
            until("szczegóły lekcji") { frames(20); find("Nauczyciel") != null }
            touch(node("Nauczyciel").boundsInRoot.center)
            until("plan nauczyciela") { frames(20); seen("Nowak") && !seen("Sala 108") && find("Następny dzień") != null }
            assertTrue("${texts()}", seen(heading(day)))
            touch(node("Wstecz").boundsInRoot.center)
            until("powrót do sali") { frames(20); seen("Sala 108") && find("Następny dzień") != null }
            assertTrue("${texts()}", seen(heading(day)))
            assertNotNull(find("Odśwież plan"))
        }
    }

    /**
     * Otwarty plan sali we wtorek o 13:30, a szkoła skraca dzisiejsze lekcje (ostatnia kończy się przed 13:30). Oglądany dzień zostaje:
     * dawniej dzień startowy liczył się od nowa, a z nim numery stron, i zamiast wtorku pojawiała się środa.
     */
    @Test fun changedHoursDoNotMoveTheViewedDay() {
        val tuesday = LocalDate.of(2026, 12, 1)
        val notices = MutableStateFlow(emptyMap<LocalDate, SchoolNotice>())
        AppClock.simulate(tuesday.atTime(13, 30))
        try {
            screen(notices = notices, start = { ScheduleTarget("s9", null) }) {
                fun seen(date: LocalDate) = nodes().any { heading(date) in label(it) && it.boundsInRoot.overlaps(SCREEN) }
                until("dzisiejszy plan") { frames(); seen(tuesday) }
                notices.value = mapOf(tuesday to SchoolNotice("Lekcje skrócone do 30 minut."))
                until("skrócone godziny") { frames(); nodes().any { "krócone" in label(it) } }
                frames(20)
                assertTrue("${texts()}", seen(tuesday) && !seen(tuesday.plusDays(1)))
            }
        } finally { AppClock.reset() }
    }

    @Test @Config(qualifiers = "w760dp-h360dp-land-mdpi") fun searchFitsAboveTheKeyboardInLandscape() = listOf(false, true).forEach { glass ->
        screen(GlassSetting(enabled = glass)) {
            until("lista nauczycieli") { find("Nowak") != null }
            keyboard(190)
            node("Szukaj nauczyciela").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("now"))
            frames()
            val field = node("Szukaj nauczyciela").boundsInRoot
            val result = node("Nowak").boundsInRoot
            assertTrue("szkło=$glass pole=$field wynik=$result", field.height >= 48 && result.top >= field.bottom && result.bottom <= 360 - 190)
            keyboard(0)
            assertNotNull("szkło=$glass ${texts()}", find("Plany szkoły"))
            assertEquals("now", node("Szukaj nauczyciela").config[SemanticsProperties.EditableText].text)
        }
    }

    private companion object { val SCREEN = Rect(0f, 0f, 411f, 1500f) }
}
