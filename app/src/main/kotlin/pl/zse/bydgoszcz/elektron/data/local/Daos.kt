package pl.zse.bydgoszcz.elektron.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SchoolClassDao {
    @Query("SELECT * FROM school_classes ORDER BY id")
    fun observeAll(): Flow<List<SchoolClassEntity>>

    @Query("SELECT * FROM school_classes ORDER BY id")
    suspend fun getAll(): List<SchoolClassEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SchoolClassEntity>)

    @Query("DELETE FROM school_classes")
    suspend fun clear()

    /** Klasy, których nie ma już na liście szkoły (np. absolwenci po nowym roku szkolnym). */
    @Query("DELETE FROM school_classes WHERE id NOT IN (:keep)")
    suspend fun deleteExcept(keep: List<String>)
}

@Dao
interface TeacherDao {
    @Query("SELECT * FROM teachers")
    suspend fun getAll(): List<TeacherEntity>

    @Query("SELECT * FROM teachers ORDER BY fullName")
    fun observeAll(): Flow<List<TeacherEntity>>

    @Query("SELECT * FROM teachers WHERE code IN (:codes)")
    suspend fun getByCodes(codes: List<String>): List<TeacherEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TeacherEntity>)

    @Query("DELETE FROM teachers")
    suspend fun clear()

    @Query("DELETE FROM teachers WHERE code NOT IN (:keep)")
    suspend fun deleteExcept(keep: List<String>)
}

@Dao
interface RoomDao {
    @Query("SELECT * FROM rooms")
    suspend fun getAll(): List<RoomEntity>

    @Query("SELECT * FROM rooms ORDER BY name")
    fun observeAll(): Flow<List<RoomEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<RoomEntity>)

    @Query("DELETE FROM rooms")
    suspend fun clear()

    @Query("DELETE FROM rooms WHERE id NOT IN (:keep)")
    suspend fun deleteExcept(keep: List<String>)
}

/** Jeden odczyt i wspólna obserwacja trzech tabel. LEFT JOIN zachowuje lekcje bez nauczyciela lub grup. */
data class TimetableRow(
    @Embedded val lesson: LessonEntity,
    @Embedded val group: LessonGroupEntity?,
    val currentName: String?
)

private const val PLAN = """
    SELECT l.*, g.*, t.fullName AS currentName FROM lessons l
    LEFT JOIN lesson_groups g ON g.lessonId = l.id
    LEFT JOIN teachers t ON t.code = g.teacherCode
    WHERE l.dateEpochDay BETWEEN :fromDay AND :toDay
"""
private const val CLASS_PLAN = PLAN + " AND l.classId = :classId ORDER BY l.dateEpochDay, l.number, g.sortOrder"

@Dao
interface LessonDao {
    @Query(CLASS_PLAN)
    fun observePlan(classId: String, fromDay: Long, toDay: Long): Flow<List<TimetableRow>>

    @Query(PLAN + " ORDER BY l.dateEpochDay, l.classId, l.number, g.sortOrder")
    fun observeAllPlans(fromDay: Long, toDay: Long): Flow<List<TimetableRow>>

    @Query(CLASS_PLAN)
    suspend fun getPlan(classId: String, fromDay: Long, toDay: Long): List<TimetableRow>

    @Query("SELECT * FROM lessons WHERE classId = :classId AND dateEpochDay BETWEEN :fromDay AND :toDay ORDER BY dateEpochDay, number")
    suspend fun getForRange(classId: String, fromDay: Long, toDay: Long): List<LessonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LessonEntity>)

    @Query("DELETE FROM lessons WHERE classId = :classId AND dateEpochDay BETWEEN :fromDay AND :toDay")
    suspend fun deleteForRange(classId: String, fromDay: Long, toDay: Long)

    /** Stare tygodnie planu (grupy lekcji usuwają się kaskadowo — FK CASCADE). */
    @Query("DELETE FROM lessons WHERE dateEpochDay < :beforeDay")
    suspend fun deleteOlderThan(beforeDay: Long)

    @Query("DELETE FROM lessons WHERE classId = :classId")
    suspend fun deleteForClass(classId: String)

    @Query("SELECT COUNT(*) FROM lessons WHERE classId = :classId AND dateEpochDay BETWEEN :fromDay AND :toDay")
    suspend fun countForRange(classId: String, fromDay: Long, toDay: Long): Int

    @Query("SELECT DISTINCT classId FROM lessons")
    suspend fun classIds(): List<String>
}

@Dao
interface LessonGroupDao {
    @Query("SELECT * FROM lesson_groups WHERE lessonId IN (:lessonIds) ORDER BY lessonId, sortOrder")
    fun observeForLessons(lessonIds: List<String>): Flow<List<LessonGroupEntity>>

