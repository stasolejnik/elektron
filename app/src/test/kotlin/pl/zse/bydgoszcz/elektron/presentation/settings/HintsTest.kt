package pl.zse.bydgoszcz.elektron.presentation.settings

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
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
import pl.zse.bydgoszcz.elektron.domain.model.NoteReminderSettings
import pl.zse.bydgoszcz.elektron.domain.model.NoteRetention
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.common.Personalization
import java.time.Duration

/** Ukrycie podpowiedzi zdejmuje objaśnienia, a stany i błędy zostawia. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h1200dp-xhdpi")
class HintsTest {
    private lateinit var controller: ActivityController<ComponentActivity>
    private val decor: View get() = controller.get().window.decorView
    private val clock = BroadcastFrameClock()
    private val ui = Handler(Looper.getMainLooper()).asCoroutineDispatcher() + clock
    private val scope = CoroutineScope(ui)
    private val recomposer = Recomposer(ui)
    private val hints = mutableStateOf(true)

    @Before fun open() {
        controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        controller.get().setContentView(ComposeView(controller.get()).apply {
            setParentCompositionContext(recomposer)
            setContent {
                MaterialTheme {
                    CompositionLocalProvider(LocalPersonalization provides Personalization(hints = hints.value)) {
                        Column {
                            // Błąd odczytu notatek (ready = false) nie jest podpowiedzią.
                            NoteRemindersSection(enabled = false, ready = false, timing = NoteReminderSettings(), onTimingChange = {},
                                onResume = {}, onChange = {}, retention = NoteRetention.FOREVER, onRetention = {}, onOpenNotes = {})
                            BackgroundSection()
                        }
                    }
                }
            }
        })
        frames()
    }

    @After fun close() {
        controller.pause().stop().destroy()
        recomposer.cancel()
        scope.cancel()
    }

    @Test fun hidingHintsKeepsStatesAndActions() {
        assertTrue(shows(NOTE_HINT))
        assertTrue(shows(BACKGROUND_HINT))
        assertTrue(shows(READ_ERROR))

        hints.value = false
        frames()
        assertFalse(shows(NOTE_HINT))
        assertFalse(shows(BACKGROUND_HINT))
        assertTrue(shows(READ_ERROR))
        assertTrue(shows("Wyłącz optymalizację baterii"))

        hints.value = true
        frames()
        assertTrue(shows(NOTE_HINT))
    }

    private fun shows(text: String) = roots(decor).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false) }
        .any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { text in it.text } }

    private fun roots(view: View): List<RootForTest> = when (view) {
        is RootForTest -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { roots(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun frames() = repeat(20) {
        Snapshot.sendApplyNotifications()
        clock.sendFrame(SystemClock.uptimeMillis() * 1_000_000)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        decor.draw(Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)))
    }

    private companion object {
        const val NOTE_HINT = "Przytrzymaj przyszłą lekcję, żeby dodać notatkę."
        const val BACKGROUND_HINT = "Ustaw „Bez ograniczeń”"
        const val READ_ERROR = "Nie udało się jeszcze odczytać notatek."
    }
}
