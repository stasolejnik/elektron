package pl.zse.bydgoszcz.elektron.data.repository

import pl.zse.bydgoszcz.elektron.domain.model.TeacherAliases
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.LocalDate
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.AccentColor
import java.time.LocalTime
import pl.zse.bydgoszcz.elektron.domain.model.ReminderMode
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook
import pl.zse.bydgoszcz.elektron.domain.model.QuietHours
import pl.zse.bydgoszcz.elektron.domain.model.ReminderSettings
import pl.zse.bydgoszcz.elektron.domain.model.StartScreen
import pl.zse.bydgoszcz.elektron.domain.model.TimetableLook
import pl.zse.bydgoszcz.elektron.domain.model.UpdateChannel
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyles
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.delay
import java.io.IOException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.ThemeMode
import javax.inject.Inject
import javax.inject.Singleton
import pl.zse.bydgoszcz.elektron.domain.model.BaseLook
import pl.zse.bydgoszcz.elektron.domain.model.LookSetting
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionColor
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting

// Uszkodzony plik ustawień (np. przerwany zapis) - zaczynamy od domyślnych zamiast wysypywać
// każdy ekran, widżet i worker czytający ustawienia.
private val Context.elektronSettings: DataStore<Preferences> by preferencesDataStore(
    name = "elektron_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { e ->
        Log.w("SettingsRepository", "Uszkodzony plik ustawień - przywracam domyślne", e)
        emptyPreferences()
    }
)

