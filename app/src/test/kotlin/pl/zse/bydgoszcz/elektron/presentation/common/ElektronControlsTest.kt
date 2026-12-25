package pl.zse.bydgoszcz.elektron.presentation.common

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.presentation.settings.PercentRow
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Te same elementy w zwykłym wyglądzie i w motywie "Szkło" tak samo działają i tak samo opisują się w TalkBack. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class ElektronControlsTest {
    private val looks = listOf(GlassSetting(enabled = false), GlassSetting(enabled = true))

    private fun SemanticsNode.click() { config[SemanticsActions.OnClick].action!!.invoke() }

    @Test fun switchAndSegmentsKeepTheirRolesAndStates() = looks.forEach { look ->
        var on by mutableStateOf(false)
        var option by mutableIntStateOf(0)
        ComposeHost {
            ElektronTheme(darkTheme = false, glass = look) {
                Column {
                    ElektronSwitch(on, { on = it }, Modifier.semantics { contentDescription = "Przełącznik" })
                    ElektronSegments(listOf("Auto", "Jasny", "Ciemny"), option, { option = it }, Modifier.fillMaxWidth())
                }
            }
        }.use { host ->
            fun switch() = host.node("Przełącznik")
            assertEquals(Role.Switch, switch().config[SemanticsProperties.Role])
            assertEquals(ToggleableState.Off, switch().config[SemanticsProperties.ToggleableState])
            // Wygodny obszar dotyku także przy mniejszym, szklanym przełączniku.
            assertTrue("$look ${switch().touchBoundsInRoot}", switch().touchBoundsInRoot.height >= 48f)
            host.touch(switch().touchBoundsInRoot.center)
            assertTrue("$look", on)
            assertEquals(ToggleableState.On, switch().config[SemanticsProperties.ToggleableState])

            assertEquals(Role.RadioButton, host.node("Ciemny").config[SemanticsProperties.Role])
            host.touch(host.node("Ciemny").boundsInWindow.center)
            assertEquals("$look", 2, option)
            assertEquals(listOf(false, false, true), listOf("Auto", "Jasny", "Ciemny").map { host.node(it).config[SemanticsProperties.Selected] })
        }
    }

    /**
     * Przy dużych literach napisy maleją razem: najdłuższy wyznacza wielkość wszystkich i żaden nie jest ucięty ("Tydzie"),
     * także na wąskim miejscu obok ikon. Nie są przy tym mniejsze niż przy zwykłych literach.
     */
    @Test fun segmentLabelsShrinkTogether() = looks.forEach { look ->
        val cases = listOf(listOf("Dzień", "Tydzień") to listOf(300, 176), listOf("Nauczyciele", "Sale", "Wolne sale") to listOf(300),
            listOf("Auto", "Jasny", "Ciemny") to listOf(300, 256))
        for ((labels, places) in cases) for (place in places) for (tabs in listOf(false, true)) {
            val widths = listOf(1f, 1.3f, 2f).map { letters ->
                ComposeHost {
                    ElektronTheme(darkTheme = true, glass = look) {
                        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, letters)) {
                            // Zewnętrzny Box zajmuje cały ekran - bez niego szerokość wewnętrznego nie miałaby znaczenia.
                            Box {
                                Box(Modifier.width(place.dp)) {
                                    if (tabs) PlanTabs(labels, 0, {}, Modifier.fillMaxWidth())
                                    else ElektronSegments(labels, 0, {}, Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }.use { host ->
                    val written = labels.map(host::written)
                    val name = "$look zakładki=$tabs $place dp x$letters $labels ${written.map { it.size }}"
                    assertEquals(name, 1, written.map { it.size.height }.distinct().size)
                    assertTrue(name, written.all { it.lineCount == 1 && !it.hasVisualOverflow })
                    written.map { it.size.width }
                }
            }
            assertTrue("$look zakładki=$tabs $place dp $labels $widths",
                widths.drop(1).all { larger -> larger.zip(widths.first()).all { (a, b) -> a >= b * 0.93f } })
        }
    }

    @Test fun percentSliderSavesEveryStepOrOnlyTheLastOne() = looks.forEach { look ->
        for (live in listOf(true, false)) {
            var saved by mutableIntStateOf(50)
            val saves = mutableListOf<Int>()
            ComposeHost {
                ElektronTheme(darkTheme = true, glass = look) {
                    PercentRow("Przezroczystość", saved, "Suwak", live = live) { saves += it; saved = it }
                }
            }.use { host ->
                fun slider() = host.node("Suwak")
                val range = slider().config[SemanticsProperties.ProgressBarRangeInfo]
                assertEquals(50f, range.current, 0.01f)
                assertEquals(0f..100f, range.range)

                val bounds = slider().boundsInWindow
                host.press(bounds.center); host.frames(2)
                for (i in 1..10) { host.moveTo(bounds.center.copy(x = bounds.center.x + bounds.width * 0.03f * i)); host.frames(2) }
                val end = bounds.center.copy(x = bounds.center.x + bounds.width * 0.3f)
                // Uchwyt idzie za palcem także wtedy, gdy zapis czeka na puszczenie.
                assertTrue("$look $live", slider().config[SemanticsProperties.ProgressBarRangeInfo].current in 75f..90f)
                if (live) assertTrue("$look $saves", saves.size >= 4) else assertTrue("$look $saves", saves.isEmpty())
                host.release(end); host.frames()
                // Skok co 5%, bez cofania po puszczeniu.
                assertTrue("$look $live $saves", saves.all { it % 5 == 0 } && saves.zipWithNext().all { (a, b) -> b > a })
                assertTrue("$look $live $saved", saved in 75..90)
                assertEquals(saved.toFloat(), slider().config[SemanticsProperties.ProgressBarRangeInfo].current, 0.01f)
                host.node("$saved%")

                // Zmiana z zewnątrz (np. przywrócone ustawienia) przesuwa uchwyt.
                saved = 20; host.frames(120)
                assertEquals(20f, slider().config[SemanticsProperties.ProgressBarRangeInfo].current, 0.01f)
                // TalkBack ustawia wartość wprost.
                slider().config[SemanticsActions.SetProgress].action!!.invoke(35f); host.frames()
                assertEquals(35, saved)
            }
        }
    }

    @Test fun dialogButtonsWork() = looks.forEach { look ->
        val pressed = mutableListOf<String>()
        ComposeHost {
            ElektronTheme(darkTheme = true, glass = look) {
                ElektronDialog(onDismissRequest = {}, title = { Text("Usunąć notatkę?") }, text = { Text("Nie da się jej przywrócić.") },
                    confirmButton = { ElektronTextButton({ pressed += "Usuń" }, destructive = true) { Text("Usuń") } },
                    dismissButton = { ElektronTextButton({ pressed += "Anuluj" }) { Text("Anuluj") } })
            }
        }.use { host ->
            host.node("Usunąć notatkę?"); host.node("Nie da się jej przywrócić.")
            host.node("Anuluj").click(); host.node("Usuń").click()
            assertEquals("$look", listOf("Anuluj", "Usuń"), pressed)
            assertEquals(Role.Button, host.node("Anuluj").config[SemanticsProperties.Role])
        }
    }

    /** Przy największych literach okno jest niższe od swojego tekstu. Dawniej był ucięty w połowie, bez możliwości doczytania. */
    @Test fun longDialogTextScrollsToTheEnd() {
        RuntimeEnvironment.setFontScale(2f)
        val message = "Znikną klasa, grupy, notatki, ulubione ogłoszenia, przystanki i ustawienia. ".repeat(6).trim()
        looks.forEach { look ->
            ComposeHost {
                ElektronTheme(darkTheme = false, glass = look) {
                    ElektronDialog(onDismissRequest = {}, title = { Text("Usunąć wszystkie dane?") }, text = { DialogText(message) },
                        confirmButton = { ElektronTextButton({}, destructive = true) { Text("Usuń wszystko") } },
                        dismissButton = { ElektronTextButton({}) { Text("Anuluj") } })
                }
            }.use { host ->
                val text = host.written(message)
                assertTrue("$look ${text.size} z ${text.multiParagraph.height}", text.size.height >= text.multiParagraph.height - 1)
                // Widać część tekstu, resztę da się przewinąć do samego końca, a przyciski cały czas zostają na ekranie.
                fun scroll() = host.node(message).config[SemanticsProperties.VerticalScrollAxisRange]
                val shown = host.node(message).boundsInWindow.height
                assertTrue("$look $shown z ${text.size}", shown < text.size.height)
                assertEquals("$look", text.size.height - shown, scroll().maxValue(), 1f)
                host.scrollText(message)
                assertEquals("$look", scroll().maxValue(), scroll().value(), 1f)
                assertTrue("$look", host.node("Usuń wszystko").boundsInWindow.height >= 48f && host.node("Anuluj").boundsInWindow.height >= 48f)
                assertTrue("$look", SemanticsProperties.Heading in host.node("Usunąć wszystkie dane?").config)
            }
        }
    }
}
