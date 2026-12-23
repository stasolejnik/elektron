package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.SchoolPlansViewModel
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.freeCount
import pl.zse.bydgoszcz.elektron.presentation.schoolplans.freeUntil
import java.time.LocalDate
import java.time.LocalTime

class FreeRoomsTest {

    private fun lesson(day: Int, number: Int) = ScheduleLesson(day, number, "x", listOf("1A"), "Ab", "n1", null, null)

    private fun schedule(id: String, vararg busy: Pair<Int, Int>) =
        SchoolSchedule(id, SchoolSchedule.Kind.ROOM, id, null, emptyMap(), busy.map { (d, n) -> lesson(d, n) })

    private val rooms = listOf(
        SchoolRoom("s1", "108 polski - Ab, Cd", ""),
        SchoolRoom("s2", "218 informatyka", ""),
        SchoolRoom("s3", "Hala2 Hala Fit2", ""),
        SchoolRoom("s4", "21 fizyka -Ef", ""),
        SchoolRoom("s5", "305 brak planu", "")
    )

    @Test fun freeRoomsAreSortedAndKnowHowLongTheyStayFree() {
        val schedules = mapOf(
            "s1" to schedule("s1", 2 to 3),           // wtorek 3. lekcja zajęta
            "s2" to schedule("s2", 2 to 5),           // wolna na 3. i 4.
            "s3" to schedule("s3"),                   // cały dzień wolna
            "s4" to schedule("s4", 2 to 4)            // wolna tylko na 3.
        )
        val result = FreeRooms.compute(rooms, schedules, day = 2, number = 3, lastNumber = 8)
        assertEquals(listOf("21", "218", "Hala2"), result.free.map { it.label })
        assertEquals(listOf(3, 4, 8), result.free.map { it.freeThrough })
        assertEquals("fizyka", result.free.first().description)
        assertEquals("bez planu s5", 1, result.missing)
    }

    @Test fun substitutionMovedIntoARoomTakesIt() {
        val schedules = mapOf("s1" to schedule("s1"), "s2" to schedule("s2"))
        val result = FreeRooms.compute(rooms, schedules, 1, 1, 8, substitutionRooms = listOf("s. 218", "Zajęcia Świetlicowe", "Uczniowie przychodzą później"))
        assertEquals(listOf("108"), result.free.map { it.label })
        assertEquals(listOf("218"), result.bySubstitution)
    }

    @Test fun roomKeysFromSubstitutions() {
        assertEquals("218", FreeRooms.roomKey("s. 218"))
        assertEquals("218", FreeRooms.roomKey("218"))
        assertEquals("pc2", FreeRooms.roomKey("pc2"))
        assertEquals("w-6", FreeRooms.roomKey("W-6"))
        assertNull(FreeRooms.roomKey("Uczniowie zwolnieni do domu"))
        assertNull(FreeRooms.roomKey(null))
    }

    @Test fun roomNamesSplitLabelDescriptionAndGuardians() {
        assertEquals(SchoolRoomNames.Parts("104", "niemiecki", "Ab, Cd"), SchoolRoomNames.parts("104 niemiecki - Ab, Cd"))
        assertEquals(SchoolRoomNames.Parts("107", "historia", "Ze, Gb"), SchoolRoomNames.parts("107 historia -Ze, Gb"))
        assertEquals(SchoolRoomNames.Parts("Hala2", "Hala Fit2", null), SchoolRoomNames.parts("Hala2 Hala Fit2"))
        assertEquals(SchoolRoomNames.Parts("1", "TELE prac. sieci teleinf.", "Kg, Ow"), SchoolRoomNames.parts("1 TELE prac. sieci teleinf. - Kg, Ow"))
        assertEquals(SchoolRoomNames.Parts("5", "Świetlica_5", "St, Bk, AM"), SchoolRoomNames.parts("5 Świetlica_5 - St, Bk, AM"))
        assertEquals(SchoolRoomNames.Parts("pc2", null, null), SchoolRoomNames.parts("pc2"))
        // Zapisy z listy szkoły: przecinek na końcu, brak spacji przed myślnikiem, przecinek przed myślnikiem.
        assertEquals(SchoolRoomNames.Parts("302", "angielski", "Ra"), SchoolRoomNames.parts("302 angielski - Ra,"))
        assertEquals(SchoolRoomNames.Parts("306", "chemia, prac. teleinf.", "Ry"), SchoolRoomNames.parts("306 chemia, prac. teleinf. - Ry,"))
        assertEquals(SchoolRoomNames.Parts("pc5", "prac. komp.", "Kt, Pt"), SchoolRoomNames.parts("pc5 prac. komp.- Kt, Pt"))
        assertEquals(SchoolRoomNames.Parts("W-5", "warsztat W-5", "Kj, Sm"), SchoolRoomNames.parts("W-5 warsztat W-5, - Kj, Sm"))
        // Myślnik w nazwie sali to nie opiekunowie.
        assertEquals(SchoolRoomNames.Parts("W-1", "warsztat W-1", null), SchoolRoomNames.parts("W-1 warsztat W-1"))
        assertEquals(SchoolRoomNames.Parts("WF2", "sala wf - OLD2 - Boisko 2", null), SchoolRoomNames.parts("WF2 sala wf - OLD2 - Boisko 2"))
    }

    @Test fun listHelpers() {
        assertEquals("n12", SchoolPlansViewModel.idOf("https://plan.zse.bydgoszcz.pl/plany/n12.html"))
        assertEquals("s65", SchoolPlansViewModel.idOf("s65.html"))
        assertNull(SchoolPlansViewModel.idOf("o3.html"))
        assertEquals(listOf(30, 1, 2, 3, 4), SchoolPlansViewModel.nextSchoolDays(LocalDate.of(2026, 11, 28)).map { it.dayOfMonth })
        val teacher = SchoolPlansViewModel.person(Teacher("Nw", "A.Nowak", "https://plan.zse.bydgoszcz.pl/plany/n7.html"))!!
        assertEquals(Triple("n7", "A. Nowak", "Nw"), Triple(teacher.id, teacher.name, teacher.code))
        assertEquals(listOf("1 wolna sala", "3 wolne sale", "5 wolnych sal", "13 wolnych sal", "24 wolne sale"),
            listOf(1, 3, 5, 13, 24).map(::freeCount))
        val bells = (1..8).associateWith { LocalTime.of(7 + it, 0) to LocalTime.of(7 + it, 45) }
        assertEquals("tylko ta lekcja", freeUntil(FreeRooms.Room("s1", "1", null, 3), 3, bells))
        assertEquals("do 5. lekcji", freeUntil(FreeRooms.Room("s1", "1", null, 5), 3, bells))
        assertEquals("do końca dnia", freeUntil(FreeRooms.Room("s1", "1", null, 8), 3, bells))
    }

    /** Zastępstwo przenosi zajęcia do sali na późniejszą lekcję - "wolna do" kończy się przed nią (raport 02.12.2026, B4). */
    @Test fun substitutionOnALaterLessonEndsTheFreeRun() {
        val schedules = mapOf("s1" to schedule("s1"), "s2" to schedule("s2"))
        val result = FreeRooms.compute(rooms, schedules, 1, 3, 8, laterSubstitutionRooms = mapOf(5 to listOf("s. 218"), 7 to listOf("Zajęcia Świetlicowe")))
        assertEquals(mapOf("108" to 8, "218" to 4), result.free.associate { it.label to it.freeThrough })
    }
}
