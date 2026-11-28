package com.xiaomanjun.sleepdownschedule.feature.update

import com.xiaomanjun.sleepdownschedule.app.ui.SettingsUpdateDialog
import com.xiaomanjun.sleepdownschedule.feature.settings.resolveUpdateCheckUiOutcome
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put

class GiteeAppUpdaterTest {
    private val feed = listOf(buildJsonObject {
        put("tag_name", "v1.2.20")
        put("html_url", "https://github.com/zwwd1/gnomon-timetable/releases/tag/v1.2.20")
    })

    @Test
    fun successfulCheckUsesFifteenMinuteForegroundWindow() {
        val time = 5_000_000L
        assertFalse(GiteeAppUpdater.automaticCheckDue(time + 899_999, time, time))
        assertTrue(GiteeAppUpdater.automaticCheckDue(time + 900_000, time, time))
    }

    @Test
    fun failedAttemptCanRetryAfterOneMinuteWithoutSuccessTimestamp() {
        val time = 5_000_000L
        assertFalse(GiteeAppUpdater.automaticCheckDue(time + 59_999, 0, time))
        assertTrue(GiteeAppUpdater.automaticCheckDue(time + 60_000, 0, time))
    }

    @Test
    fun firstRunAndClockCorrectionDoNotSuppressAutomaticChecks() {
        assertTrue(GiteeAppUpdater.automaticCheckDue(5_000_000, 0, 0))
        assertTrue(GiteeAppUpdater.automaticCheckDue(4_000_000, 5_000_000, 5_000_000))
    }

    @Test
    fun rawTimeoutRetriesThroughOfficialGithubApi() {
        val urls = mutableListOf<String>()
        assertEquals(feed, GiteeAppUpdater.readReleaseFeedWithFallback { url ->
            urls += url
            if (urls.size == 1) throw SocketTimeoutException("timeout")
            feed
        })
        assertTrue(urls[0].startsWith("https://raw.githubusercontent.com/zwwd1/gnomon-timetable/"))
        assertEquals("https://api.github.com/repos/zwwd1/gnomon-timetable/contents/releases/update.json?ref=main", urls[1])
    }

    @Test
    fun successfulRawFeedDoesNotSpendAnApiRequest() {
        var requests = 0
        assertEquals(feed, GiteeAppUpdater.readReleaseFeedWithFallback { requests++; feed })
        assertEquals(1, requests)
    }

    @Test
    fun malformedPrimaryFeedDoesNotPreventFallback() {
        var requests = 0
        assertEquals(feed, GiteeAppUpdater.readReleaseFeedWithFallback {
            if (++requests == 1) throw IllegalArgumentException("invalid response")
            feed
        })
        assertEquals(2, requests)
    }

    @Test
    fun emptyPrimaryFeedDoesNotHideValidFallback() {
        var requests = 0
        assertEquals(feed, GiteeAppUpdater.readReleaseFeedWithFallback {
            if (++requests == 1) emptyList() else feed
        })
        assertEquals(2, requests)
    }

    @Test
    fun missingStaticFeedKeepsReleaseApiCompatibility() {
        assertEquals(null, GiteeAppUpdater.readReleaseFeedWithFallback { null })
    }

    @Test
    fun twoFailedTransportsReportFailureInsteadOfPretendingToBeCurrent() {
        var requests = 0
        val failure = runCatching { GiteeAppUpdater.readReleaseFeedWithFallback {
            requests++
            throw SocketTimeoutException("timeout")
        } }.exceptionOrNull()
        assertEquals(2, requests)
        assertTrue(failure is IllegalStateException)
        assertTrue(failure?.cause is SocketTimeoutException)
    }
    @Test
    fun componentSelectsNewestReleaseEvenWhenGiteeReturnsOldestFirst() {
        val latest = release("v1.2.6-exp10", true)
        val candidates = listOf(release("v1.2.6-exp", true), latest, release("v1.2.6-exp2", true))
        assertEquals(latest, GiteeAppUpdater.selectLatestAssetRelease(candidates))
        assertEquals(latest, GiteeAppUpdater.selectLatestAssetRelease(candidates.reversed()))
        assertEquals(latest, GiteeAppUpdater.selectLatestAssetRelease(candidates + release("v1.3.0-exp").copy(apkUrl = null)))
    }

