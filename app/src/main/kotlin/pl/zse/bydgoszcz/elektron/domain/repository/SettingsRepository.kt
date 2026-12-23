package pl.zse.bydgoszcz.elektron.domain.repository

import pl.zse.bydgoszcz.elektron.domain.model.TeacherAliases
import java.time.LocalDate
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook
import pl.zse.bydgoszcz.elektron.domain.model.QuietHours
import pl.zse.bydgoszcz.elektron.domain.model.ReminderSettings
import pl.zse.bydgoszcz.elektron.domain.model.StartScreen
import pl.zse.bydgoszcz.elektron.domain.model.TimetableLook
import pl.zse.bydgoszcz.elektron.domain.model.UpdateChannel
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import pl.zse.bydgoszcz.elektron.domain.model.LookSetting
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting

enum class ThemeMode { SYSTEM, LIGHT, DARK }

interface SettingsRepository {
    val selectedClassId: Flow<String?>
    suspend fun setSelectedClassId(id: String)
    /** Zmieniona lista klas (ClassListChange): bez klasy, aplikacja pokaże wybór klasy. */
    suspend fun clearSelectedClass() {}
    /**
     * Skrót nazwy wybranej klasy z chwili wyboru (np. "1D"): identyfikator z listy klas może po nowym roku
     * szkolnym należeć do innej klasy, a baza nie wraca z kopii zapasowej - ten zapis wraca.
     */
    val selectedClassName: Flow<String?> get() = flowOf(null)
    suspend fun setSelectedClassName(name: String?) {}
    /** Nazwa klasy sprzed zmiany listy klas (komunikat przy ponownym wyborze); null - brak zmiany. */
    val classListChangedFrom: Flow<String?> get() = flowOf(null)
    suspend fun setClassListChangedFrom(name: String?) {}

