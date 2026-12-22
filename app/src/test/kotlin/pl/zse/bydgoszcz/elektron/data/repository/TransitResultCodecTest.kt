package pl.zse.bydgoszcz.elektron.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.domain.model.SchoolTransit
import pl.zse.bydgoszcz.elektron.domain.model.TransitJourney
import pl.zse.bydgoszcz.elektron.domain.model.TransitRide

/** Zapis ostatnich połączeń: wszystko, co aplikacja potrafi zapisać, da się też odczytać. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransitResultCodecTest {
    private fun journey(line: String, walkMinutes: Int, meters: Double) =
        TransitJourney(listOf(TransitRide(line, "Kierunek", "1", "Pętla", "99", "Cel", 1_000_000L, 1_600_000L)), walkMinutes, meters)

    private fun restored(vararg journeys: TransitJourney) =
        TransitResultCodec.decode(TransitResultCodec.encode(TransitJourneyRepository.Result("cel", journeys.toList(), 900_000L)))

    @Test fun resultFromTheFarthestChosenStopIsReadBack() {
        val direct = TransitJourneyParser.MAX_CHOSEN_ORIGIN_METERS
        val far = journey("81", SchoolTransit.walkMinutes(direct), direct * SchoolTransit.DETOUR)
        assertEquals(listOf(far), restored(far)?.journeys)
    }

    @Test fun oneUnreadableRideDoesNotDiscardTheOthers() {
        val good = journey("5", 4, 300.0)
        assertEquals(listOf(good), restored(good, journey("8", 4, -1.0))?.journeys)
        assertNull(TransitResultCodec.decode("{uszkodzony"))
    }
}