    @Test
    fun comparesNumericVersions() {
        assertTrue(GiteeAppUpdater.isVersionNewer("v1.1", "1.0"))
        assertTrue(GiteeAppUpdater.isVersionNewer("1.0.1", "1.0"))
        assertFalse(GiteeAppUpdater.isVersionNewer("1.0", "1.0"))
        assertFalse(GiteeAppUpdater.isVersionNewer("v0.9.9", "1.0"))
    }

    @Test
    fun stableReleaseSupersedesSameVersionBeta() {
        assertTrue(GiteeAppUpdater.isVersionNewer("1.0", "1.0 beta"))
        assertFalse(GiteeAppUpdater.isVersionNewer("1.0 beta", "1.0"))
    }

    @Test
    fun numberedBetaDoesNotBecomeAnExtraVersionComponent() {
        assertTrue(GiteeAppUpdater.isVersionNewer("v1.4.3", "1.4.3_beta2"))
        assertFalse(GiteeAppUpdater.isVersionNewer("1.4.3_beta99", "1.4.3"))
        assertTrue(GiteeAppUpdater.isVersionNewer("1.4.3_beta10", "1.4.3_beta2"))
        assertFalse(GiteeAppUpdater.isVersionNewer("1.4.3_beta2", "1.4.3_beta10"))
        assertTrue(GiteeAppUpdater.isVersionNewer("1.4.4_beta1", "1.4.3"))
        assertFalse(GiteeAppUpdater.isVersionNewer("1.4.2", "1.4.3_beta2"))
    }

    @Test
    fun releaseStagesAndBuildMetadataAreOrderedIndependently() {
        assertTrue(GiteeAppUpdater.isVersionNewer("1.4.3-rc1", "1.4.3-beta10"))
        assertFalse(GiteeAppUpdater.isVersionNewer("1.4.3+99", "1.4.3+1"))
        assertFalse(GiteeAppUpdater.isVersionNewer("1.4.3_beta2", "v1.4.3-beta2"))
        assertTrue(GiteeAppUpdater.isVersionNewer("1.4.3-exp2", "1.4.3-exp"))
        assertFalse(GiteeAppUpdater.isVersionNewer("1.4.3-exp", "1.4.3-exp2"))
        assertTrue(GiteeAppUpdater.isVersionNewer("1.4.3_beta7", "1.4.3-exp"))
        assertTrue(GiteeAppUpdater.isVersionNewer("1.4.3", "1.4.3-exp"))
    }

    private fun release(tag: String, prerelease: Boolean = false) =
        GiteeReleaseInfo(tag, tag, "", "app.apk", "https://example.test/app.apk", "", prerelease)

    @Test
    fun singleChannelPicksHighestNumericVersionRegardlessOfReleaseFlagOrStage() {
        val experimental = release("v1.5.0-experimental3", prerelease = true)
        val beta = release("1.4.4_beta1", prerelease = false)
        val stable = release("1.4.3")
        val releases = listOf(beta, experimental, stable)
        assertEquals(experimental, GiteeAppUpdater.selectRelease(releases))
        assertEquals(experimental, GiteeAppUpdater.selectRelease(releases.reversed()))
        assertEquals(beta, GiteeAppUpdater.selectRelease(listOf(stable, beta)))
    }

    @Test
    fun selectsEachStageInOrderForTheSameNumericVersion() {
        val ordered = listOf("exp99", "alpha99", "beta99", "preview99", "rc99")
            .map { release("v1.4.3-$it", prerelease = true) } + release("v1.4.3")
        ordered.zipWithNext().forEach { (earlier, later) ->
            assertTrue(GiteeAppUpdater.isVersionNewer(later.tagName, earlier.tagName))
            assertFalse(GiteeAppUpdater.isVersionNewer(earlier.tagName, later.tagName))
            assertEquals(later, GiteeAppUpdater.selectRelease(listOf(later, earlier)))
        }
    }

