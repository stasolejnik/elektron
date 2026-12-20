package pl.zse.bydgoszcz.elektron.presentation.transit

import org.junit.Assert.*
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.TransitDestination

class StopPageTest {
    @Test fun onlyShowsNarrowSearchHintIfAnotherResultExistsAfterRemovingHistory() {
        val stops = (1..82).map { TransitDestination("Przystanek $it", listOf("$it"), 53.0, 18.0) }
        val page = stopPage(stops, stops.take(2))
        assertEquals(stops.drop(2), page.stops)
        assertFalse(page.more)
        val longer = stopPage(stops, stops.take(1))
        assertTrue(longer.more)
        assertEquals(80, longer.stops.size)
        assertEquals(stops[1], longer.stops.first())
        assertTrue(stopPage(stops.take(2), stops.take(2)).stops.isEmpty())
    }
}
