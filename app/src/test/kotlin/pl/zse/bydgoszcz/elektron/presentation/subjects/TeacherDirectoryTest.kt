package pl.zse.bydgoszcz.elektron.presentation.subjects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.Teacher
import pl.zse.bydgoszcz.elektron.domain.model.TeacherAliases

class TeacherDirectoryTest {
    private val directory = SubjectsViewModel.TeacherDirectory(
        personal = listOf("M. Nowak", "A. Zając"),
        school = listOf(
            Teacher("Mn", "M.Nowak", "n1"),
            Teacher("Zd", "J.Żądło", "n2"),
            Teacher("Va", "I.Vacat", "n3")
        ),
        aliases = TeacherAliases(mapOf("J. Żądło" to "Pan Łukasz"))
    )

    @Test fun clearRestoresOwnTeachersEvenWhenSchoolDirectoryIsIncomplete() {
        assertEquals(3, directory.all.size)
        assertEquals(listOf("M. Nowak", "A. Zając"), directory.matching("  ").map { it.key })
        assertEquals(1, directory.matching("NOWAK").size)
        assertTrue(directory.matching("Vacat").isEmpty())
    }

    @Test fun findsOtherTeachersByCodeNameOrAliasWithoutAccents() {
        for (query in listOf(" zAdLo ", "ZD", "lukasz", "pan  żąd")) {
            val result = directory.matching(query).single()
            assertEquals("J. Żądło", result.key)
            assertEquals("Pan Łukasz", result.style.name)
        }
        assertEquals(directory.matching(""), directory.matching("   "))
    }
}