    @Query("SELECT * FROM lesson_groups WHERE lessonId IN (:lessonIds) ORDER BY lessonId, sortOrder")
    suspend fun getForLessonsBatch(lessonIds: List<String>): List<LessonGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LessonGroupEntity>)

    @Query("DELETE FROM lesson_groups WHERE lessonId IN (:lessonIds)")
    suspend fun deleteForLessons(lessonIds: List<String>)
}

@Dao
interface SubstitutionDao {
    @Query("SELECT * FROM substitutions WHERE dateEpochDay = :day ORDER BY lessonNumber, classShortName")
    fun observeForDay(day: Long): Flow<List<SubstitutionEntity>>

    @Query("SELECT * FROM substitutions WHERE dateEpochDay >= :fromDay ORDER BY dateEpochDay, lessonNumber, classShortName")
    fun observeFromDay(fromDay: Long): Flow<List<SubstitutionEntity>>

    @Query("SELECT * FROM substitutions WHERE classShortName = :classShortName AND dateEpochDay = :day ORDER BY lessonNumber")
    suspend fun getForClassAndDay(classShortName: String, day: Long): List<SubstitutionEntity>

    @Query("SELECT * FROM substitutions WHERE dateEpochDay >= :fromDay ORDER BY dateEpochDay, lessonNumber")
    suspend fun getFromDay(fromDay: Long): List<SubstitutionEntity>

    @Query("SELECT * FROM substitutions WHERE dateEpochDay BETWEEN :fromDay AND :toDay ORDER BY dateEpochDay, lessonNumber")
    suspend fun getForRange(fromDay: Long, toDay: Long): List<SubstitutionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SubstitutionEntity>)

    /** Symulowane zastępstwa z trybu dewelopera (id "dev|..."). */
    @Query("DELETE FROM substitutions WHERE substr(id, 1, 4) = 'dev|'")
    suspend fun deleteDevEntries(): Int

    /** Jeden dzień - zastępowany świeżym kompletem z tej samej strony. */
    @Query("DELETE FROM substitutions WHERE dateEpochDay = :day")
    suspend fun deleteForDay(day: Long)

    @Query("DELETE FROM substitutions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)


    @Query("DELETE FROM substitutions WHERE dateEpochDay < :beforeDay")
    suspend fun deleteOlderThan(beforeDay: Long)

    @Query("DELETE FROM substitutions WHERE dateEpochDay >= :fromDay")
    suspend fun deleteFromDay(fromDay: Long)

    @Query("SELECT * FROM substitutions WHERE dateEpochDay BETWEEN :fromDay AND :toDay ORDER BY dateEpochDay, lessonNumber")
    fun observeForRange(fromDay: Long, toDay: Long): Flow<List<SubstitutionEntity>>
}

@Dao
interface SchoolNoticeDao {
    @Query("SELECT * FROM school_notices WHERE dateEpochDay >= :fromDay ORDER BY dateEpochDay")
    fun observeFrom(fromDay: Long): Flow<List<SchoolNoticeEntity>>

    @Query("SELECT * FROM school_notices WHERE dateEpochDay = :day LIMIT 1")
    suspend fun get(day: Long): SchoolNoticeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(notice: SchoolNoticeEntity)

    @Query("DELETE FROM school_notices WHERE dateEpochDay = :day")
    suspend fun deleteForDay(day: Long)

    @Query("DELETE FROM school_notices WHERE dateEpochDay < :beforeDay")
    suspend fun deleteOlderThan(beforeDay: Long)
}

/** Wartość fullHtml na liście ogłoszeń: treść jest zapisana, ale nie jest wczytywana. */
const val SAVED_CONTENT_MARKER = "saved"

@Dao
interface AnnouncementDao {
    @Query("SELECT * FROM announcements WHERE isFavorite = 1")
    suspend fun getFavorites(): List<AnnouncementEntity>

    /**
     * Lista bez treści artykułów (lżejsza). W polu fullHtml tylko znacznik [SAVED_CONTENT_MARKER],
     * gdy treść jest zapisana - lista offline pokazuje wtedy wpis (dawniej NULL dla wszystkich).
     */
    @Query("SELECT id, title, url, publishedAtEpochSeconds, excerpt, coverImageUrl, " +
        "CASE WHEN fullHtml IS NULL OR fullHtml = '' THEN NULL ELSE '$SAVED_CONTENT_MARKER' END AS fullHtml, " +
        "isRead, source, isFavorite FROM announcements ORDER BY publishedAtEpochSeconds DESC")
    fun observeAll(): Flow<List<AnnouncementEntity>>

    @Query("SELECT MAX(publishedAtEpochSeconds) FROM announcements")
    suspend fun newestEpochSeconds(): Long?

    @Query("SELECT id, title, url, publishedAtEpochSeconds, excerpt, coverImageUrl, NULL AS fullHtml, isRead, source, isFavorite FROM announcements ORDER BY publishedAtEpochSeconds DESC LIMIT :limit")
    fun observeLatest(limit: Int): Flow<List<AnnouncementEntity>>

