package pl.zse.bydgoszcz.elektron.data.repository

import org.json.JSONArray
import pl.zse.bydgoszcz.elektron.data.local.SyncStateEntity
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionChanges
import java.time.Instant
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.data.mapper.ClasslessSubstitutions
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import android.util.Log
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import pl.zse.bydgoszcz.elektron.data.local.AppDatabase
import pl.zse.bydgoszcz.elektron.data.local.SubstitutionDao
import pl.zse.bydgoszcz.elektron.data.local.SubstitutionEntity
import pl.zse.bydgoszcz.elektron.data.mapper.SubstitutionMapper
import pl.zse.bydgoszcz.elektron.data.remote.sources.SubstitutionsSource
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.repository.SubstitutionsRepository
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import pl.zse.bydgoszcz.elektron.data.local.SchoolNoticeEntity
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.data.remote.parser.ZastepstwaParser
import pl.zse.bydgoszcz.elektron.domain.model.ClassNames
import pl.zse.bydgoszcz.elektron.domain.model.IncompleteSchoolDataException
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotice
import pl.zse.bydgoszcz.elektron.domain.model.SchoolNotices
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import java.time.format.DateTimeFormatter
import pl.zse.bydgoszcz.elektron.data.local.getForLessons
import pl.zse.bydgoszcz.elektron.data.local.LessonEntity
import java.time.DayOfWeek
import java.util.TreeSet

