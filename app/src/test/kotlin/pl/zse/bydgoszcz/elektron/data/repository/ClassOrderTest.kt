package pl.zse.bydgoszcz.elektron.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass

/** Lista klas na ekranie wyboru: rocznik, litera, wychowawca; nazwy spoza wzoru na końcu. */
class ClassOrderTest {
    @Test fun classesGoByYearLetterAndTutor() {
        val expected = listOf("1A Ab", "1A Cd", "1B", "2A", "2 C", "10A", "Kurs", "zaoczni")
        val sorted = TimetableRepositoryImpl.sortedClasses(expected.shuffled().mapIndexed { i, name -> SchoolClass("o$i", name, name, "") })
        assertEquals(expected, sorted.map { it.fullName })
    }
}