    val themeMode: Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)

    val dynamicColor: Flow<Boolean>
    suspend fun setDynamicColor(enabled: Boolean)

    /** Pojedyncze daty ukryte przez ucznia, wspólne dla jego planu i przypomnień. */
    val daysOff: Flow<Set<LocalDate>> get() = flowOf(emptySet())
    suspend fun setDayOff(date: LocalDate, off: Boolean) {}

    /** Lesson.id zawiera klasę, datę i numer lekcji. */
    val hiddenLessonIds: Flow<Set<String>> get() = flowOf(emptySet())
    suspend fun setLessonHidden(id: String, hidden: Boolean) {}

    val notificationsSubstitutions: Flow<Boolean>
    suspend fun setNotificationsSubstitutions(enabled: Boolean)
    /** Powiadomienia o zastępstwach bez przypisanej klasy (zajęcia łączone) - domyślnie wyłączone. */
    val notifyUnassigned: Flow<Boolean> get() = flowOf(false)
    suspend fun setNotifyUnassigned(enabled: Boolean) {}

    val notificationsAnnouncements: Flow<Boolean>
    suspend fun setNotificationsAnnouncements(enabled: Boolean)

    val showNextLesson: Flow<Boolean>
    suspend fun setShowNextLesson(enabled: Boolean)

    val showSubstitutions: Flow<Boolean>
    suspend fun setShowSubstitutions(enabled: Boolean)

    val showAnnouncements: Flow<Boolean>
    suspend fun setShowAnnouncements(enabled: Boolean)

    /** Ekran startowy; domyślnie SMART (w godzinach lekcji plan). */
    val startScreen: Flow<StartScreen>
    suspend fun setStartScreen(screen: StartScreen)

    /** Przypomnienia przed lekcją. */
    val reminderSettings: Flow<ReminderSettings>
    suspend fun setReminderSettings(value: ReminderSettings)

    /** Ciche godziny: powiadomienia bez dźwięku i wibracji. */
    val quietHours: Flow<QuietHours>
    suspend fun setQuietHours(value: QuietHours)

    /** Kolor akcentu aplikacji i widżetów. */
    val accent: Flow<AccentSetting>
    suspend fun setAccent(value: AccentSetting)

    /** Główny wygląd (tła i karty) - Ustawienia -> Wygląd; domyślnie klasyczny. */
    val look: Flow<LookSetting> get() = flowOf(LookSetting())
    suspend fun setLook(value: LookSetting) {}

    val widgetLook: Flow<WidgetLook>
    suspend fun setWidgetLook(value: WidgetLook)

    /** Własne nazwy i kolory przedmiotów (klucz: przedmiot bez sufiksu grupy). */
    val subjectStyles: Flow<Map<String, SubjectStyle>>
    suspend fun setSubjectStyle(subject: String, style: SubjectStyle)
    val teacherAliases: Flow<TeacherAliases>
    suspend fun setTeacherAlias(teacher: String, name: String?)

    val timetableLook: Flow<TimetableLook>
    suspend fun setTimetableLook(look: TimetableLook)

    /** Czas do końca lekcji dzisiaj na stronie głównej i w widżecie Plan dnia (domyślnie wyłączony). */
    val showDayEnd: Flow<Boolean> get() = flowOf(false)
    suspend fun setShowDayEnd(enabled: Boolean) {}

    /** Pod najbliższą lekcją na stronie głównej - kolejna lekcja tego dnia (domyślnie wyłączone). */
    val showFollowingLesson: Flow<Boolean> get() = flowOf(false)
    suspend fun setShowFollowingLesson(enabled: Boolean) {}

    /** Powiadomienie na żywo w dni lekcyjne (domyślnie wyłączone). */
    val liveNotifications: Flow<Boolean> get() = flowOf(false)
    suspend fun setLiveNotifications(enabled: Boolean) {}
    /** Dzień (epochDay), w którym użytkownik ukrył albo odrzucił powiadomienie na żywo; null - żaden. */
    val liveHiddenDay: Flow<Long?> get() = flowOf(null)
    suspend fun setLiveHiddenDay(epochDay: Long?) {}

    /** Powiadomienia o informacjach szkoły ze strony zastępstw (np. skrócone lekcje); domyślnie wyłączone. */
    val notifyNotices: Flow<Boolean> get() = flowOf(false)
    /** Informacje szkoły w ogłoszeniach: na stronie głównej i w zakładce Ogłoszenia; domyślnie włączone. */
    val showNotices: Flow<Boolean> get() = flowOf(true)
    suspend fun setShowNotices(enabled: Boolean) {}
    suspend fun setNotifyNotices(enabled: Boolean) {}

    /** Podpowiedzi o obsłudze w całej aplikacji (Ustawienia -> Wygląd); domyślnie widoczne. */
    val showHints: Flow<Boolean> get() = flowOf(true)
    suspend fun setShowHints(enabled: Boolean) {}

    /** Motyw "Szkło" (Ustawienia -> Wygląd, eksperymentalny): szklany pasek, karty i okna; kolory z pozostałych ustawień. */
    val glass: Flow<GlassSetting> get() = flowOf(GlassSetting())
    suspend fun setGlassEnabled(enabled: Boolean) {}
    suspend fun setGlassTransparency(percent: Int) {}

    /** Powiadomienie o nowej wersji (tylko wersja z GitHuba, sprawdzanie w tle); domyślnie wyłączone. */
    val notifyUpdates: Flow<Boolean> get() = flowOf(false)
    suspend fun setNotifyUpdates(enabled: Boolean) {}

    /** Kanał aktualizacji z GitHuba; domyślnie stabilny. */
    val updateChannel: Flow<UpdateChannel> get() = flowOf(UpdateChannel.STABLE)
    suspend fun setUpdateChannel(channel: UpdateChannel) {}

    val lastSeenVersionCode: Flow<Int>
    suspend fun setLastSeenVersionCode(code: Int)

    /** Przewodnik po aplikacji do pokazania (świeża instalacja, po wyborze klasy i grup). */
    val tourPending: Flow<Boolean> get() = flowOf(false)
    suspend fun setTourPending(pending: Boolean) {}

    // --- Grupy zajęciowe (per klasa): przedmiot bazowy -> etykieta grupy lub LessonGroups.NONE ---
    fun groupSelections(classId: String): Flow<Map<String, String>>
    /** Wybory dla aktualnie wybranej klasy (pusta mapa, gdy brak klasy). */
    val activeGroupSelections: Flow<Map<String, String>>
    /** choice == null usuwa wybór (= pokazuj wszystkie grupy tego przedmiotu). */
    suspend fun setGroupSelection(classId: String, subject: String, choice: String?)

    /** Klasa, dla której użytkownik przeszedł krok wyboru grup (null = jeszcze nigdy). */
    val groupsConfiguredFor: Flow<String?>
    suspend fun setGroupsConfiguredFor(classId: String)
    /** Atomic production write; failures propagate to the groups editor. */
    suspend fun saveGroupChoices(classId: String, changes: Map<String, String?>) {
        changes.forEach { (subject, choice) -> setGroupSelection(classId, subject, choice) }
        setGroupsConfiguredFor(classId)
    }
}
