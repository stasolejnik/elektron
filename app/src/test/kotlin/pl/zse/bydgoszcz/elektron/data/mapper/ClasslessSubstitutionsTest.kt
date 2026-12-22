package pl.zse.bydgoszcz.elektron.data.mapper

import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.data.remote.dto.SubstitutionDto
import pl.zse.bydgoszcz.elektron.domain.model.ScheduleLesson
import org.junit.Assert

/** Zajęcia łączone ("Wychowanie fizyczne - Zajęcia Świetlicowe", 9.10.2026): klasa i grupa z planu. */
class ClasslessSubstitutionsTest {

    @Test fun differentUnassignedSubjectsHaveIndependentIds() {
        val other = entry.copy(subject = "Informatyka")
        assertTrue(SubstitutionMapper.toEntity(entry)!!.id != SubstitutionMapper.toEntity(other)!!.id)
        assertEquals(listOf(other), ClasslessSubstitutions.unassigned(
            listOf(entry, other), listOf(entry.copy(classShortName = "1A"))))
    }

    private val entry = SubstitutionDto("09.10.2026", "Dariusz Czyżewski", 3, "", null, "Zajęcia Świetlicowe", null, null, subject = "Wychowanie fizyczne")

    @Test fun teacherIsMatchedBySurnameAndInitial() {
        assertTrue(ClasslessSubstitutions.teacherMatches("Dariusz Czyżewski", "D.Czyżewski"))
        assertTrue(ClasslessSubstitutions.teacherMatches("Dariusz Czyżewski", "D. Czyzewski"))
        assertTrue(ClasslessSubstitutions.teacherMatches("Anna Kowalska-Nowak", "A.Kowalska-Nowak"))
        assertTrue(ClasslessSubstitutions.teacherMatches("Łukasz Łęcki", "Ł.Łęcki"))
        assertFalse(ClasslessSubstitutions.teacherMatches("Dariusz Czyżewski", "M.Czyżewski"))   // inny inicjał
        assertFalse(ClasslessSubstitutions.teacherMatches("Dariusz Czyżewski", "D.Chabowski"))
        assertFalse(ClasslessSubstitutions.teacherMatches("Dariusz Czyżewski", "Cz"))            // sam skrót
        assertFalse(ClasslessSubstitutions.teacherMatches("Dariusz Czyżewski", null))
    }

    @Test fun joinedLessonGetsTheClassAndGroupOfTheTeachersLesson() {
        val slots = listOf(
            ClasslessSubstitutions.Slot("09.10.2026", 3, "1D", "wf-1/2", "M.Chabowski"),
            ClasslessSubstitutions.Slot("09.10.2026", 3, "1D", "wf-2/2", "D.Czyżewski"),
            ClasslessSubstitutions.Slot("09.10.2026", 3, "1E", "wf", "D.Czyżewski"),        // bez podziału - cała klasa
            ClasslessSubstitutions.Slot("09.10.2026", 4, "1D", "wf-2/2", "D.Czyżewski"),     // inna lekcja
            ClasslessSubstitutions.Slot("10.10.2026", 3, "1D", "wf-2/2", "D.Czyżewski")      // inny dzień
        )
        val resolved = ClasslessSubstitutions.resolve(listOf(entry), slots)
        assertEquals(listOf("1D" to 2, "1E" to null), resolved.map { it.classShortName to it.groupNumber })
        assertTrue(resolved.all { it.roomOrInfo == "Zajęcia Świetlicowe" && it.originalTeacher == "Dariusz Czyżewski" && it.lessonNumber == 3 })
        // Nauczyciela nie ma w zapisanym planie - wpis nie dotyczy żadnej zapisanej klasy.
        assertTrue(ClasslessSubstitutions.resolve(listOf(entry.copy(originalTeacher = "Jan Kowalski")), slots).isEmpty())
        // Ta sama grupa dwa razy w planie (np. dwa wpisy grupy) - jedno zastępstwo.
        assertEquals(1, ClasslessSubstitutions.resolve(listOf(entry), slots.take(2) + slots[1]).size)
    }

