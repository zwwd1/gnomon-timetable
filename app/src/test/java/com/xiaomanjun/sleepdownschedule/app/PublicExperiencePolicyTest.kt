package com.xiaomanjun.sleepdownschedule.app

import com.xiaomanjun.sleepdownschedule.app.config.PresenceHeartbeat
import com.xiaomanjun.sleepdownschedule.app.config.DeviceExperienceState
import com.xiaomanjun.sleepdownschedule.app.config.canCaptureRecentTask
import com.xiaomanjun.sleepdownschedule.app.config.nextActiveDays
import com.xiaomanjun.sleepdownschedule.app.config.presenceTarget
import com.xiaomanjun.sleepdownschedule.app.config.presenceSummaryTarget
import com.xiaomanjun.sleepdownschedule.app.ui.PersonalCenterEntry
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.preferenceCategoryTint
import com.xiaomanjun.sleepdownschedule.core.identity.LauncherPalette
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.PublicConfiguration
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.RemoteDonationEntry
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.RemoteDonationSection
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.decodePublicConfiguration
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.podium
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.rgbPattern
import com.xiaomanjun.sleepdownschedule.feature.update.GiteeAppUpdater
import com.xiaomanjun.sleepdownschedule.feature.update.GiteeReleaseInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicExperiencePolicyTest {
    @Test
    fun strictPublicConfigDefaultsAndRejectsInvalidInput() {
        assertEquals(PublicConfiguration(), decodePublicConfiguration("{}"))
        assertTrue(runCatching { decodePublicConfiguration("""{"schemaVersion":2}""") }.isFailure)
        assertTrue(runCatching { decodePublicConfiguration("""{"recommendedAccent":"blue"}""") }.isFailure)
        assertTrue(runCatching { decodePublicConfiguration("""{"presenceBaseUrl":"https://a.test/api"}""") }.isFailure)
        assertTrue(runCatching { decodePublicConfiguration("""{"switches":{"unknown":true}}""") }.isFailure)
    }

    @Test
    fun endpointRequiresConsentAndForeground() {
        val config = decodePublicConfiguration("""{"presenceBaseUrl":"https://worker.example/"}""")
        assertEquals("https://worker.example", presenceTarget(config, true, true))
        assertNull(presenceTarget(config, true, false))
        assertNull(presenceTarget(config, false, true))
        assertNull(presenceTarget(config.copy(switches = config.switches.copy(presence = false)), true, true))
        assertNull(presenceTarget(PublicConfiguration(), true, true))
    }

    @Test
    fun privateDefaultsKeepRecentsHiddenWithoutBlockingNormalScreenshots() {
        val defaults = DeviceExperienceState()
        assertFalse(defaults.sharePresence)
        assertFalse(defaults.secureScreen)
        assertFalse(canCaptureRecentTask(hideRecents = true, secureScreen = defaults.secureScreen))
        assertFalse(canCaptureRecentTask(hideRecents = false, secureScreen = true))
        assertTrue(canCaptureRecentTask(hideRecents = false, secureScreen = false))
    }

    @Test
    fun publicSummaryWorksWithoutOptingIntoHeartbeat() {
        val config = decodePublicConfiguration("""{"presenceBaseUrl":"https://worker.example/"}""")
        assertEquals("https://worker.example", presenceSummaryTarget(config, true))
        assertNull(presenceTarget(config, false, true))
        assertNull(presenceSummaryTarget(config, false))
        assertNull(presenceSummaryTarget(config.copy(switches = config.switches.copy(presence = false)), true))
    }

    @Test
    fun personalCenterIconsHaveDistinctCategoryColors() {
        val colors = PersonalCenterEntry.entries.map { preferenceCategoryTint(it.iconRes) }
        assertEquals(colors.size, colors.distinct().size)
    }

    @Test
    fun heartbeatHasOnlyTheThreePublicFieldsAndDateCountingIgnoresClockRollback() {
        val codec = Json { encodeDefaults = true }
        val json = codec.encodeToString(PresenceHeartbeat.serializer(), PresenceHeartbeat("random-session", "1.2.23"))
        assertEquals(setOf("sessionId", "version", "platform"), Json.parseToJsonElement(json).jsonObject.keys)
        assertEquals(9, nextActiveDays(100, 8, 101))
        assertEquals(8, nextActiveDays(100, 8, 100))
        assertEquals(8, nextActiveDays(100, 8, 99))
    }

    @Test
    fun updateLockRequiresAnOnlineConfirmationAndANewerTarget() {
        val release = GiteeReleaseInfo("1.2.24", "v1.2.24", "", null, null, "https://example.org", false)
        assertTrue(GiteeAppUpdater.requiresOnlineUpdateLock(release, "1.2.23", "v1.2.24", true))
        assertFalse(GiteeAppUpdater.requiresOnlineUpdateLock(release, "1.2.23", null, true))
        assertFalse(GiteeAppUpdater.requiresOnlineUpdateLock(release, "1.2.23", "v1.2.24", false))
        assertTrue(GiteeAppUpdater.requiresOnlineUpdateLock(release.copy(mandatory = true), "1.2.23", "v1.2.24", false))
        assertFalse(GiteeAppUpdater.requiresOnlineUpdateLock(release.copy(prerelease = true), "1.2.23", "v1.2.24", true))
        assertFalse(GiteeAppUpdater.requiresOnlineUpdateLock(release, "1.2.25_beta1", "v1.2.24", true))
    }

    @Test
    fun donorRankUsesTotalsAndExcludesPrivateRecords() {
        val section = RemoteDonationSection(published = true, entries = listOf(
            RemoteDonationEntry(1, "A", 100),
            RemoteDonationEntry(2, "B", 210),
            RemoteDonationEntry(3, "A", 130),
            RemoteDonationEntry(4, "C", 990, enabled = false)
        ))
        assertEquals(listOf("A", "B"), section.podium().map { it.supporter })
        assertEquals(listOf(230L, 210L), section.podium().map { it.amountCents })
        assertEquals(emptyList<Any>(), section.copy(published = false).podium())
    }

    @Test
    fun legacyAliasColorsUseUniqueExistingLauncherEntries() {
        assertNull(LauncherPalette.FOLLOW.alias)
        assertEquals(6, LauncherPalette.entries.mapNotNull { it.alias }.distinct().size)
        assertTrue(LauncherPalette.entries.all { rgbPattern.matches(it.rgb) })
    }
}
