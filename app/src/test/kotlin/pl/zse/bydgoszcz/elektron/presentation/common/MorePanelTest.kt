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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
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
import pl.zse.bydgoszcz.elektron.domain.model.MoreMenu
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost
import java.time.Duration

/** Panel "Więcej" bez podpowiedzi: szerokość według liczby ikon, a przeciąganie działa także w wąskim panelu. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class MorePanelTest {
    private lateinit var controller: ActivityController<ComponentActivity>
    private val decor: View get() = controller.get().window.decorView
    private val clock = BroadcastFrameClock()
    private val ui = Handler(Looper.getMainLooper()).asCoroutineDispatcher() + clock
    private val scope = CoroutineScope(ui)
    private val recomposer = Recomposer(ui)
    private val hints = mutableStateOf(false)
    private val dock = DockState(listOf("dashboard", "timetable", MoreMenu.ROUTE), listOf("settings"))
    private var opened: String? = null

    @Before fun open() {
        controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        val commit: (List<String>, List<String>, (Boolean) -> Unit) -> Unit = { bar, panel, done -> dock.sync(bar, panel); done(true) }
        controller.get().setContentView(ComposeView(controller.get()).apply {
            setParentCompositionContext(recomposer)
            setContent {
                MaterialTheme {
                    CompositionLocalProvider(LocalPersonalization provides Personalization(hints = hints.value)) {
                        Box(Modifier.fillMaxSize()) {
                            Column(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f).fillMaxWidth()) { MorePanel("dashboard", dock, { opened = it }, commit) }
                                ElektronBottomBar("dashboard", { opened = it }, dock, commit)
                            }
                            DockDragLayer(dock, "dashboard")
                        }
                    }
                }
            }
        })
        dock.open = true
        frames()
    }

    @After fun close() {
        controller.pause().stop().destroy()
        recomposer.cancel()
        scope.cancel()
    }

    private fun show(bar: List<String>, panel: List<String>): Rect { dock.sync(bar, panel); frames(); return dock.panelRect }

    @Test fun widthFollowsTheNumberOfIcons() {
        val bar = listOf("dashboard", MoreMenu.ROUTE)
        // Komórka: (360 - 2 x 12 - 2 x 8) / 4 = 80; panel: ikony i 2 x 8 odstępu.
        assertEquals(96f, show(bar, listOf("settings")).width, 1f)
        assertEquals(176f, show(bar, listOf("settings", "transit")).width, 1f)
        assertEquals(256f, show(bar, listOf("settings", "transit", "timetable")).width, 1f)
        assertEquals(336f, show(bar, listOf("settings", "transit", "timetable", "announcements")).width, 1f)
        val five = show(bar, listOf("settings", "transit", "timetable", "announcements", "substitutions"))
        assertEquals(336f, five.width, 1f)
        // Z podpowiedzią cała szerokość - tekst potrzebuje miejsca.
        val two = show(bar, listOf("settings", "transit"))
        hints.value = true; frames()
        assertEquals(336f, dock.panelRect.width, 1f)
        assertTrue(dock.panelRect.height > two.height)
    }

    @Test fun panelStandsOverTheMoreButtonAndInsideTheScreen() {
        val middle = show(listOf("dashboard", MoreMenu.ROUTE, "timetable"), listOf("settings"))
        assertEquals(180f, middle.center.x, 1f)
        // "Więcej" na skraju: panel nie wychodzi poza margines, a ikona zostaje cała w panelu.
        val right = show(listOf("dashboard", "timetable", "substitutions", "transit", MoreMenu.ROUTE), listOf("settings", "announcements"))
        assertEquals(348f, right.right, 1f)
        listOf("Ustawienia", "Ogłoszenia").forEach { assertTrue(it, right.inflate(1f).contains(node(it).topLeft) && right.inflate(1f).contains(node(it).bottomRight)) }
        val left = show(listOf(MoreMenu.ROUTE, "dashboard", "timetable", "substitutions", "transit"), listOf("settings", "announcements"))
        assertEquals(12f, left.left, 1f)
    }

    @Test fun widthChangesSmoothly() {
        val bar = listOf("dashboard", MoreMenu.ROUTE)
        val from = show(bar, listOf("settings")).width
        dock.sync(bar, listOf("settings", "transit", "timetable"))
        val widths = (1..40).map { frames(1); dock.panelRect.width }
        assertTrue("Klatki pośrednie: $widths", widths.count { it > from + 2f && it < 254f } >= 5)
        assertTrue(widths.zipWithNext().all { (a, b) -> b >= a - 0.5f })
        assertEquals(256f, widths.last(), 1f)
    }

    @Test fun touchBesideTheNarrowPanelClosesIt() {
        val panel = dock.panelRect
        touch(Offset(panel.left - 40f, panel.center.y))
        assertFalse(dock.open)
        assertEquals(null, opened)
    }

    /** Przyciemnienie pod panelem obejmuje też pasek stanu - bez jasnego paska u góry. */
    @Test fun screenIsDimmedUpToTheTopEdge() {
        val other = DockState(listOf("dashboard", MoreMenu.ROUTE), listOf("settings"))
        ComposeHost { MaterialTheme {
            Box(Modifier.fillMaxSize().background(Color.White)) {
                Box(Modifier.fillMaxSize().padding(top = 24.dp)) { MorePanel("dashboard", other, {}, { _, _, _ -> }, topInset = 24.dp) }
            }
        } }.use { host ->
            host.frames()
            assertEquals(android.graphics.Color.WHITE, host.picture().getPixel(20, 4))
            other.open = true; host.frames()
            val picture = host.picture()
            assertEquals(picture.getPixel(20, 60), picture.getPixel(20, 4))
            assertEquals(173f, android.graphics.Color.red(picture.getPixel(20, 4)).toFloat(), 2f)
        }
    }

    @Test fun iconFromTheNarrowPanelGoesToTheBar() {
        show(listOf("dashboard", "timetable", MoreMenu.ROUTE), listOf("settings", "transit"))
        drag(node("Przejazdy").center, Offset(20f, dock.barRect.center.y))
        assertEquals(listOf("settings"), dock.savedPanel)
        assertEquals("transit", dock.savedBar.first())
        assertFalse(dock.open)
    }

    @Test fun iconFromTheBarGoesToTheNarrowPanelWhichDoesNotShrinkUnderTheFinger() {
        val before = dock.panelRect
        var narrowest = Float.MAX_VALUE
        drag(node("Plan").center, before.center) { narrowest = minOf(narrowest, dock.panelRect.width) }
        assertTrue("$narrowest", narrowest >= before.width - 1f)
        assertEquals(setOf("settings", "timetable"), dock.savedPanel.toSet())
        assertEquals(listOf("dashboard", MoreMenu.ROUTE), dock.savedBar)
        assertEquals(176f, dock.panelRect.width, 1f)
    }

    @Test fun iconDropsIntoTheEmptyPanel() {
        val empty = show(listOf("dashboard", "timetable", MoreMenu.ROUTE), emptyList())
        // Blisko krawędzi: panel zwężony do jednej ikony już by tu nie sięgał, a ikona skakałaby między nim a paskiem.
        val inPanel = mutableListOf<Boolean>()
        drag(node("Plan").center, Offset(empty.left + 10f, empty.center.y)) { inPanel += "timetable" in dock.panel }
        assertTrue("$inPanel", inPanel.dropWhile { !it }.let { it.size >= 8 && it.all { inside -> inside } })
        assertEquals(listOf("timetable"), dock.savedPanel)
        assertEquals(96f, dock.panelRect.width, 1f)
    }

    private fun send(action: Int, at: Offset, down: Long) {
        val finger = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER }
        val place = MotionEvent.PointerCoords().apply { x = at.x; y = at.y; pressure = 1f; size = 1f }
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 1, arrayOf(finger), arrayOf(place),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
        decor.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun touch(at: Offset) {
        val down = SystemClock.uptimeMillis()
        send(MotionEvent.ACTION_DOWN, at, down); frames(2)
        send(MotionEvent.ACTION_UP, at, down); frames()
    }

    private fun drag(from: Offset, to: Offset, onMove: () -> Unit = {}) {
        val down = SystemClock.uptimeMillis()
        send(MotionEvent.ACTION_DOWN, from, down); frames(45)
        assertTrue("Przytrzymanie nie złapało ikony", dock.dragging)
        for (i in 1..12) { send(MotionEvent.ACTION_MOVE, from + (to - from) * (i / 12f), down); frames(3); onMove() }
        // Trzymany palec zawsze trochę drży.
        for (i in 1..8) { send(MotionEvent.ACTION_MOVE, to + Offset(i % 2f, 0f), down); frames(3); onMove() }
        send(MotionEvent.ACTION_UP, to, down); frames(60)
    }

    private fun node(description: String): Rect = roots(decor).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }
        .first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { text -> text == description } == true }.boundsInWindow

    private fun roots(view: View): List<RootForTest> = when (view) {
        is RootForTest -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { roots(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun frames(count: Int = 60) = repeat(count) {
        Snapshot.sendApplyNotifications()
        clock.sendFrame(SystemClock.uptimeMillis() * 1_000_000)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        decor.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)))
    }
}