    @Test fun jointGroupWithoutTeacherInTheClassPlanIsMatchedBySubject() {
        // Plan klasy przy zajęciach łączonych: "wf-j2 #1AF Hala5" - bez nauczyciela (o4.html, o26.html).
        val slots = listOf(
            ClasslessSubstitutions.Slot("09.10.2026", 3, "1F", "wf-j2", null, "#1AF"),
            ClasslessSubstitutions.Slot("09.10.2026", 3, "1A", "wf-j2", "D.Czyżewski"),       // klasa z nauczycielem w planie
            ClasslessSubstitutions.Slot("09.10.2026", 3, "2B", "j.angielski-1/2", null, "#2BC"), // inny przedmiot
            ClasslessSubstitutions.Slot("09.10.2026", 3, "3C", "wf-j1", null, "#3CD"),
            ClasslessSubstitutions.Slot("09.10.2026", 3, "3C", "wf-j2", null, "#3CD"))         // dwie grupy - nie wiadomo, która
        val resolved = ClasslessSubstitutions.resolve(listOf(entry), slots)
        assertEquals(listOf("1A" to 2, "1F" to 2), resolved.map { it.classShortName to it.groupNumber }.sortedBy { it.first })
    }

    @Test fun jointGroupIsNotGuessedWithoutTheTeacherInASharingClassPlan() {
        // Zapisany tylko plan 1F - nie wiadomo, czy nieobecny nauczyciel prowadzi akurat tę grupę.
        val onlyOwnClass = listOf(ClasslessSubstitutions.Slot("09.10.2026", 3, "1F", "wf-j2", null, "#1AF"))
        assertTrue(ClasslessSubstitutions.resolve(listOf(entry), onlyOwnClass).isEmpty())
        // Nauczyciel prowadzi w 1A INNĄ grupę (j1) - grupa j2 1F zostaje bez zmian (np. bez fałszywego zwolnienia).
        val otherGroup = onlyOwnClass + ClasslessSubstitutions.Slot("09.10.2026", 3, "1A", "wf-j1", "D.Czyżewski")
        assertEquals(listOf("1A" to 1), ClasslessSubstitutions.resolve(listOf(entry), otherGroup).map { it.classShortName to it.groupNumber })
        // Klasa nauczyciela spoza łączenia (#1AF) też nie potwierdza.
        val outside = onlyOwnClass + ClasslessSubstitutions.Slot("09.10.2026", 3, "2B", "wf-j2", "D.Czyżewski")
        assertEquals(listOf("2B"), ClasslessSubstitutions.resolve(listOf(entry), outside).map { it.classShortName })
    }

    @Test fun jointClassReferencesAreSplitIntoClasses() {
        assertEquals(setOf("1A", "1F"), ClasslessSubstitutions.jointClasses("#1AF"))
        assertEquals(setOf("1A", "2B"), ClasslessSubstitutions.jointClasses("#1A2B"))
        assertTrue(ClasslessSubstitutions.jointClasses(null).isEmpty())
    }

    @Test fun twoTeachersWithTheSameSurnameAndInitialAreNotGuessed() {
        val slots = listOf(ClasslessSubstitutions.Slot("09.10.2026", 3, "1D", "wf-2/2", "D.Czyżewski"))
        assertEquals(1, ClasslessSubstitutions.resolve(listOf(entry), slots, listOf("D.Czyżewski", "M.Chabowski")).size)
        assertTrue(ClasslessSubstitutions.resolve(listOf(entry), slots, listOf("D.Czyżewski", "D.Czyżewski", "M.Chabowski")).isEmpty())
    }

