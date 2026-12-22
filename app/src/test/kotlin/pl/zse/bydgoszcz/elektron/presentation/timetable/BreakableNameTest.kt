package pl.zse.bydgoszcz.elektron.presentation.timetable

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Nazwy przedmiotów w wąskich kolumnach planu tygodnia. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BreakableNameTest {
    private fun parts(name: String) = breakableName(name).split('\u200B')

    @Test fun joinedAbbreviationsMayContinueInTheNextLine() {
        assertEquals(listOf("Zaj.", "Prakt_", "ElUP"), parts("Zaj.Prakt_ElUP"))
        assertEquals(listOf("SystOper_", "Sieci · s. 105"), parts("SystOper_Sieci · s. 105"))
    }

    @Test fun shortBeginningsAndOrdinaryNamesStayTogether() {
        listOf("j.polski", "e_zdrowotna", "matematyka", "J. Kowalski", "wych. fizyczne", "10.05").forEach {
            assertEquals(it, breakableName(it))
        }
    }
}
