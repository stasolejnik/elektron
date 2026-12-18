package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionChanges.Mark
import java.time.LocalDate

class SubstitutionChangesTest {

    private val day = LocalDate.of(2026, 12, 15)
    private val math = Substitution("2B|3|Kowalski|s. 111", day, 3, "2B", null, "s. 111", "Nowak", null, "Kowalski", "matematyka")
    private val pe = Substitution("2B|5|Lis|sala gim.", day, 5, "2B", 1, "sala gim.", "Wiśniewska", null, "Lis")

    private fun viewed(vararg subs: Substitution) = subs.mapTo(HashSet(), SubstitutionChanges::key)

    @Test
    fun firstOpenMarksNothing() {
        // Świeża instalacja albo aktualizacja aplikacji: bez punktu odniesienia wszystko byłoby "nowe".
        assertTrue(SubstitutionChanges.marks(listOf(math, pe), null).isEmpty())
    }

    @Test
    fun unchangedEntriesHaveNoMark() {
        assertTrue(SubstitutionChanges.marks(listOf(math, pe), viewed(math, pe)).isEmpty())
    }

    @Test
    fun entryForAnotherLessonIsNew() {
        assertEquals(mapOf(pe.id to Mark.NEW), SubstitutionChanges.marks(listOf(math, pe), viewed(math)))
        // Pusty zbiór to też punkt odniesienia (przy poprzednim otwarciu nie było zastępstw).
        assertEquals(mapOf(math.id to Mark.NEW, pe.id to Mark.NEW), SubstitutionChanges.marks(listOf(math, pe), emptySet()))
    }

    @Test
    fun correctionOfTheSameLessonIsChanged() {
        // Inna sala i zastępca: nowe ID, ta sama lekcja i ten sam nieobecny nauczyciel.
        val moved = math.copy(id = "2B|3|Kowalski|s. 204", roomOrInfo = "s. 204", substituteTeacher = "Zając")
        assertEquals(mapOf(moved.id to Mark.CHANGED), SubstitutionChanges.marks(listOf(moved, pe), viewed(math, pe)))
    }

    @Test
    fun changedNotesAloneAreChanged() {
        // ID nie obejmuje uwag (zgodność z watcherem pushy) - zmianę widać po odcisku treści.
        val noted = pe.copy(notes = "Zbiórka przy szatni")
        assertEquals(mapOf(pe.id to Mark.CHANGED), SubstitutionChanges.marks(listOf(math, noted), viewed(math, pe)))
    }

    @Test
    fun anotherAbsentTeacherOnTheSameLessonIsNew() {
        // Dwóch nieobecnych na tej samej lekcji to dwa różne zastępstwa, nie poprawka.
        val second = math.copy(id = "2B|3|Lis|s. 111", originalTeacher = "Lis")
        assertEquals(mapOf(second.id to Mark.NEW), SubstitutionChanges.marks(listOf(math, second), viewed(math)))
    }

    @Test fun onlySeenAssignedEntriesWithoutReplacementAreWithdrawn() {
        val old = listOf(math, pe)
        val seen = old.map { it.id }.toSet()
        val moved = math.copy(id = "new", roomOrInfo = "205")
        assertEquals(listOf(pe), SubstitutionChanges.withdrawn(old, listOf(moved), seen))
        assertTrue(SubstitutionChanges.withdrawn(old, emptyList(), emptySet()).isEmpty())
        assertTrue(SubstitutionChanges.withdrawn(old, listOf(moved, pe.copy(classShortName = "")), seen).isEmpty())
        assertTrue(SubstitutionChanges.withdrawn(old, listOf(moved, pe.copy(groupNumber = null)), seen).isEmpty())
        assertEquals(listOf(pe), SubstitutionChanges.withdrawn(listOf(pe), listOf(pe.copy(groupNumber = 2)), seen))
    }
}
