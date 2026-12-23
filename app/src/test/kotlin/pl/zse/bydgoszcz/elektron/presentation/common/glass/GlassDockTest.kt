package pl.zse.bydgoszcz.elektron.presentation.common.glass

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.domain.model.MoreMenu
import pl.zse.bydgoszcz.elektron.presentation.common.DockDragLayer
import pl.zse.bydgoszcz.elektron.presentation.common.DockState
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronBottomBar
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.common.MorePanel
import pl.zse.bydgoszcz.elektron.presentation.common.Personalization
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Szklany pasek i panel "Więcej": układanie zakładek działa, choć wymiary paska zależą od ich liczby. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class GlassDockTest {
    private val dock = DockState(listOf("dashboard", "timetable", MoreMenu.ROUTE), listOf("settings"))
    private var opened: String? = null
    private lateinit var host: ComposeHost

    @Before fun open() {
        val commit: (List<String>, List<String>, (Boolean) -> Unit) -> Unit = { bar, panel, done -> dock.sync(bar, panel); done(true) }
        host = ComposeHost {
            ElektronTheme(darkTheme = true, glass = GlassSetting(enabled = true)) {
                CompositionLocalProvider(LocalPersonalization provides Personalization(hints = false)) {
                    Box(Modifier.fillMaxSize()) {
                        MorePanel("dashboard", dock, { opened = it }, commit, bottomInset = 80.dp)
                        Box(Modifier.align(Alignment.BottomCenter)) { ElektronBottomBar("dashboard", { opened = it }, dock, commit) }
                        DockDragLayer(dock, "dashboard")
                    }
                }
            }
        }
    }

    @After fun close() = host.close()

    private fun show(bar: List<String>, panel: List<String>, more: Boolean = false) { dock.sync(bar, panel); dock.open = more; host.frames() }

    private fun drag(from: Offset, to: Offset) {
        host.press(from); host.frames(45)
        assertTrue("Przytrzymanie nie złapało zakładki", dock.dragging)
        for (i in 1..12) { host.moveTo(from + (to - from) * (i / 12f)); host.frames(3) }
        // Trzymany palec zawsze trochę drży.
        for (i in 1..8) { host.moveTo(to + Offset(i % 2f, 0f)); host.frames(3) }
        host.release(to); host.frames()
    }

    @Test fun tabGoesFromTheBarToThePanelAlthoughTheBarGetsNarrower() {
        for (bar in listOf(listOf("dashboard", "timetable", MoreMenu.ROUTE), listOf("dashboard", "timetable", "substitutions", "announcements", MoreMenu.ROUTE))) {
            show(bar, listOf("settings"), more = true)
            val before = dock.barRect.width
            drag(host.node("Plan").boundsInWindow.center, dock.panelRect.center)
            assertEquals(bar - "timetable", dock.savedBar)
            assertEquals(setOf("settings", "timetable"), dock.savedPanel.toSet())
            assertTrue("$before ${dock.barRect.width}", dock.barRect.width != before)
        }
    }

    @Test fun tabGoesFromThePanelToTheBar() {
        show(listOf("dashboard", "timetable", MoreMenu.ROUTE), listOf("settings", "transit"), more = true)
        drag(host.node("Przejazdy").boundsInWindow.center, Offset(dock.barRect.left + 5f, dock.barRect.center.y))
        assertEquals(listOf("transit", "dashboard", "timetable", MoreMenu.ROUTE), dock.savedBar)
        assertEquals(listOf("settings"), dock.savedPanel)
        assertFalse(dock.open)
    }

    @Test fun tabsChangePlacesInTheBar() {
        show(listOf("dashboard", "timetable", "substitutions", MoreMenu.ROUTE), listOf("settings"))
        drag(host.node("Plan").boundsInWindow.center, host.node("Zastępstwa").boundsInWindow.center)
        assertEquals(listOf("dashboard", "substitutions", "timetable", MoreMenu.ROUTE), dock.savedBar)
    }

    @Test fun touchOpensTheTabAndThePanel() {
        show(listOf("dashboard", "timetable", MoreMenu.ROUTE), listOf("settings"))
        host.touch(host.node("Plan").boundsInWindow.center)
        assertEquals("timetable", opened)
        host.touch(host.node("Więcej, ").boundsInWindow.center)
        assertTrue(dock.open)
        // Panel stoi nad "Więcej", także gdy pasek jest węższy niż ekran, i nie wychodzi poza jego boki.
        val more = host.node("Więcej, ").boundsInWindow
        assertTrue("${dock.panelRect} $more", dock.panelRect.right <= 344.5f && dock.panelRect.left <= more.center.x && more.center.x <= dock.panelRect.right)
        host.touch(Offset(20f, 60f))
        assertFalse(dock.open)
    }
}