    @Test fun subjectsFromThePageMatchPlanAbbreviations() {
        assertTrue(ClasslessSubstitutions.subjectMatches("Wychowanie fizyczne", "wf-j2"))
        assertTrue(ClasslessSubstitutions.subjectMatches("Język angielski", "j.angielski-2/2"))
        assertTrue(ClasslessSubstitutions.subjectMatches("Religia", "religia"))
        assertTrue(ClasslessSubstitutions.subjectMatches("Informatyka", "inf"))
        assertFalse(ClasslessSubstitutions.subjectMatches("Wychowanie fizyczne", "j.angielski-1/2"))
        assertFalse(ClasslessSubstitutions.subjectMatches("Matematyka", "wf-j2"))
        assertFalse(ClasslessSubstitutions.subjectMatches(null, "wf"))
    }

    @Test fun unresolvedEntriesStayWithoutClassAndKeepSubject() {
        val other = entry.copy(originalTeacher = "Anna Nowak", lessonNumber = 4)
        val resolved = listOf(entry.copy(classShortName = "1A", groupNumber = 2))
        val left = ClasslessSubstitutions.unassigned(listOf(entry, other), resolved)
        Assert.assertEquals(listOf(other.copy(classShortName = "", groupNumber = null)), left)
        val stored = SubstitutionMapper.toEntity(left.single())!!
        Assert.assertEquals("", stored.classShortName)
        Assert.assertEquals("Wychowanie fizyczne", stored.originalSubject)
        // Wpis z klasą nie bierze przedmiotu ze strony.
        Assert.assertNull(SubstitutionMapper.toEntity(resolved.single())!!.originalSubject)
    }

    @Test fun classesNamedInRealNotes() {
        val known = setOf("1A", "1D", "1H", "2D", "2I", "4A", "4F", "4H", "4J")
        // Uwagi ze strony zastępstw (archiwum watchera, październik-listopad 2026).
        assertEquals(listOf("4A"), ClasslessSubstitutions.classesInNotes("4A- uczniowe przychodzą do szkoły na 10.45", known))
        assertEquals(listOf("2D", "2I"), ClasslessSubstitutions.classesInNotes("2D - j. angielski z p. Leszczyńską; 2i historia z p. Zelek", known))
        assertEquals(listOf("4J"), ClasslessSubstitutions.classesInNotes("IVJ - fizyka za 1 godz. lekcyjną, cała klasa IVJ przychodzi na godz. 9:50", known))
        // "na 4 h lek." to godziny, a nie klasa 4H.
        assertEquals(listOf("4F", "4A"), ClasslessSubstitutions.classesInNotes("Osoby z 4F świetlica, osoby z 4A przychodzą na 4 h lek.", known))
        assertEquals(emptyList<String>(), ClasslessSubstitutions.classesInNotes("matematyka z 1 h lek. (osoby uczęszczające na religie na 1 h lek - świetlica)", known))
        assertEquals(emptyList<String>(), ClasslessSubstitutions.classesInNotes("1h lekcji", known))
        assertEquals(emptyList<String>(), ClasslessSubstitutions.classesInNotes("matura próbna", known))
        assertEquals(emptyList<String>(), ClasslessSubstitutions.classesInNotes("IV etap, V liceum", known))
        // Klasy spoza listy szkoły się nie liczą.
        assertEquals(emptyList<String>(), ClasslessSubstitutions.classesInNotes("5Z przychodzi później", known))
    }

    @Test fun jointGroupWithoutTeacherInClassPlansIsAssignedFromTheTeacherPlan() {
        // 17.12.2026, lekcja 8: plany 1D i 1I mają tylko "wf -j2 #1DI" (bez nauczyciela), plan nauczycielki
        // "1D-j2,1I-j2 wf". Dawniej wpis zostawał bez klasy, choć uczeń 1D miał tę lekcję.
        val wf = SubstitutionDto("17.12.2026", "Anna Nowak", 8, "", null, "Zajęcia Świetlicowe", null, null, subject = "Wychowanie fizyczne")
        val known = setOf("1D", "1I", "2B")
        val plan = listOf(ScheduleLesson(4, 8, "wf", listOf("1D gr. 2", "1I gr. 2"), null, null, "Hala3", "s66"))
        val assigned = ClasslessSubstitutions.fromTeacherPlan(listOf(wf), known) { plan }
        assertEquals(listOf("1D" to 2, "1I" to 2), assigned.map { it.classShortName to it.groupNumber })
        // Inny przedmiot w planie nauczyciela o tej godzinie - nie zgadujemy.
        val other = listOf(ScheduleLesson(4, 8, "matematyka", listOf("2B"), null, null, "108", "s9"))
        assertTrue(ClasslessSubstitutions.fromTeacherPlan(listOf(wf), known) { other }.isEmpty())
        // Oddział spoza listy klas szkoły i lekcja całej klasy (bez grupy).
        val whole = listOf(ScheduleLesson(4, 8, "wf", listOf("9Z", "2B"), null, null, null, null))
        assertEquals(listOf("2B" to null), ClasslessSubstitutions.fromTeacherPlan(listOf(wf), known) { whole }.map { it.classShortName to it.groupNumber })
    }