@Singleton
class SubstitutionsRepositoryImpl @Inject constructor(
    private val source: SubstitutionsSource,
    private val dao: SubstitutionDao,
    private val db: AppDatabase,
    /** Plany nauczycieli - dla wpisów bez klasy, których nie przypisał zapisany plan klasy; null w testach bez sieci. */
    private val schedules: SchoolSchedulesRepository? = null,
    /** Wybrana klasa - informacja szkoły tylko z liniami dla niej; null w testach (całość). */
    private val settings: SettingsRepository? = null
) : SubstitutionsRepository {

    override suspend fun syncAll(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val page = source.fetchPage()
            // Zajęcia łączone (wpis bez klasy) - klasa i grupa z zapisanego planu. Bez dopasowania zapisywane
            // bez klasy (classShortName "") - zakładka Zastępstwa pokazuje je osobno ("Bez przypisanej klasy");
            // dawniej przepadały, choć bywa ich kilka dziennie (np. WF - zajęcia świetlicowe).
            var classlessFailed = false
            // Dni wpisów bez klasy, dla których nie ma zapisanego planu (np. plan jeszcze się nie pobrał po
            // wyczyszczeniu danych) - nie da się ich przypisać, więc te dni traktujemy jak niekompletne.
            // Dawniej wpisy po prostu znikały, a po pobraniu planu wracały jako "nowe" zastępstwa.
            var classlessNoPlan: Set<Long> = emptySet()
            val (unknown, candidates) = page.classless.partition { it.unknownDescription }
            val joined = if (candidates.isEmpty()) emptyList() else runCatchingCancellable {
                val (resolved, noPlan) = resolveClassless(candidates)
                classlessNoPlan = noPlan
                val unassigned = ClasslessSubstitutions.unassigned(candidates, resolved)
                // Klasa wymieniona w uwagach ("4A- uczniowie przychodzą…") - wpis także dla tej klasy, oznaczony.
                resolved + unassigned + notesAssignments(unassigned)
            }.onFailure { classlessFailed = true; Log.w(TAG, "Nie udało się przypisać zastępstw bez klasy", it) }.getOrDefault(emptyList())
            val entities = (page.items + joined + unknown).mapNotNull(SubstitutionMapper::toEntity)
            // Dni pokazane na stronie (z nagłówków "Zastępstwa w dniu" - także dni bez wpisów).
            val pageDays = (page.dates.mapNotNull { runCatching { LocalDate.parse(it, PL_DATE) }.getOrNull() }
                .map { it.toEpochDay() } + entities.map { it.dateEpochDay }).toSet()
            if (pageDays.isEmpty()) {
                // Brak strony / nierozpoznana strona (awaria) - nic nie ruszamy.
                Log.w(TAG, "Pusto — nie nadpisuję")
                return@runCatchingCancellable
            }
            // Strona szkoły pokazuje PEŁNY komplet zastępstw dla swoich dni - te dni zastępujemy
            // (skasowane/odwołane zastępstwa znikają, także gdy szkoła odwoła wszystkie).
            // Dawniej kasowane było wszystko od dziś: gdy szkoła opublikowała zastępstwa na
            // jutro w trakcie dzisiejszych lekcji, dzisiejsze znikały z planu.
            // Dzień, z którego parser nie odczytał wszystkich wpisów (np. nietypowy zapis klasy):
            // NIE kasujemy go - dotychczasowe wpisy zostają, odczytane są tylko dopisywane.
            // Dawniej taki dzień był czyszczony i poprawne wcześniej zastępstwa znikały.
            // Nieudane przypisanie wpisów bez klasy (np. błąd odczytu planu): ich dni jak niekompletne -
            // wcześniej przypisane zastępstwa zajęć łączonych nie znikają (i nie wracają jako "nowe").
            val incompleteDays = (page.incompleteDates + if (classlessFailed) page.classless.map { it.dateRaw } else emptyList())
                .mapNotNull { runCatching { LocalDate.parse(it, PL_DATE) }.getOrNull()?.toEpochDay() }.toSet() + classlessNoPlan
            if (incompleteDays.isNotEmpty()) {
                Log.w(TAG, "Niekompletnie odczytane dni ${page.incompleteDates} - zostawiam dotychczasowe wpisy")
            }
            db.withTransaction {
                val removed = mutableListOf<Substitution>()
                // Zastępowane są tylko dni pokazane na stronie. Dzień późniejszy niż na stronie zostaje: szkoła
                // sama wybiera dzień eksportu i powrót do wcześniejszej daty nie oznacza odwołania późniejszej
                // (dawniej był usuwany - uczeń tracił prawdziwe zastępstwa, także w kopii offline).
                val byDay = entities.groupBy { it.dateEpochDay }
                // Informacja szkoły: dzień ze strony dostaje jej obecny tekst - usunięty ze strony znika.
                val notices = page.notices.mapNotNull { (raw, notice) ->
                    runCatching { LocalDate.parse(raw, PL_DATE) }.getOrNull()?.toEpochDay()?.let { day ->
                        day to SchoolNoticeEntity(day, notice.text, notice.images.joinToString("\n"), notice.updated)
                    }
                }.toMap()
                val noticeDao = db.schoolNoticeDao()
                for (day in pageDays + notices.keys) {
                    val fresh = notices[day]
                    if (fresh == null) { if (noticeDao.get(day) != null) noticeDao.deleteForDay(day) }
                    else if (noticeDao.get(day) != fresh) noticeDao.upsert(fresh)
                }
                for (day in pageDays) {
                    val old = dao.getForRange(day, day)
                    val fresh = byDay[day].orEmpty()
                    if (day in incompleteDays) {
                        val oldById = old.associateBy { it.id }
                        // Poprawiony wpis (inna sala/zastępca = inne id) zastępuje poprzedni z tej samej
                        // lekcji - dawniej zostawały oba i plan mógł pokazać starą salę.
                        val freshIds = fresh.mapTo(HashSet()) { it.id }
                        val freshSlots = fresh.mapTo(HashSet(), ::slot)
                        // Wpis bez klasy, który teraz udało się przypisać (np. plan pobrał się później), też
                        // znika - inaczej zostałby obok przypisanego.
                        val freshLessons = fresh.mapTo(HashSet()) { it.lessonNumber to it.originalTeacher }
                        val replaced = old.filter { it.id !in freshIds && (slot(it) in freshSlots ||
                            (it.classShortName.isEmpty() && (it.lessonNumber to it.originalTeacher) in freshLessons)) }
                        if (replaced.isNotEmpty()) dao.deleteByIds(replaced.map { it.id })
                        // Bez planu wpis bez klasy nie dostał klasy, ale wcześniej przypisany zostaje - bez drugiej kopii bez klasy.
                        // Kopie z klasą z uwag szkoły się nie liczą - wpis bez klasy zostaje w bazie (zakładka pokazuje go
                        // innym klasom tylko jako możliwe zastępstwo, SubstitutionRelevance.unassignedShown).
                        val oldAssigned = old.filter { it.classShortName.isNotEmpty() && !it.id.endsWith(Substitution.FROM_NOTES_ID_SUFFIX) }
                            .mapTo(HashSet()) { it.lessonNumber to it.originalTeacher }
                        dao.upsertAll(fresh.filter { oldById[it.id] != it &&
                            !(it.classShortName.isEmpty() && (it.lessonNumber to it.originalTeacher) in oldAssigned) })
                    } else if (old.toSet() != fresh.toSet()) {
                        removed += SubstitutionChanges.withdrawn(
                            old.map(SubstitutionMapper::toDomain), fresh.map(SubstitutionMapper::toDomain),
                            old.mapTo(HashSet()) { it.id }
                        )
                        dao.deleteForDay(day)
                        dao.upsertAll(fresh)
                    }
                }
                // Android może zakończyć proces tuż po zapisie planu. Zachowaj też niewysłane wycofania.
                if (removed.isNotEmpty()) {
                    val pending = (pendingWithdrawals() + removed).distinctBy { it.id }
                    val rows = JSONArray()
                    for (sub in pending) {
                        rows.put(JSONArray().put(sub.id).put(sub.date.toEpochDay()).put(sub.lessonNumber)
                            .put(sub.classShortName).put(sub.groupNumber ?: 0).put(sub.originalTeacher))
                    }
                    saveWithdrawals(rows.toString())
                }
            }
            dao.deleteOlderThan(LocalDate.now(AppClock.schoolZone).minusDays(60).toEpochDay())
            db.schoolNoticeDao().deleteOlderThan(LocalDate.now(AppClock.schoolZone).minusDays(60).toEpochDay())
            if (page.incompleteDates.isNotEmpty()) throw IncompleteSchoolDataException()
        }
    }

    private suspend fun saveWithdrawals(message: String?) {
        db.syncStateDao().upsert(SyncStateEntity(WITHDRAWALS, Instant.now().epochSecond, "ok", message))
    }

    override suspend fun acknowledgeWithdrawals() = saveWithdrawals(null)

    override suspend fun pendingWithdrawals(): List<Substitution> {
        val raw = db.syncStateDao().get(WITHDRAWALS)?.message ?: return emptyList()
        val rows = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until rows.length()).mapNotNull { i ->
            runCatching {
                val row = rows.getJSONArray(i)
                Substitution(id = row.getString(0), date = LocalDate.ofEpochDay(row.getLong(1)),
                    lessonNumber = row.getInt(2), classShortName = row.getString(3),
                    groupNumber = row.getInt(4).takeIf { it != 0 }, originalTeacher = row.getString(5),
                    roomOrInfo = "", substituteTeacher = null, notes = null)
            }.getOrNull()
        }
    }

    /**
     * Wpisy bez klasy dopasowane do lekcji zapisanego planu (ten sam dzień, numer i nauczyciel grupy).
     * Wynik: przypisane wpisy i dni bez zapisanego planu albo listy nauczycieli (nie dało się ich ocenić).
     */
    private suspend fun resolveClassless(entries: List<SubstitutionDto>):
        Pair<List<SubstitutionDto>, Set<Long>> {
        val days = entries.mapNotNull { runCatching { LocalDate.parse(it.dateRaw, PL_DATE) }.getOrNull()?.toEpochDay() }
        if (days.isEmpty()) return emptyList<SubstitutionDto>() to emptySet()
        val lessonDao = db.lessonDao()
        fun monday(day: Long) = LocalDate.ofEpochDay(day).with(DayOfWeek.MONDAY).toEpochDay()
        val around = lessonDao.classIds().flatMap { lessonDao.getForRange(it, monday(days.min()) - 7, monday(days.max()) + 6) }
        val lessons = around.filter { it.dateEpochDay in days.min()..days.max() }
        val teachers = db.teacherDao().getAll().associate { it.code to it.fullName }
        // Plan zapisuje się całymi tygodniami, a pierwszy tydzień czasem dopiero od dnia, od którego plan obowiązuje.
        // Dzień bez lekcji w zapisanym tygodniu to dzień wolny klasy, a nie brak planu - dawniej zastępstwa odwołane
        // przez szkołę zostawały w takim dniu na stałe.
        val planDays = around.mapTo(TreeSet()) { it.dateEpochDay }
        fun planSaved(day: Long) = planDays.subSet(monday(day), monday(day) + 7).isNotEmpty() &&
            planDays.subSet(monday(day) - 7, day + 1).isNotEmpty()
        fun day(dto: SubstitutionDto) =
            runCatching { LocalDate.parse(dto.dateRaw, PL_DATE) }.getOrNull()?.toEpochDay()
        // Dni z wpisem, którego nie dało się przypisać, a brak planu albo listy nauczycieli mógł być
        // przyczyną. Inne dni zastępowane normalnie (odwołane zastępstwa znikają).
        fun noPlan(unresolved: List<SubstitutionDto>): Set<Long> =
            unresolved.mapNotNullTo(HashSet()) { e -> day(e)?.takeIf { teachers.isEmpty() || !planSaved(it) } }
        fun key(dto: SubstitutionDto) = dto.copy(classShortName = "", groupNumber = null)
        val byClassPlan = if (lessons.isEmpty()) emptyList() else resolveByClassPlans(entries, lessons, teachers)
        val assignedByClassPlan = byClassPlan.mapTo(HashSet(), ::key)
        val byTeacherPlan = teacherPlanAssignments(entries.filter { key(it) !in assignedByClassPlan })
        val resolved = byClassPlan + byTeacherPlan
        Log.i(TAG, "Zastępstwa bez klasy: ${entries.size}, przypisane: ${byClassPlan.size} z planów klas, ${byTeacherPlan.size} z planów nauczycieli")
        val assigned = resolved.mapTo(HashSet(), ::key)
        return resolved to noPlan(entries.filter { key(it) !in assigned })
    }

    private suspend fun resolveByClassPlans(entries: List<SubstitutionDto>, lessons: List<LessonEntity>,
        teachers: Map<String, String>): List<SubstitutionDto> {
        val groups = db.lessonGroupDao().getForLessons(lessons.map { it.id }).groupBy { it.lessonId }
        val slots = lessons.flatMap { lesson ->
            val dateRaw = LocalDate.ofEpochDay(lesson.dateEpochDay).format(PL_DATE)
            val classShort = ClassNames.shortName(lesson.className)
            groups[lesson.id].orEmpty().map { g ->
                ClasslessSubstitutions.Slot(dateRaw, lesson.number, classShort, g.subject,
                    g.teacherCode?.let(teachers::get) ?: g.teacherFullName, g.classRef)
            }
        }
        return ClasslessSubstitutions.resolve(entries, slots, teachers.values)
    }

    /**
     * Wpisy bez klasy przypisane według planu nieobecnego nauczyciela (ClasslessSubstitutions.fromTeacherPlan). Plan z
     * pamięci podręcznej planów (doba) albo pobrany; bez niego wpis zostaje bez klasy. Nauczyciel tylko jednoznaczny
     * (nazwisko i inicjał imienia).
     */
    private suspend fun teacherPlanAssignments(unresolved: List<SubstitutionDto>): List<SubstitutionDto> {
        val schedules = schedules ?: return emptyList()
        if (unresolved.isEmpty()) return emptyList()
        val teachers = db.teacherDao().getAll()
        val unavailable = mutableSetOf<String>()
        val plans = unresolved.map { it.originalTeacher }.distinct().associateWith { name ->
            val id = teachers.filter { ClasslessSubstitutions.teacherMatches(name, it.fullName) }.singleOrNull()
                ?.url?.substringAfterLast('/')?.removeSuffix(".html") ?: return@associateWith null
            runCatchingCancellable { schedules.get(id).schedule }
                .onFailure {
                    unavailable += name
                    Log.w(TAG, "Plan nauczyciela $id niedostępny", it)
                }.getOrNull()
        }
        // Tylko przy awarii pobrania. Jeśli wpis nadal jest na stronie, zachowaj jego przypisanie
        // z bazy. Nie przywracaj innych lekcji usuniętych przez szkołę ani kopii z uwag.
        val retained = unresolved.filter { it.originalTeacher in unavailable }.groupBy { it.dateRaw }
            .flatMap { (raw, entries) ->
                val day = runCatching { LocalDate.parse(raw, PL_DATE).toEpochDay() }.getOrNull()
                    ?: return@flatMap emptyList()
                val saved = dao.getForRange(day, day).filter {
                    it.classShortName.isNotBlank() && !it.id.endsWith(Substitution.FROM_NOTES_ID_SUFFIX)
                }
                entries.flatMap { entry ->
                    saved.filter { it.lessonNumber == entry.lessonNumber && it.originalTeacher == entry.originalTeacher }
                        .map { entry.copy(classShortName = it.classShortName, groupNumber = it.groupNumber) }
                }
            }
        if (plans.values.all { it == null }) return retained
        val known = db.schoolClassDao().getAll().mapTo(HashSet()) { it.shortName }
        return retained + ClasslessSubstitutions.fromTeacherPlan(unresolved, known) { entry ->
            val day = runCatching { LocalDate.parse(entry.dateRaw, PL_DATE) }.getOrNull() ?: return@fromTeacherPlan emptyList()
            plans[entry.originalTeacher]?.lessons.orEmpty().filter { it.day == day.dayOfWeek.value && it.number == entry.lessonNumber }
        }
    }

    /**
     * Wpisy bez klasy z klasą w uwagach szkoły (ClasslessSubstitutions.fromNotes). Klasy - z listy szkoły; dla klasy
     * z zapisanym planem tylko wtedy, gdy ma tego dnia lekcję o tym numerze (inaczej uwagi mogły dotyczyć innej klasy).
     */
    private suspend fun notesAssignments(unassigned: List<SubstitutionDto>):
        List<SubstitutionDto> {
        if (unassigned.all { it.notes.isNullOrBlank() }) return emptyList()
        val classes = db.schoolClassDao().getAll()
        val idByShort = classes.associate { it.shortName.uppercase() to it.id }
        val days = unassigned.mapNotNull { runCatching { LocalDate.parse(it.dateRaw, PL_DATE) }.getOrNull()?.toEpochDay() }
        if (days.isEmpty()) return emptyList()
        val lessonDao = db.lessonDao()
        val lessonsByClass = lessonDao.classIds().associateWith { id ->
            lessonDao.getForRange(id, days.min(), days.max()).mapTo(HashSet()) { it.dateEpochDay to it.number }
        }
        return ClasslessSubstitutions.fromNotes(unassigned, classes.mapTo(HashSet()) { it.shortName }) { dateRaw, number, short ->
            val lessons = idByShort[short.uppercase()]?.let { lessonsByClass[it] }
            val day = runCatching { LocalDate.parse(dateRaw, PL_DATE) }.getOrNull()?.toEpochDay()
            if (lessons == null || day == null) null else (day to number) in lessons
        }
    }

    /** Ta sama lekcja tego samego nieobecnego nauczyciela - jeden wpis na stronie szkoły. */
    private fun slot(e: SubstitutionEntity) =
        listOf(e.lessonNumber, e.classShortName.uppercase(), e.groupNumber ?: 0, e.originalTeacher)

    override suspend fun deleteSimulated(): Int = withContext(Dispatchers.IO) { dao.deleteDevEntries() }

    override fun observeNotices(day: LocalDate): Flow<Map<LocalDate, SchoolNotice>> =
        db.schoolNoticeDao().observeFrom(day.toEpochDay())
            .map { list -> list.associate { e ->
                LocalDate.ofEpochDay(e.dateEpochDay) to SchoolNotice(
                    // Zapis z 1.0.1 mógł zawierać linie publikacji w treści - czyszczone przy odczycie.
                    e.text.lines().filterNot(ZastepstwaParser::isPublicationLine)
                        .joinToString("\n").trim(),
                    e.images.lines().filter { it.isNotBlank() }, e.updated)
            } }
            .combine(noticeAudience()) { notices, (short, known) ->
                notices.mapValues { (_, notice) ->
                    SchoolNotices.forClass(notice, short) { line -> ClasslessSubstitutions.classesInNotes(line, known) }
                }
            }
            .distinctUntilChanged()

    /** Klasa ucznia i lista klas szkoły - komu pokazać linie informacji szkoły z klasą. */
    private fun noticeAudience(): Flow<Pair<String?, Set<String>>> {
        val settings = settings ?: return flowOf(null to emptySet())
        return combine(settings.selectedClassId, db.schoolClassDao().observeAll()) { id, classes ->
            classes.firstOrNull { it.id == id }?.shortName to classes.mapTo(HashSet()) { it.shortName }
        }.distinctUntilChanged()
    }

    override fun observeForDay(day: LocalDate): Flow<List<Substitution>> =
        dao.observeForDay(day.toEpochDay()).map { it.map(SubstitutionMapper::toDomain) }

    override fun observeFrom(day: LocalDate): Flow<List<Substitution>> =
        dao.observeFromDay(day.toEpochDay()).map { it.map(SubstitutionMapper::toDomain) }.flowOn(Dispatchers.Default)

    override suspend fun getForClassAndDay(classShortName: String, day: LocalDate): List<Substitution> =
        withContext(Dispatchers.IO) {
            dao.getForClassAndDay(classShortName, day.toEpochDay()).map(SubstitutionMapper::toDomain)
        }

    override suspend fun getAllFrom(day: LocalDate): List<Substitution> =
        withContext(Dispatchers.IO) {
            dao.getFromDay(day.toEpochDay()).map(SubstitutionMapper::toDomain)
        }

    override suspend fun upsertOne(sub: Substitution) = withContext(Dispatchers.IO) {
        dao.upsertAll(listOf(SubstitutionEntity(
            id = sub.id,
            dateEpochDay = sub.date.toEpochDay(),
            lessonNumber = sub.lessonNumber,
            classShortName = sub.classShortName,
            groupNumber = sub.groupNumber,
            roomOrInfo = sub.roomOrInfo,
            substituteTeacher = sub.substituteTeacher,
            notes = sub.notes,
            originalTeacher = sub.originalTeacher,
            originalSubject = sub.originalSubject
        )))
    }

    companion object {
        private const val WITHDRAWALS = "pending_withdrawals_v1"
        private const val TAG = "SubstitutionsRepositoryImpl"
        private val PL_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    }
}