    @Test
    fun nonVersionTagsAreSkippedEvenWhenMixedWithValidReleases() {
        val invalid = listOf("", "nightly", "beta77", "build-2026", "v99999999999999.0")
            .map { release(it) }
        val latest = release("v1.2.23-rc1", prerelease = true)
        assertEquals(latest, GiteeAppUpdater.selectRelease(invalid + release("v1.2.22") + latest))
        assertNull(GiteeAppUpdater.selectRelease(invalid))
        assertFalse(GiteeAppUpdater.isVersionNewer("nightly", "1.2.22"))
    }

    @Test
    fun publishedFeedKeepsPrereleasesAndSkipsDraftAndMissingTag() {
        val releases = listOf(
            buildJsonObject {},
            buildJsonObject { put("tag_name", "v9.0.0"); put("draft", true) },
            buildJsonObject {
                put("tag_name", "v1.2.23-preview2")
                put("html_url", "https://github.com/zwwd1/gnomon-timetable/releases/tag/v1.2.23-preview2")
                put("prerelease", true)
            }
        )
        val latest = GiteeAppUpdater.selectPublishedRelease(releases)
        assertEquals("v1.2.23-preview2", latest?.tagName)
        assertTrue(latest?.prerelease == true)
    }

    @Test
    fun upToDateShowsLocalVersionWithoutDialogOrOlderDownload() {
        val remote = release("v1.2.21")
        val outcome = resolveUpdateCheckUiOutcome(GiteeUpdateCheckResult.UpToDate(remote), "1.2.22")
        assertNull(outcome.latest)
        assertNull(outcome.dialog)
        assertEquals("当前已是最新版本（1.2.22）", outcome.message)
    }

    @Test
    fun updateAvailableShowsTheNewReleaseAndDownloadDialog() {
        val release = release("v1.2.23-beta1", prerelease = true)
        val outcome = resolveUpdateCheckUiOutcome(GiteeUpdateCheckResult.UpdateAvailable(release), "1.2.22")
        assertEquals(release, outcome.latest)
        assertEquals(SettingsUpdateDialog.Available(release, mandatory = false), outcome.dialog)
        assertEquals("发现新版本 v1.2.23-beta1", outcome.message)
    }

    @Test
    fun updateWithoutApkShowsReleaseAndNoApkDialog() {
        val release = release("v1.2.23").copy(apkName = null, apkUrl = null)
        val outcome = resolveUpdateCheckUiOutcome(GiteeUpdateCheckResult.UpdateAvailable(release), "1.2.22")
        assertEquals(release, outcome.latest)
        assertEquals(SettingsUpdateDialog.NoApk(release, mandatory = false), outcome.dialog)
    }

    @Test
    fun mandatoryReleaseMetadataParsesMarkersAndMinimumSupportedVersion() {
        val parsed = parseReleaseMandatoryMetadata(
            rawNotes = "<!-- force-update --><!-- min-version:1.2.23 -->\n• 修复壁纸液态玻璃与性能问题"
        )
        assertTrue(parsed.mandatory)
        assertEquals("1.2.23", parsed.minSupportedVersion)
        assertEquals("• 修复壁纸液态玻璃与性能问题", parsed.cleanNotes)

        val mandatoryRelease = release("v1.2.24").copy(mandatory = true)
        assertTrue(GiteeAppUpdater.isMandatoryUpdate(mandatoryRelease, "1.2.23"))
        assertFalse(GiteeAppUpdater.isMandatoryUpdate(mandatoryRelease, "1.2.24"))

        val flooredRelease = release("v1.2.25").copy(minSupportedVersion = "1.2.23")
        assertTrue(GiteeAppUpdater.isMandatoryUpdate(flooredRelease, "1.2.22"))
        assertFalse(GiteeAppUpdater.isMandatoryUpdate(flooredRelease, "1.2.23"))
        assertFalse(GiteeAppUpdater.isMandatoryUpdate(flooredRelease, "1.2.25"))
    }