    @Query("SELECT * FROM announcements WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AnnouncementEntity?

    @Query("SELECT * FROM announcements WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<AnnouncementEntity?>

    @Query("UPDATE announcements SET isFavorite = NOT isFavorite WHERE id = :id")
    suspend fun toggleFavorite(id: String)

    @Query("UPDATE announcements SET isFavorite = 0 WHERE isFavorite = 1")
    suspend fun clearFavorites(): Int

    @Query("UPDATE announcements SET fullHtml = :html WHERE id = :id")
    suspend fun updateArticle(id: String, html: String)

    @Query("SELECT * FROM announcements WHERE id IN (:ids)")
    suspend fun getByIdsBatch(ids: List<String>): List<AnnouncementEntity>

    // W archiwum URL jest także identyfikatorem. RSS może mieć ten sam identyfikator
    // i inny adres po zmianie odnośnika. Nie nadpisuj wtedy zapisanego artykułu.
    @Query("SELECT url FROM announcements WHERE url IN (:urls) UNION SELECT id FROM announcements WHERE id IN (:urls)")
    suspend fun existingArchiveKeysBatch(urls: List<String>): List<String>

    @Query("SELECT COUNT(*) FROM announcements")
    suspend fun count(): Int

    @Query("SELECT MIN(publishedAtEpochSeconds) FROM announcements")
    suspend fun oldestEpochSeconds(): Long?

    /** Sprzątanie po usuniętym panelu dewelopera (symulowane ogłoszenia "dev_ann_..."). */
    @Query("DELETE FROM announcements WHERE substr(id, 1, 8) = 'dev_ann_'")
    suspend fun deleteDevEntries(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AnnouncementEntity>)

    @Query("DELETE FROM announcements WHERE publishedAtEpochSeconds < :beforeEpochSeconds AND isFavorite = 0")
    suspend fun deleteOlderThan(beforeEpochSeconds: Long)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY createdAtEpochSeconds DESC")
    fun observeAll(): Flow<List<NotificationItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: NotificationItemEntity)

    @Query("UPDATE notifications SET readAtEpochSeconds = :readAt WHERE id = :id")
    suspend fun markRead(id: String, readAt: Long)

    @Query("SELECT COUNT(*) FROM notifications WHERE readAtEpochSeconds IS NULL")
    fun observeUnreadCount(): Flow<Int>

    @Query("DELETE FROM notifications WHERE createdAtEpochSeconds < :beforeEpochSeconds")
    suspend fun deleteOlderThan(beforeEpochSeconds: Long)

    @Query("UPDATE notifications SET readAtEpochSeconds = :readAt WHERE readAtEpochSeconds IS NULL")
    suspend fun markAllRead(readAt: Long)
}

@Dao
interface SyncStateDao {
    @Query("SELECT * FROM sync_state WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): SyncStateEntity?

    @Query("SELECT * FROM sync_state WHERE `key` = :key LIMIT 1")
    fun observe(key: String): Flow<SyncStateEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: SyncStateEntity)

    // Wyłącznie dla znaczników, w których liczy się treść, a nie czas odświeżenia.
    // Jeden warunkowy zapis działa też na SQLite z Androida 8.
    @Query("""
        INSERT OR REPLACE INTO sync_state (`key`, lastSyncEpochSeconds, status, message)
        SELECT :key, :now, 'ok', :message
        WHERE NOT EXISTS (
            SELECT 1 FROM sync_state WHERE `key` = :key AND status = 'ok' AND message = :message
        )
    """)
    suspend fun putMarkerIfChanged(key: String, now: Long, message: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<SyncStateEntity>)
}

/**
 * Grupy lekcji partiami: SQLite do Androida 11 przyjmuje najwyżej 999 parametrów, a eksport "do końca roku szkolnego"
 * po przejrzeniu wielu tygodni pytał o ponad 999 lekcji naraz ("too many SQL variables").
 */
suspend fun LessonGroupDao.getForLessons(lessonIds: List<String>): List<LessonGroupEntity> =
    if (lessonIds.size <= SQL_BATCH) getForLessonsBatch(lessonIds) else lessonIds.chunked(SQL_BATCH).flatMap { getForLessonsBatch(it) }

suspend fun AnnouncementDao.getByIds(ids: List<String>): List<AnnouncementEntity> =
    ids.distinct().chunked(SQL_BATCH).flatMap { getByIdsBatch(it) }

// Dwa wystąpienia listy w zapytaniu, łącznie poniżej limitu 999 parametrów.
suspend fun AnnouncementDao.existingArchiveKeys(urls: List<String>): Set<String> =
    urls.distinct().chunked(SQL_BATCH / 2).flatMapTo(HashSet()) { existingArchiveKeysBatch(it) }

private const val SQL_BATCH = 500