@Singleton
class SettingsRepositoryImpl internal constructor(
    private val store: DataStore<Preferences>
) : SettingsRepository {

    @Inject constructor(@ApplicationContext context: Context) : this(context.elektronSettings)

    /**
     * Zapis ustawień odporny na błąd pliku (np. brak miejsca na dysku): dawniej IOException
     * z DataStore jest przekazywany wywołującemu. UI zachowuje poprzedni wybór i pokazuje
     * komunikat; nie wolno przedstawiać nieudanego zapisu jako sukcesu.
     */
    private suspend fun safeEdit(transform: suspend (MutablePreferences) -> Unit) {
        store.edit(transform)
    }

    private object Keys {
        val SELECTED_CLASS_ID = stringPreferencesKey("selected_class_id")
        val SELECTED_CLASS_NAME = stringPreferencesKey("selected_class_name")
        val CLASS_LIST_CHANGED_FROM = stringPreferencesKey("class_list_changed_from")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        // Nowy klucz (0.5.0): stary "dynamic_color" miał domyślnie true z czasów, gdy opcja
        // była nieaktywna — podpięcie go zmieniłoby wszystkim wygląd bez pytania.
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_v2")
        val HIDDEN_LESSONS = stringSetPreferencesKey("hidden_lessons")
        val DAYS_OFF = stringSetPreferencesKey("personal_days_off")
        val NOTIF_SUBSTITUTIONS = booleanPreferencesKey("notif_substitutions")
        val NOTIF_UNASSIGNED = booleanPreferencesKey("notif_unassigned")
        val NOTIF_ANNOUNCEMENTS = booleanPreferencesKey("notif_announcements")
        val SHOW_NEXT_LESSON = booleanPreferencesKey("show_next_lesson")
        val SHOW_SUBSTITUTIONS = booleanPreferencesKey("show_substitutions")
        val SHOW_ANNOUNCEMENTS = booleanPreferencesKey("show_announcements")
        val SMART_START = booleanPreferencesKey("smart_start")
        val START_SCREEN = stringPreferencesKey("start_screen")
        val REMINDER_MODE = stringPreferencesKey("reminder_mode")
        val REMINDER_MINUTES = intPreferencesKey("reminder_minutes")
        val QUIET_ENABLED = booleanPreferencesKey("quiet_enabled")
        val QUIET_FROM = intPreferencesKey("quiet_from_min")
        val QUIET_TO = intPreferencesKey("quiet_to_min")
        val ACCENT = stringPreferencesKey("accent_color")
        val ACCENT_CUSTOM = longPreferencesKey("accent_custom")
        val SUBSTITUTION_COLOR = stringPreferencesKey("substitution_color")
        val SUBSTITUTION_CUSTOM = longPreferencesKey("substitution_custom")
        val LOOK = stringPreferencesKey("base_look")
        val LOOK_HUE = floatPreferencesKey("base_look_hue")
        val LOOK_TINT = floatPreferencesKey("base_look_tint")
        val WIDGET_OPACITY = intPreferencesKey("widget_opacity")
        val WIDGET_TEACHER = booleanPreferencesKey("widget_show_teacher")
        val WIDGET_DETAILS = booleanPreferencesKey("widget_open_lesson_details")
        val WIDGET_ROOM = booleanPreferencesKey("widget_show_room")
        val TEACHER_ALIASES = stringPreferencesKey("teacher_aliases")
        val SUBJECT_STYLES = stringPreferencesKey("subject_styles")
        val LOOK_WEEK = booleanPreferencesKey("timetable_week_view")
        val LOOK_ROOM = booleanPreferencesKey("timetable_show_room")
        val LOOK_TEACHER = booleanPreferencesKey("timetable_show_teacher")
        val LAST_SEEN_VERSION = intPreferencesKey("last_seen_version_code")
        val UPDATE_CHANNEL = stringPreferencesKey("update_channel")
        val GROUPS_CONFIGURED_FOR = stringPreferencesKey("groups_configured_for")
        val LIVE_ENABLED = booleanPreferencesKey("live_notifications")
        val SHOW_DAY_END = booleanPreferencesKey("show_day_end")
        val SHOW_FOLLOWING_LESSON = booleanPreferencesKey("show_following_lesson")
        val NOTIFY_UPDATES = booleanPreferencesKey("notify_updates")
        val NOTIFY_NOTICES = booleanPreferencesKey("notify_notices")
        val SHOW_NOTICES = booleanPreferencesKey("show_notices")
        val SHOW_HINTS = booleanPreferencesKey("show_hints")
        val GLASS_THEME = booleanPreferencesKey("glass_theme")
        val GLASS_TRANSPARENCY = intPreferencesKey("glass_transparency")
        val LIVE_HIDDEN_DAY = longPreferencesKey("live_hidden_day")
        val TOUR_PENDING = booleanPreferencesKey("tour_pending")
        fun groups(classId: String) = stringPreferencesKey("groups_$classId")
    }

    // Nie resetuj wyboru klasy przy chwilowym błędzie. Po trzech próbach udostępnij
    // domyślne ustawienia, ale nadal oczekuj na odzyskanie pliku.
    private val prefs: Flow<Preferences> = store.data.retryWhen { cause, attempt ->
        if (cause !is IOException) return@retryWhen false
        if (attempt == 2L) emit(emptyPreferences())
        delay(250L shl attempt.coerceAtMost(6).toInt())
        true
    }

    // distinctUntilChanged: każdy zapis DOWOLNEGO ustawienia emituje nowe Preferences - bez tego
    // klasa "zmieniała się" przy każdym przełączniku i restartowała łańcuchy flatMapLatest
    // (ponowne zapytania do bazy na Starcie i w Planie).
    override val selectedClassId: Flow<String?> = prefs.map { it[Keys.SELECTED_CLASS_ID] }.distinctUntilChanged()
    override suspend fun setSelectedClassId(id: String) {
        safeEdit { it[Keys.SELECTED_CLASS_ID] = id }
    }
    override suspend fun clearSelectedClass() {
        safeEdit { it.remove(Keys.SELECTED_CLASS_ID); it.remove(Keys.SELECTED_CLASS_NAME) }
    }
    override val selectedClassName: Flow<String?> = prefs.map { it[Keys.SELECTED_CLASS_NAME] }.distinctUntilChanged()
    override suspend fun setSelectedClassName(name: String?) {
        safeEdit { if (name == null) it.remove(Keys.SELECTED_CLASS_NAME) else it[Keys.SELECTED_CLASS_NAME] = name }
    }
    override val classListChangedFrom: Flow<String?> = prefs.map { it[Keys.CLASS_LIST_CHANGED_FROM] }.distinctUntilChanged()
    override suspend fun setClassListChangedFrom(name: String?) {
        safeEdit { if (name == null) it.remove(Keys.CLASS_LIST_CHANGED_FROM) else it[Keys.CLASS_LIST_CHANGED_FROM] = name }
    }

    override val themeMode: Flow<ThemeMode> = prefs.map {
        runCatching { ThemeMode.valueOf(it[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
    }.distinctUntilChanged()
    override suspend fun setThemeMode(mode: ThemeMode) {
        safeEdit { it[Keys.THEME_MODE] = mode.name }
    }

    override val dynamicColor: Flow<Boolean> = prefs.map { it[Keys.DYNAMIC_COLOR] ?: false }.distinctUntilChanged()
    override suspend fun setDynamicColor(enabled: Boolean) {
        safeEdit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    override val daysOff: Flow<Set<LocalDate>> = prefs.map { p ->
        p[Keys.DAYS_OFF].orEmpty().mapNotNullTo(mutableSetOf<LocalDate>()) {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }.toSet()
    }.distinctUntilChanged()

    override suspend fun setDayOff(date: LocalDate, off: Boolean) = safeEdit { p ->
        val days = p[Keys.DAYS_OFF].orEmpty()
        p[Keys.DAYS_OFF] = if (off) days + date.toString() else days - date.toString()
    }

    override val hiddenLessonIds: Flow<Set<String>> =
        prefs.map { it[Keys.HIDDEN_LESSONS].orEmpty() }.distinctUntilChanged()

    override suspend fun setLessonHidden(id: String, hidden: Boolean) = safeEdit { p ->
        val ids = p[Keys.HIDDEN_LESSONS].orEmpty()
        p[Keys.HIDDEN_LESSONS] = if (hidden) ids + id else ids - id
    }

    override val notificationsSubstitutions: Flow<Boolean> =
        prefs.map { it[Keys.NOTIF_SUBSTITUTIONS] ?: true }.distinctUntilChanged()
    override val notifyUnassigned: Flow<Boolean> =
        prefs.map { it[Keys.NOTIF_UNASSIGNED] == true }.distinctUntilChanged()
    override suspend fun setNotifyUnassigned(enabled: Boolean) {
        safeEdit { it[Keys.NOTIF_UNASSIGNED] = enabled }
    }
    override suspend fun setNotificationsSubstitutions(enabled: Boolean) {
        safeEdit { it[Keys.NOTIF_SUBSTITUTIONS] = enabled }
    }

    override val notificationsAnnouncements: Flow<Boolean> =
        prefs.map { it[Keys.NOTIF_ANNOUNCEMENTS] ?: false }.distinctUntilChanged()
    override suspend fun setNotificationsAnnouncements(enabled: Boolean) {
        safeEdit { it[Keys.NOTIF_ANNOUNCEMENTS] = enabled }
    }

    override val showNextLesson: Flow<Boolean> = prefs.map { it[Keys.SHOW_NEXT_LESSON] ?: true }.distinctUntilChanged()
    override suspend fun setShowNextLesson(enabled: Boolean) {
        safeEdit { it[Keys.SHOW_NEXT_LESSON] = enabled }
    }

    override val showSubstitutions: Flow<Boolean> = prefs.map { it[Keys.SHOW_SUBSTITUTIONS] ?: true }.distinctUntilChanged()
    override suspend fun setShowSubstitutions(enabled: Boolean) {
        safeEdit { it[Keys.SHOW_SUBSTITUTIONS] = enabled }
    }

    override val showAnnouncements: Flow<Boolean> = prefs.map { it[Keys.SHOW_ANNOUNCEMENTS] ?: true }.distinctUntilChanged()
    override suspend fun setShowAnnouncements(enabled: Boolean) {
        safeEdit { it[Keys.SHOW_ANNOUNCEMENTS] = enabled }
    }

    // Bez zapisanego wyboru: z dawnego przełącznika "Otwieraj plan w trakcie lekcji" (0.5).
    override val startScreen: Flow<StartScreen> = prefs.map {
        StartScreen.fromKey(it[Keys.START_SCREEN])
            ?: if (it[Keys.SMART_START] ?: true) StartScreen.SMART else StartScreen.DASHBOARD
    }.distinctUntilChanged()
    override suspend fun setStartScreen(screen: StartScreen) {
        safeEdit { it[Keys.START_SCREEN] = screen.key }
    }

    override val reminderSettings: Flow<ReminderSettings> = prefs.map {
        ReminderSettings(ReminderMode.fromKey(it[Keys.REMINDER_MODE]), it[Keys.REMINDER_MINUTES] ?: 10)
    }.distinctUntilChanged()
    override suspend fun setReminderSettings(value: ReminderSettings) {
        safeEdit {
            it[Keys.REMINDER_MODE] = value.mode.key
            it[Keys.REMINDER_MINUTES] = value.minutesBefore
        }
    }

    override val quietHours: Flow<QuietHours> = prefs.map {
        QuietHours(
            enabled = it[Keys.QUIET_ENABLED] ?: false,
            from = LocalTime.ofSecondOfDay(((it[Keys.QUIET_FROM] ?: (22 * 60)).coerceIn(0, 1439) * 60).toLong()),
            to = LocalTime.ofSecondOfDay(((it[Keys.QUIET_TO] ?: (7 * 60)).coerceIn(0, 1439) * 60).toLong())
        )
    }.distinctUntilChanged()
    override suspend fun setQuietHours(value: QuietHours) {
        safeEdit {
            it[Keys.QUIET_ENABLED] = value.enabled
            it[Keys.QUIET_FROM] = value.from.hour * 60 + value.from.minute
            it[Keys.QUIET_TO] = value.to.hour * 60 + value.to.minute
        }
    }

    override val accent: Flow<AccentSetting> = prefs.map {
        AccentSetting(AccentColor.fromKey(it[Keys.ACCENT]), it[Keys.ACCENT_CUSTOM] ?: AccentSetting.DEFAULT_CUSTOM,
            SubstitutionColor.fromKey(it[Keys.SUBSTITUTION_COLOR]),
            it[Keys.SUBSTITUTION_CUSTOM] ?: SubstitutionColor.DEFAULT_CUSTOM)
    }.distinctUntilChanged()
    override suspend fun setAccent(value: AccentSetting) {
        safeEdit {
            it[Keys.ACCENT] = value.color.key
            it[Keys.ACCENT_CUSTOM] = value.custom
            it[Keys.SUBSTITUTION_COLOR] = value.substitution.key
            it[Keys.SUBSTITUTION_CUSTOM] = value.substitutionCustom
        }
    }

    override val look: Flow<LookSetting> = prefs.map {
        LookSetting(BaseLook.fromKey(it[Keys.LOOK]),
            (it[Keys.LOOK_HUE] ?: LookSetting.DEFAULT_HUE).coerceIn(0f, 360f),
            (it[Keys.LOOK_TINT] ?: LookSetting.DEFAULT_TINT).coerceIn(0f, 1f))
    }.distinctUntilChanged()
    override suspend fun setLook(value: LookSetting) {
        safeEdit {
            it[Keys.LOOK] = value.look.key
            it[Keys.LOOK_HUE] = value.hue
            it[Keys.LOOK_TINT] = value.tint
        }
    }

    override val widgetLook: Flow<WidgetLook> = prefs.map {
        WidgetLook(
            opacity = (it[Keys.WIDGET_OPACITY] ?: 100).coerceIn(0, 100),
            showTeacher = it[Keys.WIDGET_TEACHER] ?: true,
            showRoom = it[Keys.WIDGET_ROOM] ?: true,
            openLessonDetails = it[Keys.WIDGET_DETAILS] ?: false
        )
    }.distinctUntilChanged()
    override suspend fun setWidgetLook(value: WidgetLook) {
        safeEdit {
            it[Keys.WIDGET_OPACITY] = value.opacity
            it[Keys.WIDGET_TEACHER] = value.showTeacher
            it[Keys.WIDGET_ROOM] = value.showRoom
            it[Keys.WIDGET_DETAILS] = value.openLessonDetails
        }
    }

    override val teacherAliases: Flow<TeacherAliases> =
        prefs.map { it[Keys.TEACHER_ALIASES] }.distinctUntilChanged().map { TeacherAliases(decodePairs(it)) }

    override suspend fun setTeacherAlias(teacher: String, name: String?) {
        require(teacher.isNotBlank() && teacher.none { it in "\t\r\n" })
        val cleaned = SubjectStyles.cleanName(name, teacher)
        safeEdit { prefs ->
            val current = decodePairs(prefs[Keys.TEACHER_ALIASES]).toMutableMap()
            if (cleaned == null) current.remove(teacher) else current[teacher] = cleaned
            if (current.isEmpty()) prefs.remove(Keys.TEACHER_ALIASES)
            else prefs[Keys.TEACHER_ALIASES] = encodePairs(current)
        }
    }

    override val subjectStyles: Flow<Map<String, SubjectStyle>> =
        prefs.map { it[Keys.SUBJECT_STYLES] }.distinctUntilChanged().map(SubjectStyles::decode)

    override suspend fun setSubjectStyle(subject: String, style: SubjectStyle) {
        safeEdit {
            val current = SubjectStyles.decode(it[Keys.SUBJECT_STYLES]).toMutableMap()
            if (style.isDefault) current.remove(subject) else current[subject] = style
            it[Keys.SUBJECT_STYLES] = SubjectStyles.encode(current)
        }
    }

    override val timetableLook: Flow<TimetableLook> = prefs.map {
        TimetableLook(
            weekView = it[Keys.LOOK_WEEK] ?: false,
            showRoom = it[Keys.LOOK_ROOM] ?: true,
            showTeacher = it[Keys.LOOK_TEACHER] ?: true
        )
    }.distinctUntilChanged()

    override suspend fun setTimetableLook(look: TimetableLook) {
        safeEdit {
            it[Keys.LOOK_WEEK] = look.weekView
            it[Keys.LOOK_ROOM] = look.showRoom
            it[Keys.LOOK_TEACHER] = look.showTeacher
        }
    }

    override val updateChannel: Flow<UpdateChannel> =
        prefs.map { UpdateChannel.fromKey(it[Keys.UPDATE_CHANNEL]) }.distinctUntilChanged()
    override suspend fun setUpdateChannel(channel: UpdateChannel) {
        safeEdit { it[Keys.UPDATE_CHANNEL] = channel.key }
    }

    override val notifyNotices: Flow<Boolean> = prefs.map { it[Keys.NOTIFY_NOTICES] ?: false }.distinctUntilChanged()
    override val showNotices: Flow<Boolean> = prefs.map { it[Keys.SHOW_NOTICES] ?: true }.distinctUntilChanged()
    override suspend fun setShowNotices(enabled: Boolean) {
        safeEdit { it[Keys.SHOW_NOTICES] = enabled }
    }
    override suspend fun setNotifyNotices(enabled: Boolean) {
        safeEdit { it[Keys.NOTIFY_NOTICES] = enabled }
    }
    override val showHints: Flow<Boolean> = prefs.map { it[Keys.SHOW_HINTS] ?: true }.distinctUntilChanged()
    override suspend fun setShowHints(enabled: Boolean) {
        safeEdit { it[Keys.SHOW_HINTS] = enabled }
    }

    override val glass: Flow<GlassSetting> = prefs.map {
        GlassSetting(it[Keys.GLASS_THEME] ?: false,
            (it[Keys.GLASS_TRANSPARENCY] ?: GlassSetting.DEFAULT_TRANSPARENCY).coerceIn(0, 100))
    }.distinctUntilChanged()
    override suspend fun setGlassEnabled(enabled: Boolean) {
        safeEdit { it[Keys.GLASS_THEME] = enabled }
    }
    override suspend fun setGlassTransparency(percent: Int) {
        safeEdit { it[Keys.GLASS_TRANSPARENCY] = percent.coerceIn(0, 100) }
    }

    override val notifyUpdates: Flow<Boolean> = prefs.map { it[Keys.NOTIFY_UPDATES] ?: false }.distinctUntilChanged()
    override suspend fun setNotifyUpdates(enabled: Boolean) {
        safeEdit { it[Keys.NOTIFY_UPDATES] = enabled }
    }

    override val showDayEnd: Flow<Boolean> = prefs.map { it[Keys.SHOW_DAY_END] ?: false }.distinctUntilChanged()
    override suspend fun setShowDayEnd(enabled: Boolean) {
        safeEdit { it[Keys.SHOW_DAY_END] = enabled }
    }

    override val showFollowingLesson: Flow<Boolean> = prefs.map { it[Keys.SHOW_FOLLOWING_LESSON] ?: false }.distinctUntilChanged()
    override suspend fun setShowFollowingLesson(enabled: Boolean) {
        safeEdit { it[Keys.SHOW_FOLLOWING_LESSON] = enabled }
    }

    override val liveNotifications: Flow<Boolean> = prefs.map { it[Keys.LIVE_ENABLED] ?: false }.distinctUntilChanged()
    override suspend fun setLiveNotifications(enabled: Boolean) {
        safeEdit { it[Keys.LIVE_ENABLED] = enabled }
    }

    override val liveHiddenDay: Flow<Long?> = prefs.map { it[Keys.LIVE_HIDDEN_DAY] }.distinctUntilChanged()
    override suspend fun setLiveHiddenDay(epochDay: Long?) {
        safeEdit { if (epochDay == null) it.remove(Keys.LIVE_HIDDEN_DAY) else it[Keys.LIVE_HIDDEN_DAY] = epochDay }
    }

    override val lastSeenVersionCode: Flow<Int> = prefs.map { it[Keys.LAST_SEEN_VERSION] ?: 0 }.distinctUntilChanged()
    override suspend fun setLastSeenVersionCode(code: Int) {
        safeEdit { it[Keys.LAST_SEEN_VERSION] = code }
    }

    override val tourPending: Flow<Boolean> = prefs.map { it[Keys.TOUR_PENDING] == true }.distinctUntilChanged()
    override suspend fun setTourPending(pending: Boolean) {
        safeEdit { if (pending) it[Keys.TOUR_PENDING] = true else it.remove(Keys.TOUR_PENDING) }
    }

    // Format: "przedmiot\twybór" w liniach — nazwy przedmiotów z Optivum nie zawierają
    // tabulatora ani nowej linii.
    private fun decodePairs(raw: String?): Map<String, String> =
        raw?.lineSequence()?.mapNotNull { line ->
            val i = line.indexOf('\t')
            if (i <= 0) null else line.substring(0, i) to line.substring(i + 1)
        }?.toMap() ?: emptyMap()

    private fun encodePairs(map: Map<String, String>): String =
        map.entries.joinToString("\n") { "${it.key}\t${it.value}" }

    override fun groupSelections(classId: String): Flow<Map<String, String>> =
        prefs.map { it[Keys.groups(classId)] }.distinctUntilChanged().map(::decodePairs)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val activeGroupSelections: Flow<Map<String, String>> =
        selectedClassId.flatMapLatest { cid -> if (cid == null) flowOf(emptyMap()) else groupSelections(cid) }

    override suspend fun setGroupSelection(classId: String, subject: String, choice: String?) {
        safeEdit {
            val current = decodePairs(it[Keys.groups(classId)]).toMutableMap()
            if (choice == null) current.remove(subject) else current[subject] = choice
            it[Keys.groups(classId)] = encodePairs(current)
        }
    }

    override val groupsConfiguredFor: Flow<String?> = prefs.map { it[Keys.GROUPS_CONFIGURED_FOR] }.distinctUntilChanged()
    override suspend fun setGroupsConfiguredFor(classId: String) {
        safeEdit { it[Keys.GROUPS_CONFIGURED_FOR] = classId }
    }
    override suspend fun saveGroupChoices(classId: String, changes: Map<String, String?>) {
        store.edit { prefs ->
            val current = decodePairs(prefs[Keys.groups(classId)]).toMutableMap()
            changes.forEach { (subject, choice) -> if (choice == null) current.remove(subject) else current[subject] = choice }
            prefs[Keys.groups(classId)] = encodePairs(current)
            prefs[Keys.GROUPS_CONFIGURED_FOR] = classId
        }
    }

}
