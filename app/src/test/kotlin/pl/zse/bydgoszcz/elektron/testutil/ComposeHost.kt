package pl.zse.bydgoszcz.elektron.testutil

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Insets
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * Treść Compose w teście: klatki, dotyk i odczyt tego, co widać na ekranie i w oknach nad nim.
 * Czas ekranu płynie tylko w [frames] (jedna klatka to 16 ms).
 */
class ComposeHost(content: @Composable () -> Unit) : AutoCloseable {
    private val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    private val clock = BroadcastFrameClock()
    private val ui = Handler(Looper.getMainLooper()).asCoroutineDispatcher() + clock
    private val scope = CoroutineScope(ui)
    private val recomposer = Recomposer(ui)
    private val screen: View get() = controller.get().window.decorView
    private val view = ComposeView(controller.get()).apply {
        setParentCompositionContext(recomposer)
        setContent(content)
    }

    init {
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        controller.get().setContentView(view)
        frames()
    }

    override fun close() {
        controller.pause().stop().destroy()
        recomposer.cancel()
        scope.cancel()
    }

    fun frames(count: Int = 60) = repeat(count) {
        Snapshot.sendApplyNotifications()
        clock.sendFrame(SystemClock.uptimeMillis() * 1_000_000)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        // Układ i pomiar robią się dopiero przy rysowaniu.
        windows().forEach { it.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))) }
    }

    /** Czeka na skutek pracy w tle (baza, ustawienia): klatki i prawdziwy czas. */
    fun until(what: String, check: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!check()) {
            if (System.nanoTime() > end) throw AssertionError("Nie doczekano się: $what\n${texts()}")
            frames(1)
            Thread.sleep(5)
        }
    }

    fun nodes(): List<SemanticsNode> = windows().flatMap(::roots).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }

    fun texts(): List<String> = nodes().map(::label).filter { it.isNotBlank() }

    /** Pierwszy element z napisem albo opisem dla TalkBack zawierającym [part]. */
    fun find(part: String): SemanticsNode? = nodes().firstOrNull { part in label(it) }

    fun node(part: String): SemanticsNode = find(part) ?: throw AssertionError("Brak na ekranie: $part\n${texts()}")

    /** Opis dla TalkBack i napisy elementu. */
    fun label(node: SemanticsNode): String = (node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }).joinToString(" ")

    /** Napis [text] tak, jak został złożony na ekranie: wielkość, wiersze, obcięcie. */
    fun written(text: String): TextLayoutResult {
        val node = windows().flatMap(::roots).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false) }
            .firstOrNull { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }
            ?: throw AssertionError("Brak napisu: $text\n${texts()}")
        return mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it) }.single()
    }

    /** Klawiatura ekranowa zasłaniająca dolne [height] pikseli ekranu (0 - schowana). */
    fun keyboard(height: Int) {
        view.dispatchApplyWindowInsets(WindowInsets.Builder().setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, height))
            .setVisible(WindowInsets.Type.ime(), height > 0).build())
        frames()
    }

    /** Przewija najdłuższą listę do samego końca. */
    fun scrollToEnd() {
        val list = nodes().filter { SemanticsActions.ScrollToIndex in it.config }.maxBy { it.size.height }
        repeat(6) { list.config[SemanticsActions.ScrollBy].action!!.invoke(0f, 4000f); frames() }
    }

    private var pressed = 0L

    fun press(at: Offset) { pressed = SystemClock.uptimeMillis(); send(MotionEvent.ACTION_DOWN, at) }
    fun moveTo(at: Offset) = send(MotionEvent.ACTION_MOVE, at)
    fun release(at: Offset) = send(MotionEvent.ACTION_UP, at)
    fun touch(at: Offset) { press(at); frames(2); release(at); frames() }

    private fun send(action: Int, at: Offset) {
        val finger = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER }
        val place = MotionEvent.PointerCoords().apply { x = at.x; y = at.y; pressure = 1f; size = 1f }
        val event = MotionEvent.obtain(pressed, SystemClock.uptimeMillis(), action, 1, arrayOf(finger), arrayOf(place),
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
        windows().last().dispatchTouchEvent(event)
        event.recycle()
    }

    /** Ekran i otwarte nad nim okna, od spodu. */
    private fun windows(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        val views = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<*>
        return listOf(screen) + views.filterIsInstance<View>().filter { it !== screen && it.isShown }
    }

    private fun roots(view: View): List<RootForTest> = when (view) {
        is RootForTest -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { roots(view.getChildAt(it)) }
        else -> emptyList()
    }
}
