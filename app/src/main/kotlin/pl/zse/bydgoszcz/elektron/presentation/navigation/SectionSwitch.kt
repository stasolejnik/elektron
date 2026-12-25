package pl.zse.bydgoszcz.elektron.presentation.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Przechodzenie do wybranej zakładki ([pages] - kolejne strony): do sąsiedniej - przesunięcie, do dalszej - krótkie
 * przenikanie, bo przewijanie pokazywałoby po drodze inne zakładki. Liczy się ostatni wybór: dotknięcie w trakcie
 * przejścia zmienia jego cel (dawniej przepadało, a dwa szybkie dotknięcia tej samej zakładki jej nie otwierały).
 */
@Stable
internal class SectionSwitch(private val pager: PagerState, private val scope: CoroutineScope, private val pages: () -> List<String>) {
    private class Trip(val route: String)

    private var trip by mutableStateOf<Trip?>(null)
    private var job: Job? = null
    private val fade = Animatable(1f)

    /** Krycie stron w trakcie przenikania. */
    val alpha: Float get() = fade.value

    /**
     * Zakładka do zaznaczenia na pasku: od dotknięcia już ta wybrana. Strona zmienia się dopiero po wygaszeniu poprzedniej,
     * a zaznaczenie, które na to czekało, wracało po wyborze z "Więcej" do poprzedniej zakładki i zaraz zawracało.
     */
    val current: String? get() = trip?.route ?: pages().getOrNull(pager.targetPage)

    /** Przejście do zakładki [route]; [slide] - przewinięcie także do dalszej. */
    fun go(route: String, slide: Boolean = false) {
        if (route !in pages()) return
        val previous = job
        val own = Trip(route)
        trip = own
        job = scope.launch {
            try {
                val distance = abs(pages().indexOf(route) - pager.currentPage)
                // Wybór w trakcie przenikania nie zaczyna przesuwania: strona gaśnie dalej i pojawia się już nowa.
                val through = !slide && (distance > 1 || distance == 1 && fade.value < 1f)
                if (through) fade.animateTo(0f, tween(90))
                previous?.cancelAndJoin()
                val page = pages().indexOf(route)
                if (through && page >= 0) pager.scrollToPage(page)
                else if (page >= 0) {
                    if (fade.value < 1f) launch { fade.animateTo(1f, tween(160)) }
                    pager.animateScrollToPage(page, animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
                }
                // Odtąd cel zna sam pager, także po przejęciu strony palcem.
                if (trip === own) trip = null
                if (through) fade.animateTo(1f, tween(160))
            } finally {
                // Przejście przerwane palcem nie zostawia przygaszonej strony. Nowszy wybór przejmuje przenikanie.
                if (trip == null || trip === own) {
                    trip = null
                    withContext(NonCancellable) { fade.snapTo(1f) }
                }
            }
        }
    }
}
