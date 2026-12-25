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
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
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

    /** Ekran narysowany tak, jak w tej klatce (bez okien nad nim). */
    fun picture(): Bitmap = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888).also { screen.draw(Canvas(it)) }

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

    private fun exact(text: String): SemanticsNode =
        windows().flatMap(::roots).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false) }
            .firstOrNull { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }
            ?: throw AssertionError("Brak napisu: $text\n${texts()}")

    /** Napis [text] tak, jak został złożony na ekranie: wielkość, wiersze, obcięcie. */
    fun written(text: String): TextLayoutResult =
        mutableListOf<TextLayoutResult>().also { exact(text).config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it) }.single()

    /** Miejsce samego napisu [text], także w środku większego elementu. */
    fun place(text: String): Rect = exact(text).boundsInWindow

    /** Słowa napisu [text] złamane w środku na końcu wiersza, np. "informat|yka". */
    fun broken(text: String): List<String> = written(text).let { layout ->
        (0 until layout.lineCount - 1).map(layout::getLineEnd).filter { text[it - 1].isLetterOrDigit() && text[it].isLetterOrDigit() }
            .map { end -> text.take(end).takeLastWhile(Char::isLetterOrDigit) + "|" + text.drop(end).takeWhile(Char::isLetterOrDigit) }
    }

    /** Klawiatura ekranowa zasłaniająca dolne [height] pikseli ekranu (0 - schowana). */
    fun keyboard(height: Int) {
        view.dispatchApplyWindowInsets(WindowInsets.Builder().setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, height))
            .setVisible(WindowInsets.Type.ime(), height > 0).build())
        frames()
    }

    /** Część ekranu, która przewija napis [part] (np. tekst okna). */
    private fun area(part: String) = generateSequence(node(part)) { it.parent }.first { SemanticsActions.ScrollBy in it.config }

    /** Przewija bez palca to, w czym jest napis [part]: [by] pikseli w dół (ujemne - w górę), bez [by] do końca. */
    fun scrollText(part: String, by: Float = 4000f) { area(part).config[SemanticsActions.ScrollBy].action!!.invoke(0f, by); frames() }

    /** Czytnik ekranu przewija o stronę to, w czym jest napis [part]. */
    fun readerScroll(part: String, forward: Boolean): Boolean {
        val node = area(part)
        val root = windows().flatMap(::roots).first { root -> root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).any { it.id == node.id } }
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        return (root as View).accessibilityNodeProvider.performAction(node.id, action, null).also { frames() }
    }

    /** Przyciski bez nazwy: czytnik ekranu mówi o nich tylko „bez etykiety”. */
    fun unnamed(): List<SemanticsNode> = nodes().filter { SemanticsActions.OnClick in it.config && label(it).isBlank() }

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

    /** Powolne przeciągnięcie palcem i puszczenie. */
    fun drag(from: Offset, to: Offset) {
        press(from); frames(2)
        for (step in 1..10) { moveTo(lerp(from, to, step / 10f)); frames(2) }
        release(to); frames()
    }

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
