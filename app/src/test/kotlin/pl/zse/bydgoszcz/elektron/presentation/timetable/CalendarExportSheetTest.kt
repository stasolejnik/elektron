package pl.zse.bydgoszcz.elektron.presentation.timetable

import android.app.Application
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Eksport do kalendarza w czytniku ekranu. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h740dp-mdpi")
class CalendarExportSheetTest {
    /** Zakres i przypomnienie to wybór jednej z opcji. Przy przypomnieniu czytnik podawał dawniej sam napis, bez rodzaju. */
    @Test fun everyChoiceIsARadioButton() = ComposeHost {
        ElektronTheme(darkTheme = false) { CalendarExportSheet({ awaitCancellation() }, emptyMap(), onDismiss = {}) }
    }.use { host ->
        val choices = host.nodes().filter { SemanticsProperties.Selected in it.config }
        assertTrue("${choices.map(host::label)}", listOf("Bez", "5 min", "10 min", "15 min").all { it in choices.map(host::label) })
        assertEquals(emptyList<String>(), choices.filter { it.config.getOrElseNullable(SemanticsProperties.Role) { null } != Role.RadioButton }.map(host::label))

        host.node("10 min").config[SemanticsActions.OnClick].action!!.invoke(); host.frames()
        assertEquals(listOf("10 min"), listOf("Bez", "5 min", "10 min", "15 min").filter { host.node(it).config[SemanticsProperties.Selected] })
        assertEquals(emptyList<String>(), host.unnamed().map { "${it.boundsInWindow}" })
    }
}
