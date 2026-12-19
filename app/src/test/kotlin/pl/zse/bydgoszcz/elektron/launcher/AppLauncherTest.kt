package pl.zse.bydgoszcz.elektron.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ShortcutManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLauncherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shortcuts get() = context.getSystemService(ShortcutManager::class.java)!!.dynamicShortcuts

    private fun enabledAliases() = AppIcon.entries.filter {
        context.packageManager.getComponentEnabledSetting(AppIcons.component(context, it)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

    @Test fun defaultIconUntilChangedAndExactlyOneLauncherEntryAfterChange() {
        assertEquals(AppIcon.DEFAULT, AppIcons.current(context))
        AppIcons.set(context, AppIcon.CYAN)
        assertEquals(AppIcon.CYAN, AppIcons.current(context))
        assertEquals(listOf(AppIcon.CYAN), enabledAliases())
        AppIcons.set(context, AppIcon.DEFAULT)
        assertEquals(AppIcon.DEFAULT, AppIcons.current(context))
        assertEquals(listOf(AppIcon.DEFAULT), enabledAliases())
    }

    @Test fun shortShortcutNamesAndTransitOnlyWithItsTab() {
        AppShortcuts.update(context, transitTabVisible = false)
        assertEquals(listOf("Plan lekcji", "Zastępstwa", "Ogłoszenia", "Strona główna"),
            shortcuts.sortedBy { it.rank }.map { it.shortLabel.toString() })
        AppShortcuts.update(context, transitTabVisible = true)
        assertEquals(listOf("Plan lekcji", "Zastępstwa", "Przejazdy", "Ogłoszenia", "Strona główna"),
            shortcuts.sortedBy { it.rank }.map { it.shortLabel.toString() })
        assertEquals("transit", shortcuts.single { it.id == "odjazdy" }.intent?.getStringExtra(AppShortcuts.EXTRA_SHORTCUT))
    }

    @Test fun shortcutsFollowTheChosenIcon() {
        AppShortcuts.update(context, transitTabVisible = false)
        AppIcons.set(context, AppIcon.CYAN)
        assertEquals(setOf(AppIcons.component(context, AppIcon.CYAN)), shortcuts.map { it.activity }.toSet())
        AppIcons.set(context, AppIcon.DEFAULT)
    }

    @Test fun retiredClearIconSwitchesBackToDefault() {
        val retired = ComponentName(context.packageName, "pl.zse.bydgoszcz.elektron.IconClear")
        val pm = context.packageManager
        pm.setComponentEnabledSetting(retired, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(AppIcons.component(context, AppIcon.DEFAULT), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        AppIcons.migrate(context)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(retired))
        assertEquals(listOf(AppIcon.DEFAULT), enabledAliases())
    }

    @Test fun smallShortcutLimitKeepsSchoolActionsFirst() {
        fun ids(visible: Boolean, limit: Int) = AppShortcuts.targets(visible, limit).map { it.first }
        assertEquals(listOf("plan", "zastepstwa", "odjazdy", "ogloszenia"), ids(true, 4))
        assertEquals(listOf("plan", "zastepstwa", "ogloszenia", "start"), ids(false, 4))
        assertEquals(listOf("plan", "zastepstwa"), ids(true, 2))
        assertEquals(emptyList<String>(), ids(true, 0))
    }

    @Test fun restartAfterInterruptedChangeKeepsExactlyOneIcon() {
        val pm = context.packageManager
        fun set(icon: AppIcon, state: Int) = pm.setComponentEnabledSetting(
            AppIcons.component(context, icon), state, PackageManager.DONT_KILL_APP)
        set(AppIcon.CYAN, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        AppIcons.migrate(context)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            pm.getComponentEnabledSetting(AppIcons.component(context, AppIcon.CYAN)))
        assertEquals(AppIcon.DEFAULT, AppIcons.current(context))
        set(AppIcon.DEFAULT, PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        AppIcons.migrate(context)
        assertEquals(listOf(AppIcon.DEFAULT), enabledAliases())
        AppIcons.set(context, AppIcon.CYAN)
        AppIcons.migrate(context)
        assertEquals(listOf(AppIcon.CYAN), enabledAliases())
    }
}
