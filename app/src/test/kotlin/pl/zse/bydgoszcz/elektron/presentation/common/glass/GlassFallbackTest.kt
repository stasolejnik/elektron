package pl.zse.bydgoszcz.elektron.presentation.common.glass

import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.GlassSetting
import pl.zse.bydgoszcz.elektron.domain.model.LookSetting
import pl.zse.bydgoszcz.elektron.presentation.common.DockState
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronBottomBar
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronDialog
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronScaffold
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTextButton
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronTopBar
import pl.zse.bydgoszcz.elektron.presentation.common.screenPadding
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronShapes
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalGlass
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Looks
import pl.zse.bydgoszcz.elektron.testutil.ComposeHost

/** Motyw "Szkło" otwiera się na każdym Androidzie; rozmycie włącza tylko tam, gdzie działa i nie przeszkadza. */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class GlassFallbackTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var backdrop: GlassBackdrop? = null

    private fun open(glass: GlassSetting = GlassSetting(enabled = true)) = ComposeHost {
        ElektronTheme(darkTheme = true, glass = glass) {
            GlassWindow {
                backdrop = LocalGlassBackdrop.current
                Column {
                    ElektronScaffold(topBar = { ElektronTopBar(title = { Text("Plan") }) }, modifier = Modifier.weight(1f)) {
                        Text("Lekcja", Modifier.padding(screenPadding()))
                    }
                    ElektronBottomBar("dashboard", {}, DockState(listOf("dashboard", "timetable"), emptyList()), { _, _, _ -> })
                }
                ElektronDialog({}, { ElektronTextButton({}) { Text("Zapisz") } }, title = { Text("Pytanie") })
            }
        }
    }

    // Przed Androidem 13 sprawdzanie, czy telefon rozmyje treść, kończyło się wyjątkiem i aplikacja nie wstawała.
    @Config(sdk = [26, 34, 37])
    @Test fun screenBarAndDialogOpenOnEveryAndroid() = open().use { host ->
        listOf("Plan", "Lekcja", "Strona główna", "Pytanie", "Zapisz").forEach { assertNotNull(it, host.find(it)) }
        assertEquals(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU, backdrop != null)
    }

    // Dawniej szkło przy oszczędzaniu baterii robiło się pełne, a suwak przezroczystości nie działał.
    @Test fun batterySaverKeepsTheGlassSeeThrough() {
        fun saver(on: Boolean) {
            shadowOf(app.getSystemService(PowerManager::class.java)).setIsPowerSaveMode(on)
            app.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            shadowOf(Looper.getMainLooper()).idle()
        }
        saver(true)
        assertEquals(GlassBlur.ON, GlassSupport.check(app))
        open().use { host ->
            assertNotNull(backdrop)
            saver(false)
            host.frames()
            saver(true)
            host.frames()
            assertNotNull(backdrop)
            assertNotNull(host.find("Lekcja"))
        }
        // Ten wpis trafia do raportu awarii.
        assertEquals(listOf("Motyw Szkło ${GlassBlur.ON.report}"), ShadowLog.getLogsForTag("Glass").map { it.msg })
    }

    @Test fun blurFollowsTheAndroidSettingAndFullOpacity() {
        assertEquals(GlassBlur.ON, GlassSupport.check(app))
        open(GlassSetting(enabled = true, transparency = 0)).use { assertNull(backdrop) }
        Settings.Global.putInt(app.contentResolver, "disable_window_blurs", 1)
        assertEquals(GlassBlur.SYSTEM, GlassSupport.check(app))
        open().use { assertNull(backdrop) }
    }

    @Test fun usualLookStaysTheSameUntilTheThemeIsOn() {
        val seen = mutableListOf<String>()
        for (dark in listOf(true, false)) ComposeHost {
            ElektronTheme(darkTheme = dark, glass = GlassSetting(enabled = false, transparency = 100)) {
                GlassWindow {
                    assertNull(LocalGlass.current)
                    assertNull(LocalGlassBackdrop.current)
                    assertEquals(ElektronShapes, MaterialTheme.shapes)
                    seen += MaterialTheme.colorScheme.toString()
                }
            }
        }.close()
        assertEquals(listOf(true, false).map { Looks.scheme(it, AccentSetting(), LookSetting()).toString() }, seen.distinct())
    }
}
