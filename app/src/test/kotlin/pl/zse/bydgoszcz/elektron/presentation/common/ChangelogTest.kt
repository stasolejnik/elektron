package pl.zse.bydgoszcz.elektron.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.BuildConfig

class ChangelogTest {
    @Test fun stableUpdateFrom100ShowsOnlyStableEntries() {
        assertEquals(listOf("1.2.0", "1.1.0", "1.0.5", "1.0.4", "1.0.3", "1.0.2", "1.0.1"), Changelog.newerThan(35, "1.0.3").map { it.versionName })
        assertEquals(listOf("1.2.0", "1.1.0", "1.0.5", "1.0.4", "1.0.3", "1.0.2", "1.0.1"), Changelog.newerThan(35, "1.0.3-debug").map { it.versionName })
    }

    @Test fun betaBuildsStillShowBetaEntries() {
        assertTrue(Changelog.newerThan(35, "1.0.3-beta1").any { it.versionName == "1.0.1-beta1" })
        assertEquals(listOf("1.2.0", "1.1.0", "1.0.5", "1.0.4", "1.0.3", "1.0.2"), Changelog.newerThan(37, "1.0.3").map { it.versionName })
    }

    @Test fun newestEntryMatchesBuildVersion() {
        val newest = Changelog.entries.maxBy { it.versionCode }
        assertEquals(BuildConfig.VERSION_CODE, newest.versionCode)
        assertTrue(BuildConfig.VERSION_NAME.startsWith(newest.versionName))
        assertEquals(listOf(newest), Changelog.newerThan(BuildConfig.VERSION_CODE - 1, BuildConfig.VERSION_NAME))
    }

    @Test fun textsHaveNoLongDashes() {
        assertTrue(Changelog.entries.first().items.none { '—' in it || '–' in it })
    }

    @Test fun updateNotificationItemOnlyInTheGitHubBuild() {
        val item = Changelog.entries.first { it.versionCode == 38 }.items.any { it.startsWith("Powiadomienie o nowej wersji") }
        assertEquals(BuildConfig.UPDATE_CHECK, item)
    }

    @Test fun draftIsOnlyForPreview() {
        assertTrue(Changelog.unreleased.none { it.isBlank() || '—' in it || '–' in it })
        assertTrue(Changelog.newerThan(0).none { it.versionName == "Niewydane" || it.versionCode <= 0 })
    }
}
