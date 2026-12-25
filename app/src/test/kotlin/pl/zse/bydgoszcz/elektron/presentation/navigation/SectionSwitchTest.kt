package pl.zse.bydgoszcz.elektron.presentation.navigation

import android.app.Application
import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.domain.model.MoreMenu
import pl.zse.bydgoszcz.elektron.presentation.common.DockState
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronBottomBar
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import pl.zse.bydgoszcz.elektron.presentation.common.MorePanel
import pl.zse.bydgoszcz.elektron.presentation.common.Personalization
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Przechodzenie między zakładkami: pasek pokazuje cel od dotknięcia, a liczy się ostatni wybór. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class SectionSwitchTest {
    private val routes = listOf("dashboard", "timetable", "substitutions", "announcements", "transit", "settings")
    private val dock = DockState(routes.take(4) + MoreMenu.ROUTE, routes.drop(4))
    private lateinit var pager: PagerState
    private lateinit var sections: SectionSwitch

    private fun app(glass: Boolean = true) = ComposeHost {
        val scope = rememberCoroutineScope()
        pager = rememberPagerState { routes.size }
        sections = remember { SectionSwitch(pager, scope) { routes } }
        ElektronTheme(darkTheme = true, glass = GlassSetting(enabled = glass)) {
            CompositionLocalProvider(LocalPersonalization provides Personalization(hints = false)) {
                Box(Modifier.fillMaxSize()) {
                    HorizontalPager(pager, Modifier.fillMaxSize().graphicsLayer { alpha = sections.alpha }) { Box(Modifier.fillMaxSize()) }
                    MorePanel(sections.current, dock, { sections.go(it) }, { _, _, _ -> }, bottomInset = 80.dp)
                    Box(Modifier.align(Alignment.BottomCenter)) { ElektronBottomBar(sections.current, { sections.go(it) }, dock, { _, _, _ -> }) }
                }
            }
        }
    }

    private fun ComposeHost.tap(name: String) { val at = node(name).boundsInWindow.center; press(at); frames(1); release(at) }

    /** Zakładki paska zaznaczone na ekranie. */
    private fun ComposeHost.marked() = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab &&
        it.config.getOrNull(SemanticsProperties.Selected) == true && "W Więcej" !in it.config.getOrNull(SemanticsProperties.StateDescription).orEmpty()
    }.map { label(it).substringBefore(',') }

    /** Środek narysowanej kapsułki zaznaczenia jako część szerokości paska: jaśniejszy odcinek tuż pod podpisami. */
    private fun ComposeHost.pill(): Float {
        val bar = dock.barRect
        val picture = picture()
        val row = (bar.left.toInt() + 4 until bar.right.toInt() - 4).associateWith { Color.green(picture.getPixel(it, bar.bottom.toInt() - 5)) }
        val lit = row.filterValues { it > row.values.min() * 1.12f }.keys
        return ((lit.min() + lit.max() + 1) / 2f - bar.left) / bar.width
    }

    // Zaznaczenie jechało z "Więcej" do poprzedniej zakładki i zaraz wracało.
    @Test fun tabChosenInMoreKeepsMoreMarked() {
        for (glass in listOf(true, false)) for (name in listOf("Ustawienia", "Przejazdy")) app(glass).use { host ->
            host.tap("Więcej, "); host.frames()
            host.tap(name)
            host.frames(1)
            val marked = (1..40).map { host.frames(1); host.marked() }
            assertEquals("$name, szkło: $glass", listOf(listOf("Więcej")), marked.distinct())
            assertEquals(routes[pager.currentPage], if (name == "Ustawienia") "settings" else "transit")
        }
    }

    @Test fun glassPillGoesStraightToTheChosenTab() = app().use { host ->
        // Środki pięciu zakładek paska: 0,1 - "Start", 0,9 - "Więcej".
        fun path(name: String): List<Float> { host.tap(name); return (1..45).map { host.frames(1); host.pill() } }
        val there = path("Więcej, ")
        assertTrue("$there", there.first() < 0.12f && there.last() in 0.88f..0.92f)
        val chosen = path("Ustawienia")
        assertTrue("Suwak zjechał z „Więcej”: $chosen", chosen.all { it in 0.88f..0.92f })
        val back = path("Strona główna")
        assertTrue("Suwak czekał na stronę albo zawrócił: $back", back[5] < 0.5f && back.last() in 0.08f..0.12f && back.zipWithNext().all { (a, b) -> b < a + 0.02f })
    }

    // Do dalszej zakładki zaznaczenie ruszało dopiero po wygaszeniu strony.
    @Test fun farTabIsMarkedAtOnce() = app().use { host ->
        host.tap("Ogłoszenia"); host.frames(1)
        assertEquals("announcements", sections.current)
        assertEquals(0, pager.currentPage)
        host.frames(1)
        assertEquals(listOf("Ogłoszenia"), host.marked())
        host.frames()
        assertEquals(3, pager.currentPage)
        assertEquals(listOf("Ogłoszenia"), host.marked())
    }

    @Test fun lastChosenTabOpensHoweverQuickly() = app().use { host ->
        val lost = mutableListOf<String>()
        val pairs = listOf("announcements" to "announcements", "announcements" to "timetable", "announcements" to "dashboard",
            "announcements" to "substitutions", "timetable" to "announcements", "timetable" to "substitutions", "timetable" to "dashboard")
        for ((first, second) in pairs) for (gap in 0..21) {
            sections.go("dashboard"); host.frames()
            sections.go(first); host.frames(gap); sections.go(second)
            assertEquals(second, sections.current)
            host.frames()
            if (routes[pager.currentPage] != second || sections.current != second || sections.alpha != 1f) lost += "$first, po $gap kl. $second"
        }
        assertEquals(emptyList<String>(), lost)
    }

    @Test fun nearTabSlidesAndFarTabFadesWithoutShowingOthers() = app().use { host ->
        fun path(route: String) = buildList { sections.go(route); repeat(60) { host.frames(1); add(Triple(pager.currentPage, pager.currentPageOffsetFraction, sections.alpha)) } }
        val near = path("timetable")
        assertTrue(near.any { it.second != 0f } && near.all { it.third == 1f })
        val far = path("settings")
        assertEquals(listOf(1, 5), far.map { it.first }.distinct())
        assertTrue(far.all { it.second == 0f } && far.first { it.first == 5 }.third < 0.1f && far.last().third == 1f)
    }

    @Test fun fingerTakesOverTheFadingPage() {
        for (wait in listOf(1, 4, 9)) app().use { host ->
            sections.go("announcements"); host.frames(wait)
            host.drag(Offset(300f, 200f), Offset(60f, 200f))
            assertEquals("po $wait", 1f, sections.alpha)
            assertEquals("po $wait", routes[pager.currentPage], sections.current)
        }
    }

    // Przewodnik: "Wstecz" w trakcie przewijania zostawiało na ekranie następną zakładkę.
    @Test fun guideTurnsBackInTheMiddleOfTheSlide() = app().use { host ->
        sections.go("timetable"); host.frames()
        for (gap in 1..12) {
            sections.go("substitutions", slide = true); host.frames(gap); sections.go("timetable", slide = true); host.frames()
            assertEquals("po $gap", 1, pager.currentPage)
        }
        val alphas = buildList { sections.go("settings", slide = true); repeat(60) { host.frames(1); add(sections.alpha) } }
        assertEquals(listOf(1f), alphas.distinct())
        assertEquals(5, pager.currentPage)
    }
}