    @Test
    fun publishedJsonParsesForceUpdateAndMinVersionFields() {
        val obj = buildJsonObject {
            put("tag_name", "v1.2.24")
            put("name", "v1.2.24")
            put("html_url", "https://github.com/zwwd1/gnomon-timetable/releases/tag/v1.2.24")
            put("body", "• 修复问题")
            put("mandatory", true)
            put("min_supported_version", "1.2.23")
        }
        val latest = GiteeAppUpdater.selectPublishedRelease(listOf(obj))
        assertEquals("v1.2.24", latest?.tagName)
        assertTrue(latest?.mandatory == true)
        assertEquals("1.2.23", latest?.minSupportedVersion)
        val outcome = resolveUpdateCheckUiOutcome(GiteeUpdateCheckResult.UpdateAvailable(latest!!), "1.2.22")
        assertEquals(SettingsUpdateDialog.NoApk(latest, mandatory = true), outcome.dialog)
        assertEquals("发现重要更新 v1.2.24", outcome.message)
    }

    @Test
    fun optionalReleaseStillEnforcesThePreviousMinimum() {
        val mandatory = buildJsonObject {
            put("tag_name", "v1.2.23")
            put("html_url", "https://github.com/zwwd1/gnomon-timetable/releases/tag/v1.2.23")
            put("mandatory", true)
        }
        val optional = buildJsonObject {
            put("tag_name", "v1.2.24")
            put("html_url", "https://github.com/zwwd1/gnomon-timetable/releases/tag/v1.2.24")
            put("mandatory", false)
            put("minSupportedVersion", "1.2.22")
            put("body", "<!-- force-update -->\n• 普通更新")
        }
        val latest = checkNotNull(GiteeAppUpdater.selectPublishedRelease(listOf(optional, mandatory)))
        assertFalse(latest.mandatory)
        assertEquals("• 普通更新", latest.notes)
        assertEquals("v1.2.23", latest.minSupportedVersion)
        assertTrue(GiteeAppUpdater.isMandatoryUpdate(latest, "1.2.22"))
        assertFalse(GiteeAppUpdater.isMandatoryUpdate(latest, "1.2.23"))
    }

    @Test
    fun componentOnlyReleaseCannotBecomeTheAppUpdateOrSetItsMinimum() {
        val app = feed.single()
        val component = buildJsonObject {
            put("tag_name", "v6.0.18")
            put("mandatory", true)
            put("assets", buildJsonArray {
                add(buildJsonObject {
                    put("name", "Component.apk")
                    put("browser_download_url", "https://example.test/coloros-course-component.apk")
                })
            })
        }
        val latest = GiteeAppUpdater.selectPublishedRelease(listOf(component, app))
        assertEquals("v1.2.20", latest?.tagName)
        assertNull(latest?.minSupportedVersion)
    }

    @Test fun concurrentDownloadRejectsSecondReleaseWithoutOverwritingActiveState() {
        val first = release("v1.2.23")
        val second = release("v1.2.24")
        var secondLaunched = false
        try {
            assertTrue(GiteeAppUpdater.startDownloadService(first) {}.isSuccess)
            val secondResult = GiteeAppUpdater.startDownloadService(second) { secondLaunched = true }
            assertTrue(secondResult.isFailure)
            assertFalse(secondLaunched)
            val active = GiteeAppUpdater.downloadState.value as? UpdateDownloadState.Downloading
            assertEquals("v1.2.23", active?.releaseTag)
        } finally {
            GiteeAppUpdater.publishDownloadState(UpdateDownloadState.Idle)
        }
    }

    @Test fun startDownloadServiceMarksFailedWhenServiceLaunchThrows() {
        val target = release("v1.2.25")
        try {
            val result = GiteeAppUpdater.startDownloadService(target) {
                throw IllegalStateException("background start blocked")
            }
            assertTrue(result.isFailure)
            val failed = GiteeAppUpdater.downloadState.value as? UpdateDownloadState.Failed
            assertEquals("v1.2.25", failed?.releaseTag)
            assertTrue(failed?.message?.isNotBlank() == true)
        } finally {
            GiteeAppUpdater.publishDownloadState(UpdateDownloadState.Idle)
        }
    }

}