    @Test fun lowercaseHIsAClassOnlyAfterTheWordClass() {
        val known = setOf("1H", "1I", "5H")
        assertEquals(listOf("1I", "1H"), ClasslessSubstitutions.classesInNotes(
            "Klasa 1i na wycieczce - uczniowie nieuczestniczący w wycieczce przychodzą na zajęcia z klasą 1h", known))
        assertEquals(emptyList<String>(), ClasslessSubstitutions.classesInNotes("Uwaga! Od 0h lek. do 5h lek. zamiana sal pc2 pc5", known))
        assertEquals(listOf("5H"), ClasslessSubstitutions.classesInNotes("oddział 5h zwolniony", known))
    }

    @Test fun classesWithJointGroupLabelsInNotes() {
        // Wychowanie fizyczne grup łączonych, 14.12.2026: klasy z etykietą grupy, po przecinku bez spacji.
        val known = setOf("1B", "1D", "1H", "5D", "5I")
        assertEquals(listOf("5D", "5I"), ClasslessSubstitutions.classesInNotes("5D-j2,5I-j2", known))
        assertEquals(listOf("1B", "1H"),
            ClasslessSubstitutions.classesInNotes("1B-j2 - j.angielski (226),1H (wf-j2) - zajęcia odwołane", known))
    }

    @Test fun notesCopyNeedsTheLessonWhenThePlanIsStored() {
        val e = entry.copy(notes = "Osoby z 4F świetlica, osoby z 4A przychodzą później")
        val copies = ClasslessSubstitutions.fromNotes(listOf(e), setOf("4A", "4F")) { _, _, cls -> if (cls == "4F") false else null }
        assertEquals(listOf("4A"), copies.map { it.classShortName })
        assertTrue(copies.single().fromNotes)
        assertNull(copies.single().groupNumber)
    }

    /** Klasa z dopiskiem "bez zmian" nic nie zmienia - bez kopii zastępstwa (raport 02.12.2026, B9). */
    @Test fun classMarkedAsUnchangedGetsNoCopy() {
        val known = setOf("4A", "2C", "3D")
        assertEquals(listOf("4A"), ClasslessSubstitutions.classesInNotes("4A - lekcja w s. 218; 2C bez zmian", known))
        assertEquals(listOf("4A"), ClasslessSubstitutions.classesInNotes("4A - lekcja w s. 218; 2C - zgodnie z planem", known))
        assertEquals(listOf("4A"), ClasslessSubstitutions.classesInNotes("4A przychodzi na 3 lekcję. Bez zmian dla 2C i 3D", known))
    }

    /** "kl.4A" bez spacji po skrócie; data i godzina z kropką to nadal nie klasa. */
    @Test fun classRightAfterTheAbbreviation() {
        val known = setOf("4A", "2B", "1H")
        assertEquals(listOf("4A", "2B"), ClasslessSubstitutions.classesInNotes("kl.4A i Kl.2b w auli", known))
        assertEquals(listOf("1H"), ClasslessSubstitutions.classesInNotes("razem z kl.1h", known))
        assertEquals(emptyList<String>(), ClasslessSubstitutions.classesInNotes("od godz. 10.4a", known))
    }
}
