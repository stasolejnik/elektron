package pl.zse.bydgoszcz.elektron.presentation.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StopChoiceHintTest {
    /** Świeża instalacja: wyjaśnienie o obu przystankach od razu, a nie dopiero po wybraniu pierwszego. */
    @Test fun bothStopsAreExplainedBeforeTheFirstChoice() {
        val hint = stopChoiceHint(homeChosen = false, schoolChosen = false).orEmpty()
        assertTrue(hint, "swój" in hint && "przy szkole" in hint && "„Szkoła”" in hint)
    }

    @Test fun afterOneChoiceOnlyTheMissingStopIsAskedFor() {
        val school = stopChoiceHint(homeChosen = true, schoolChosen = false).orEmpty()
        assertTrue(school, "przystanek przy szkole" in school && "swój" !in school)
        assertEquals("Wybierz swój przystanek, np. przy domu.", stopChoiceHint(homeChosen = false, schoolChosen = true))
    }

    @Test fun nothingToExplainWhenBothAreChosen() = assertNull(stopChoiceHint(homeChosen = true, schoolChosen = true))
}
