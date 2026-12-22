package pl.zse.bydgoszcz.elektron.data.mapper

import android.util.Log
import pl.zse.bydgoszcz.elektron.data.local.SubstitutionEntity
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object SubstitutionMapper {
    private const val TAG = "SubstitutionMapper"
    private val PL_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    fun toEntity(dto: SubstitutionDto): SubstitutionEntity? {
        val date = runCatching { LocalDate.parse(dto.dateRaw, PL_DATE) }.getOrNull() ?: run {
            Log.w(TAG, "Nieczytelna data zastępstwa")
            return null
        }
        // Ten sam wzór ma watch.py (elektron-push-watcher) - zmieniaj oba naraz, patrz WatcherIdCompatibilityTest.
        val subjectKey = if (dto.classShortName.isBlank()) "|${dto.subject.orEmpty()}" else ""
        val roomHash = (dto.roomOrInfo + "|" + (dto.substituteTeacher ?: "") + subjectKey).hashCode().toUInt().toString(16)
        val id = "${date.toEpochDay()}|${dto.originalTeacher}|${dto.lessonNumber}|${dto.classShortName}|${dto.groupNumber ?: 0}|$roomHash" +
            if (dto.fromNotes) Substitution.FROM_NOTES_ID_SUFFIX else ""
        return SubstitutionEntity(
            id = id,
            dateEpochDay = date.toEpochDay(),
            lessonNumber = dto.lessonNumber,
            classShortName = dto.classShortName,
            groupNumber = dto.groupNumber,
            roomOrInfo = dto.roomOrInfo,
            substituteTeacher = dto.substituteTeacher,
            notes = dto.notes,
            originalTeacher = dto.originalTeacher,
            // Wpis bez przypisanej klasy: przedmiot ze strony ("Wychowanie fizyczne") - nie ma planu, z którego by go wziąć.
            originalSubject = dto.subject?.takeIf { dto.classShortName.isBlank() || dto.fromNotes }
        )
    }

    fun toDomain(e: SubstitutionEntity): Substitution = Substitution(
        id = e.id,
        date = LocalDate.ofEpochDay(e.dateEpochDay),
        lessonNumber = e.lessonNumber,
        classShortName = e.classShortName,
        groupNumber = e.groupNumber,
        roomOrInfo = e.roomOrInfo,
        substituteTeacher = e.substituteTeacher,
        notes = e.notes,
        originalTeacher = e.originalTeacher,
        originalSubject = e.originalSubject
    )
}
