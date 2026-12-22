package pl.zse.bydgoszcz.elektron.presentation.common

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** Przewodnik pod prawdziwym palcem: między dotknięciem a puszczeniem palec zawsze trochę się przesuwa. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class TourTouchTest {
    private lateinit var controller: ActivityController<ComponentActivity>
    private val decor: View get() = controller.get().window.decorView
    // Własny zegar klatek: domyślny jest w Compose jeden na proces i w kolejnym teście już nie tyka.
    private val clock = BroadcastFrameClock()
    private val ui = Handler(Looper.getMainLooper()).asCoroutineDispatcher() + clock
    private val scope = CoroutineScope(ui)
    private val recomposer = Recomposer(ui)
    private val tour = TourState()
    /** Przewodnik czeka na pierwsze uruchomienie (w aplikacji: zapisane ustawienie). */
    private val auto = mutableStateOf(false)
    private var finished = 0
    private var under = 0

    @Before fun open() {
        tour.stepsProvider = { tourSteps(moreEnabled = false, transitVisible = false) { false }.map { it.copy(target = null) } }
        tour.onFinished = { finished++; auto.value = false }
        controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        controller.get().setContentView(ComposeView(controller.get()).apply {
            setParentCompositionContext(recomposer)
            setContent {
                MaterialTheme {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().clickable { under++ })
                        TourStart(tour, auto.value)
                        TourOverlay(tour)
                    }
                }
            }
        })
        tour.start()
        frames()
    }

    @After fun close() {
        controller.pause().stop().destroy()
        recomposer.cancel()
        scope.cancel()
    }

    @Test fun nextWorksWhenTheFingerMovesSlightly() {
        assertEquals(0, tour.index)
        tap(button("Dalej"))
        assertEquals(1, tour.index)
        tap(button("Dalej"))
        assertEquals(2, tour.index)
        assertEquals(0, finished)
    }

    @Test fun skipWorksWhenTheFingerMovesSlightly() {
        tap(button("Pomiń"))
        assertFalse(tour.active)
        assertEquals(1, finished)
    }

    @Test fun touchOutsideTheCardDoesNotReachTheScreenBelow() {
        tap(Offset(decor.width / 2f, decor.height * 0.92f))
        assertEquals(0, under)
        assertEquals(0, tour.index)
        // Bez przewodnika to samo miejsce działa normalnie.
        tour.finish()
        frames()
        tap(Offset(decor.width / 2f, decor.height * 0.92f))
        assertEquals(1, under)
    }

    /** Świeża instalacja: zamknięcie przewodnika od razu zapisuje "obejrzany" i nie otwiera go drugi raz. */
    @Test fun firstRunTourStaysClosedAfterSkip() {
        tour.finish()
        auto.value = true
        frames(60)
        assertTrue(tour.active)
        tap(button("Dalej"))
        finished = 0
        tap(button("Pomiń"))
        assertFalse(auto.value)
        assertEquals(1, finished)
        assertFalse(tour.active)
    }

    private fun tap(at: Offset) {
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, dx: Float) {
            val finger = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER }
            val place = MotionEvent.PointerCoords().apply { x = at.x + dx; y = at.y; pressure = 1f; size = 1f }
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 1, arrayOf(finger), arrayOf(place),
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
            decor.dispatchTouchEvent(event)
            event.recycle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        }
        send(MotionEvent.ACTION_DOWN, 0f)
        repeat(3) { send(MotionEvent.ACTION_MOVE, it + 1f) }
        send(MotionEvent.ACTION_UP, 3f)
        frames()
    }

    private fun button(label: String): Offset = roots(decor).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }
        .first { node -> node.config.contains(SemanticsActions.OnClick) &&
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
        .boundsInWindow.center

    private fun roots(view: View): List<RootForTest> = when (view) {
        is RootForTest -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { roots(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun frames(count: Int = 50) = repeat(count) {
        Snapshot.sendApplyNotifications()
        clock.sendFrame(SystemClock.uptimeMillis() * 1_000_000)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        decor.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)))
    }
}
