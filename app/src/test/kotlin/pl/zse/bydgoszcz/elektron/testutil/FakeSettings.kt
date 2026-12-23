package pl.zse.bydgoszcz.elektron.testutil

import pl.zse.bydgoszcz.elektron.domain.model.TeacherAliases
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.domain.model.QuietHours
import pl.zse.bydgoszcz.elektron.domain.model.ReminderSettings
import pl.zse.bydgoszcz.elektron.domain.model.StartScreen
import pl.zse.bydgoszcz.elektron.domain.model.SubjectStyle
import pl.zse.bydgoszcz.elektron.domain.model.TimetableLook
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook
import pl.zse.bydgoszcz.elektron.domain.repository.SettingsRepository
import pl.zse.bydgoszcz.elektron.domain.repository.ThemeMode

/** Ustawienia w pamięci do testów (klasa, powiadomienia i przypomnienia do zmiany w teście). */
class FakeSettings(
    classId: String? = "o3",
    reminders: ReminderSettings = ReminderSettings()
) : SettingsRepository {
    val classIdFlow = MutableStateFlow(classId)
    override val notifyUnassigned = MutableStateFlow(false)
    val notifySubs = MutableStateFlow(true)
    val notifyAnns = MutableStateFlow(false)
    val reminderFlow = MutableStateFlow(reminders)
    val groupSelectionsFlow = MutableStateFlow<Map<String, String>>(emptyMap())

    override val selectedClassId: Flow<String?> = classIdFlow
    override suspend fun setSelectedClassId(id: String) { classIdFlow.value = id }
    override suspend fun clearSelectedClass() { classIdFlow.value = null; classNameFlow.value = null }
    val classNameFlow = MutableStateFlow<String?>(null)
    override val selectedClassName: Flow<String?> = classNameFlow
    override suspend fun setSelectedClassName(name: String?) { classNameFlow.value = name }
    val classListChangedFlow = MutableStateFlow<String?>(null)
    override val classListChangedFrom: Flow<String?> = classListChangedFlow
    override suspend fun setClassListChangedFrom(name: String?) { classListChangedFlow.value = name }
    override val themeMode: Flow<ThemeMode> = flowOf(ThemeMode.SYSTEM)
    override suspend fun setThemeMode(mode: ThemeMode) {}
    override val dynamicColor: Flow<Boolean> = flowOf(false)
    override suspend fun setDynamicColor(enabled: Boolean) {}
    override val notificationsSubstitutions: Flow<Boolean> = notifySubs
    override suspend fun setNotificationsSubstitutions(enabled: Boolean) { notifySubs.value = enabled }
    override val notificationsAnnouncements: Flow<Boolean> = notifyAnns
    override suspend fun setNotificationsAnnouncements(enabled: Boolean) {}
    override val showNextLesson: Flow<Boolean> = flowOf(true)
    override suspend fun setShowNextLesson(enabled: Boolean) {}
    override val showSubstitutions: Flow<Boolean> = flowOf(true)
    override suspend fun setShowSubstitutions(enabled: Boolean) {}
    override val showAnnouncements: Flow<Boolean> = flowOf(true)
    override suspend fun setShowAnnouncements(enabled: Boolean) {}
    override val startScreen: Flow<StartScreen> = flowOf(StartScreen.SMART)
    override suspend fun setStartScreen(screen: StartScreen) {}
    override val reminderSettings: Flow<ReminderSettings> = reminderFlow
    override suspend fun setReminderSettings(value: ReminderSettings) { reminderFlow.value = value }
    override val quietHours: Flow<QuietHours> = flowOf(QuietHours())
    override suspend fun setQuietHours(value: QuietHours) {}
    override val accent: Flow<AccentSetting> = flowOf(AccentSetting())
    override suspend fun setAccent(value: AccentSetting) {}
    override val widgetLook: Flow<WidgetLook> = flowOf(WidgetLook())
    override suspend fun setWidgetLook(value: WidgetLook) {}
    override val teacherAliases = kotlinx.coroutines.flow.MutableStateFlow(TeacherAliases())
    override suspend fun setTeacherAlias(teacher: String, name: String?) {
        val old = teacherAliases.value.names
        teacherAliases.value = TeacherAliases(if (name == null) old - teacher else old + (teacher to name))
    }
    override val subjectStyles: Flow<Map<String, SubjectStyle>> = flowOf(emptyMap())
    override suspend fun setSubjectStyle(subject: String, style: SubjectStyle) {}
    override val timetableLook: Flow<TimetableLook> = flowOf(TimetableLook())
    override suspend fun setTimetableLook(look: TimetableLook) {}
    override val lastSeenVersionCode: Flow<Int> = flowOf(0)
    override suspend fun setLastSeenVersionCode(code: Int) {}
    override fun groupSelections(classId: String): Flow<Map<String, String>> = groupSelectionsFlow
    override val activeGroupSelections: Flow<Map<String, String>> = groupSelectionsFlow
    override suspend fun setGroupSelection(classId: String, subject: String, choice: String?) {}
    override val groupsConfiguredFor: Flow<String?> = flowOf(classId)
    override suspend fun setGroupsConfiguredFor(classId: String) {}
    val notifyNoticesFlow = MutableStateFlow(false)
    val showNoticesFlow = MutableStateFlow(true)
    override val showNotices: Flow<Boolean> = showNoticesFlow
    override suspend fun setShowNotices(enabled: Boolean) { showNoticesFlow.value = enabled }
    override val notifyNotices: Flow<Boolean> = notifyNoticesFlow
    override suspend fun setNotifyNotices(enabled: Boolean) { notifyNoticesFlow.value = enabled }
    val hintsFlow = MutableStateFlow(true)
    override val showHints: Flow<Boolean> = hintsFlow
    override suspend fun setShowHints(enabled: Boolean) { hintsFlow.value = enabled }
    val glassFlow = MutableStateFlow(GlassSetting())
    override val glass: Flow<GlassSetting> = glassFlow
    override suspend fun setGlassEnabled(enabled: Boolean) { glassFlow.value = glassFlow.value.copy(enabled = enabled) }
    override suspend fun setGlassTransparency(percent: Int) { glassFlow.value = glassFlow.value.copy(transparency = percent) }
    val updatesFlow = MutableStateFlow(false)
    override val notifyUpdates: Flow<Boolean> = updatesFlow
    override suspend fun setNotifyUpdates(enabled: Boolean) { updatesFlow.value = enabled }
    val dayEndFlow = MutableStateFlow(false)
    override val showDayEnd: Flow<Boolean> = dayEndFlow
    override suspend fun setShowDayEnd(enabled: Boolean) { dayEndFlow.value = enabled }
    val liveFlow = MutableStateFlow(false)
    val liveHiddenFlow = MutableStateFlow<Long?>(null)
    override val liveNotifications: Flow<Boolean> = liveFlow
    override suspend fun setLiveNotifications(enabled: Boolean) { liveFlow.value = enabled }
    override val liveHiddenDay: Flow<Long?> = liveHiddenFlow
    override suspend fun setLiveHiddenDay(epochDay: Long?) { liveHiddenFlow.value = epochDay }
}
