package com.xiaomanjun.sleepdownschedule.feature.update

import com.xiaomanjun.sleepdownschedule.*

import com.xiaomanjun.sleepdownschedule.core.identity.applyAppNotificationIcon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.graphics.drawable.Icon
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

private const val GiteeOwner = "zwwd1"
private const val GiteeRepository = "gnomon-timetable"
private const val GiteeApiBase = "https://api.github.com"
private const val GiteeRepositoryUrl = "https://github.com/$GiteeOwner/$GiteeRepository"
private const val ReleaseFeedUrl = "https://raw.githubusercontent.com/$GiteeOwner/$GiteeRepository/main/releases/update.json"
private const val OfficialReleaseFeedUrl = "$GiteeApiBase/repos/$GiteeOwner/$GiteeRepository/contents/releases/update.json?ref=main"
private const val ApkMimeType = "application/vnd.android.package-archive"
private const val UpdatePreferences = "app_update_state"
private const val LastSuccessfulCheckKey = "last_successful_check_ms"
private const val LastCheckAttemptKey = "last_check_attempt_ms"
private const val LatestTagKey = "latest_tag"
private const val LatestNameKey = "latest_name"
private const val LatestNotesKey = "latest_notes"
private const val LatestApkNameKey = "latest_apk_name"
private const val LatestApkUrlKey = "latest_apk_url"
private const val LatestReleaseUrlKey = "latest_release_url"
private const val LatestPrereleaseKey = "latest_prerelease"
private const val LatestMandatoryKey = "latest_mandatory"
private const val LatestMinSupportedVersionKey = "latest_min_supported_version"
private const val CourseComponentTagPrefix = "course-component-"

data class GiteeReleaseInfo(
    val name: String,
    val tagName: String,
    val notes: String,
    val apkName: String?,
    val apkUrl: String?,
    val releaseUrl: String,
    val prerelease: Boolean,
    val packageKind: DownloadPackageKind = DownloadPackageKind.AppUpdate,
    val mandatory: Boolean = false,
    val minSupportedVersion: String? = null
)

internal data class ReleaseMandatoryMetadata(
    val mandatory: Boolean,
    val minSupportedVersion: String?,
    val cleanNotes: String
)

private val ForceUpdateCommentRegex = Regex("""<!--\s*force[-_ ]?update\s*-->""", RegexOption.IGNORE_CASE)
private val MinSupportedVersionCommentRegex = Regex("""<!--\s*min[-_ ]?version\s*:\s*([^\s>]+)\s*-->""", RegexOption.IGNORE_CASE)

internal fun parseReleaseMandatoryMetadata(
    rawNotes: String,
    explicitMandatory: Boolean? = null,
    explicitMinVersion: String? = null
): ReleaseMandatoryMetadata {
    val hasTagMarker = ForceUpdateCommentRegex.containsMatchIn(rawNotes) ||
        rawNotes.contains("[强制更新]")
    val minFromNotes = MinSupportedVersionCommentRegex.find(rawNotes)?.groupValues?.getOrNull(1)?.trim()
    val clean = rawNotes
        .replace(ForceUpdateCommentRegex, "")
        .replace(MinSupportedVersionCommentRegex, "")
        .replace("[强制更新]", "")
        .trim()
    return ReleaseMandatoryMetadata(
        mandatory = explicitMandatory ?: hasTagMarker,
        minSupportedVersion = explicitMinVersion?.trim()?.ifBlank { null } ?: minFromNotes?.ifBlank { null },
        cleanNotes = clean
    )
}

enum class DownloadPackageKind {
    AppUpdate,
    CourseComponent
}

sealed interface GiteeUpdateCheckResult {
    data class UpdateAvailable(val release: GiteeReleaseInfo) : GiteeUpdateCheckResult
    data class UpToDate(val release: GiteeReleaseInfo) : GiteeUpdateCheckResult
}

sealed interface UpdateDownloadState {
    val releaseTag: String? get() = null
    data object Idle : UpdateDownloadState
    data class Downloading(
        override val releaseTag: String,
        val releaseName: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateDownloadState {
        val progressPercent: Int?
            get() = totalBytes.takeIf { it > 0L }
                ?.let { ((downloadedBytes * 100L) / it).toInt().coerceIn(0, 100) }
    }
    data class Completed(override val releaseTag: String, val apk: File) : UpdateDownloadState
    data class Failed(override val releaseTag: String, val message: String) : UpdateDownloadState
}

object GiteeAppUpdater {
    private val mutableConfirmedOnlineTag = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    internal val confirmedOnlineTag = mutableConfirmedOnlineTag.asStateFlow()
    private val checkMutex = Mutex()
    private var restoredCachedStatus = false
    private val _dismissedOptionalTag = MutableStateFlow<String?>(null)
    internal val dismissedOptionalTag = _dismissedOptionalTag.asStateFlow()
    private var autoInstallAttemptedTag: String? = null
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _updateAvailable = MutableStateFlow(false)
    val updateAvailable: StateFlow<Boolean> = _updateAvailable.asStateFlow()
    private val _showUpdateBadge = MutableStateFlow(true)
    internal val showUpdateBadge = _showUpdateBadge.asStateFlow()
    private val _latestRelease = MutableStateFlow<GiteeReleaseInfo?>(null)
    val latestRelease: StateFlow<GiteeReleaseInfo?> = _latestRelease.asStateFlow()
    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    fun setRemindersEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit { putBoolean("reminders", enabled) }
        _showUpdateBadge.value = enabled
    }

    internal fun dismissOptionalPrompt(tag: String) {
        _dismissedOptionalTag.value = tag
    }

    internal fun claimAutoInstall(tag: String): Boolean {
        if (autoInstallAttemptedTag == tag) return false
        autoInstallAttemptedTag = tag
        return true
    }

    internal fun isMandatoryUpdate(release: GiteeReleaseInfo, currentVersionName: String): Boolean {
        if (!isVersionNewer(release.tagName, currentVersionName)) return false
        if (release.mandatory) return true
        val minSupported = release.minSupportedVersion?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return isVersionNewer(minSupported, currentVersionName)
    }

    internal fun requiresOnlineUpdateLock(
        release: GiteeReleaseInfo, currentVersion: String, onlineTag: String?, forceLatest: Boolean
    ): Boolean = release.tagName == onlineTag && isVersionNewer(release.tagName, currentVersion) &&
        (isMandatoryUpdate(release, currentVersion) || (forceLatest && !release.prerelease))

    private fun restoreCachedStatus(context: Context, currentVersionName: String) {
        val prefs = preferences(context)
        _showUpdateBadge.value = prefs.getBoolean("reminders", true)
        val latestTag = prefs.getString(LatestTagKey, null)
        val hasNewer = latestTag != null && isVersionNewer(latestTag, currentVersionName)
        _updateAvailable.value = hasNewer
        if (hasNewer && latestTag != null) {
            val cachedUrl = prefs.getString(LatestReleaseUrlKey, null)
                ?.takeIf { it.isNotBlank() }
                ?: "$GiteeRepositoryUrl/releases/tag/${Uri.encode(latestTag)}"
            _latestRelease.value = GiteeReleaseInfo(
                name = prefs.getString(LatestNameKey, null)?.takeIf { it.isNotBlank() } ?: latestTag,
                tagName = latestTag,
                notes = prefs.getString(LatestNotesKey, null).orEmpty(),
                apkName = prefs.getString(LatestApkNameKey, null)?.takeIf { it.isNotBlank() },
                apkUrl = prefs.getString(LatestApkUrlKey, null)?.takeIf { it.isNotBlank() },
                releaseUrl = cachedUrl,
                prerelease = prefs.getBoolean(LatestPrereleaseKey, false),
                mandatory = prefs.getBoolean(LatestMandatoryKey, false),
                minSupportedVersion = prefs.getString(LatestMinSupportedVersionKey, null)?.takeIf { it.isNotBlank() }
            )
        } else {
            _latestRelease.value = null
        }
    }

    private fun shouldRunAutomaticCheck(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        automaticCheckDue(now,
            preferences(context).getLong(LastSuccessfulCheckKey, 0L),
            preferences(context).getLong(LastCheckAttemptKey, 0L))

    internal fun automaticCheckDue(now: Long, lastSuccess: Long, lastAttempt: Long): Boolean =
        !(lastSuccess > 0 && now - lastSuccess in 0 until 15 * 60_000L) &&
            !(lastAttempt > 0 && now - lastAttempt in 0 until 60_000L)

    fun lastSuccessfulCheck(context: Context): Long = preferences(context).getLong(LastSuccessfulCheckKey, 0L)

    private fun recordCheckResult(context: Context, result: GiteeUpdateCheckResult) {
        val release = when (result) {
            is GiteeUpdateCheckResult.UpdateAvailable -> result.release
            is GiteeUpdateCheckResult.UpToDate -> result.release
        }
        val available = result is GiteeUpdateCheckResult.UpdateAvailable
        preferences(context).edit {
            putString(LatestTagKey, release.tagName)
            putLong(LastSuccessfulCheckKey, System.currentTimeMillis())
            if (available) {
                putString(LatestNameKey, release.name)
                putString(LatestNotesKey, release.notes)
                putString(LatestApkNameKey, release.apkName)
                putString(LatestApkUrlKey, release.apkUrl)
                putString(LatestReleaseUrlKey, release.releaseUrl)
                putBoolean(LatestPrereleaseKey, release.prerelease)
                putBoolean(LatestMandatoryKey, release.mandatory)
                putString(LatestMinSupportedVersionKey, release.minSupportedVersion)
            } else {
                remove(LatestNameKey)
                remove(LatestNotesKey)
                remove(LatestApkNameKey)
                remove(LatestApkUrlKey)
                remove(LatestReleaseUrlKey)
                remove(LatestPrereleaseKey)
                remove(LatestMandatoryKey)
                remove(LatestMinSupportedVersionKey)
            }
        }
        _updateAvailable.value = available
        _latestRelease.value = if (available) release else null
    }

    suspend fun checkForUpdate(context: Context, currentVersionName: String): Result<GiteeUpdateCheckResult> =
        withContext(Dispatchers.IO) {
            checkMutex.withLock {
                checkReleaseFeed(context, currentVersionName, manual = true)
            }
        }

    internal suspend fun checkAutomatically(context: Context, currentVersionName: String, online: Boolean) =
        withContext(Dispatchers.IO) {
            checkMutex.withLock {
                if (!restoredCachedStatus) {
                    restoreCachedStatus(context, currentVersionName)
                    restoredCachedStatus = true
                }
                if (online && (mutableConfirmedOnlineTag.value == null || shouldRunAutomaticCheck(context))) {
                    val lastAttempt = preferences(context).getLong(LastCheckAttemptKey, 0L)
                    if (System.currentTimeMillis() - lastAttempt !in 0 until 60_000L) {
                        checkReleaseFeed(context, currentVersionName, manual = false)
                    }
                }
            }
        }

    private fun checkReleaseFeed(context: Context, currentVersionName: String, manual: Boolean): Result<GiteeUpdateCheckResult> =
        runCatching {
            preferences(context).edit { putLong(LastCheckAttemptKey, System.currentTimeMillis()) }
            val release = selectPublishedRelease(readReleaseObjects(context), stableOnly = true)
                ?: error("官方更新源暂无可用版本")
            val result = if (isVersionNewer(release.tagName, currentVersionName)) {
                if (manual && !isMandatoryUpdate(release, currentVersionName)) dismissOptionalPrompt(release.tagName)
                GiteeUpdateCheckResult.UpdateAvailable(release)
            } else {
                GiteeUpdateCheckResult.UpToDate(release)
            }
            mutableConfirmedOnlineTag.value = release.tagName
            recordCheckResult(context, result)
            result
        }

    suspend fun findReleaseAsset(
        expectedNames: Set<String>,
        displayName: String,
        packageKind: DownloadPackageKind
    ): Result<GiteeReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedNames = expectedNames.mapTo(linkedSetOf()) { it.lowercase() }
            val candidates = readReleaseObjects().mapNotNull { release ->
                if ((release["draft"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
                val asset = release.releaseAssets().firstOrNull {
                    it.name.lowercase() in normalizedNames
                } ?: return@mapNotNull null
                val sourceTag = release.string("tag_name").ifBlank { release.string("name") }
                require(sourceTag.isNotBlank()) { "GitHub 版本缺少版本标签" }
                val releasePage = release.string("html_url").ifBlank {
                    "$GiteeRepositoryUrl/releases/tag/${Uri.encode(sourceTag)}"
                }
                GiteeReleaseInfo(
                    name = displayName,
                    tagName = sourceTag,
                    notes = release.string("body"),
                    apkName = asset.name,
                    apkUrl = asset.url,
                    releaseUrl = releasePage,
                    prerelease = true,
                    packageKind = packageKind
                )
            }
            val latest = selectLatestAssetRelease(candidates)
                ?: error("暂未找到课程组件，请稍后重试")
            latest.copy(tagName = "$CourseComponentTagPrefix${latest.tagName}-${latest.apkUrl.hashCode()}")
        }
    }

    internal fun selectLatestAssetRelease(releases: List<GiteeReleaseInfo>): GiteeReleaseInfo? =
        selectRelease(releases.filter { !it.apkUrl.isNullOrBlank() })

    suspend fun downloadApk(context: Context, release: GiteeReleaseInfo): Result<File> {
        val downloadUrl = release.apkUrl
            ?: return Result.failure(IllegalStateException("这个 Release 没有附带 APK 安装包"))
        startDownloadService(context, release, downloadUrl).getOrElse { return Result.failure(it) }
        return when (val terminal = downloadState.first { state ->
            when (state) {
                is UpdateDownloadState.Completed -> state.releaseTag == release.tagName
                is UpdateDownloadState.Failed -> state.releaseTag == release.tagName
                else -> false
            }
        }) {
            is UpdateDownloadState.Completed -> Result.success(terminal.apk)
            is UpdateDownloadState.Failed -> Result.failure(IllegalStateException(terminal.message))
            else -> error("unreachable")
        }
    }

    @Synchronized
    internal fun startDownloadService(
        release: GiteeReleaseInfo,
        launchService: () -> Unit
    ): Result<Unit> {
        val current = _downloadState.value
        if (current is UpdateDownloadState.Downloading) {
            if (current.releaseTag == release.tagName) return Result.success(Unit)
            return Result.failure(
                IllegalStateException("已有其他版本正在下载，请等待完成后重试")
            )
        }
        if (current is UpdateDownloadState.Completed && current.releaseTag == release.tagName && current.apk.exists()) {
            return Result.success(Unit)
        }
        _downloadState.value = UpdateDownloadState.Downloading(release.tagName, release.name, 0L, -1L)
        return try {
            launchService()
            Result.success(Unit)
        } catch (error: RuntimeException) {
            val message = "无法启动更新下载，请返回应用后重试"
            _downloadState.value = UpdateDownloadState.Failed(release.tagName, message)
            Result.failure(IllegalStateException(message, error))
        }
    }

    private fun startDownloadService(context: Context, release: GiteeReleaseInfo, downloadUrl: String): Result<Unit> =
        startDownloadService(release) {
            val intent = Intent(context, UpdateDownloadForegroundService::class.java)
                .setAction(UpdateDownloadForegroundService.ACTION_DOWNLOAD)
                .putExtra(UpdateDownloadForegroundService.EXTRA_URL, downloadUrl)
                .putExtra(UpdateDownloadForegroundService.EXTRA_TAG, release.tagName)
                .putExtra(UpdateDownloadForegroundService.EXTRA_NAME, release.name)
                .putExtra(UpdateDownloadForegroundService.EXTRA_APK_NAME, release.apkName)
                .putExtra(UpdateDownloadForegroundService.EXTRA_PACKAGE_KIND, release.packageKind.name)
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

    internal fun publishDownloadState(state: UpdateDownloadState) {
        _downloadState.value = state
    }

    internal suspend fun performDownload(
        context: Context,
        url: String,
        tag: String,
        packageKind: DownloadPackageKind,
        apkName: String?,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadContext = currentCoroutineContext()
        runCatching {
            val updateDir = File(context.cacheDir, "updates/${packageKind.name}").apply { mkdirs() }
            val safeName = apkName
                ?.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
                ?: "SCVTC-Kejian-${tag.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk"
            val target = File(updateDir, safeName)
            downloadToFile(url, target) { downloaded, total ->
                downloadContext.ensureActive()
                onProgress(downloaded, total)
            }
            require(target.length() > 0L) { "下载到的安装包为空" }
            if (packageKind == DownloadPackageKind.AppUpdate) {
                val manager = context.packageManager
                val flags = android.content.pm.PackageManager.PackageInfoFlags.of(0)
                val downloaded = manager.getPackageArchiveInfo(target.absolutePath, flags)
                    ?: error("下载的文件不是有效的 APK 安装包")
                require(downloaded.packageName == context.packageName) { "安装包与当前应用不匹配" }
                require(downloaded.longVersionCode >= manager.getPackageInfo(context.packageName, flags).longVersionCode) {
                    "安装包版本低于当前应用，请在发布页检查新版"
                }
            }
            // Keep the most recent successful download for each package kind.
            updateDir.listFiles()?.filter { it != target && it.extension.equals("apk", ignoreCase = true) }
                ?.forEach { it.delete() }
            target
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri()
        )

    fun launchInstaller(context: Context, apk: File) {
        require(apk.isFile) { "找不到安装包，请重新下载" }
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(apkUri, ApkMimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    internal fun isVersionNewer(latest: String, current: String): Boolean {
        val latestVersion = ParsedVersion.parse(latest) ?: return false
        val currentVersion = requireNotNull(ParsedVersion.parse(current)) { "无法识别当前版本号：$current" }
        return latestVersion > currentVersion
    }

    internal fun selectRelease(releases: List<GiteeReleaseInfo>): GiteeReleaseInfo? =
        releases.mapNotNull { release ->
            ParsedVersion.parse(release.tagName)?.let { version -> release to version }
        }
            .maxByOrNull { it.second }?.first

    internal fun selectPublishedRelease(releases: List<JsonObject>, stableOnly: Boolean = false): GiteeReleaseInfo? {
        val published = releases.mapNotNull { it.toPublishedReleaseInfo() }
            .filter { ParsedVersion.parse(it.tagName) != null }
        val latest = selectRelease(if (stableOnly) published.filter {
            !it.prerelease && it.tagName.trim().substringBefore('+').matches(Regex("[vV]?\\d+(?:\\.\\d+)+"))
        } else published) ?: return null
        // A later optional release must still bring older clients past a required version.
        val minimum = published.flatMap { release ->
            listOfNotNull(release.minSupportedVersion, release.tagName.takeIf { release.mandatory && release != latest })
        }.mapNotNull { tag -> ParsedVersion.parse(tag)?.let { tag to it } }
            .maxByOrNull { it.second }?.first
        return latest.copy(minSupportedVersion = minimum)
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(UpdatePreferences, Context.MODE_PRIVATE)

    private fun JsonObject.toPublishedReleaseInfo(): GiteeReleaseInfo? {
        if ((this["draft"] as? JsonPrimitive)?.booleanOrNull == true) return null
        val tag = string("tag_name").ifBlank { string("name") }
        if (tag.isBlank()) return null
        val assets = releaseAssets()
        val asset = assets.firstOrNull(ReleaseAsset::isAppUpdateApk)
        if (asset == null && assets.any(ReleaseAsset::isCourseComponent)) return null
        val releasePage = string("html_url").ifBlank {
            "$GiteeRepositoryUrl/releases/tag/${Uri.encode(tag)}"
        }
        val explicitMandatory = (this["mandatory"] as? JsonPrimitive)?.booleanOrNull
            ?: (this["force_update"] as? JsonPrimitive)?.booleanOrNull
        val explicitMinVersion = string("minSupportedVersion")
            .ifBlank { string("min_supported_version") }
            .ifBlank { string("min_version") }
            .ifBlank { null }
        val meta = parseReleaseMandatoryMetadata(
            rawNotes = string("body"),
            explicitMandatory = explicitMandatory,
            explicitMinVersion = explicitMinVersion
        )
        return GiteeReleaseInfo(
            name = string("name").ifBlank { tag },
            tagName = tag,
            notes = meta.cleanNotes,
            apkName = asset?.name,
            apkUrl = asset?.url,
            releaseUrl = releasePage,
            prerelease = (this["prerelease"] as? JsonPrimitive)?.booleanOrNull ?: false,
            mandatory = meta.mandatory,
            minSupportedVersion = meta.minSupportedVersion
        )
    }

    private fun readReleaseObjects(context: Context? = null): List<JsonObject> {
        val prefs = context?.let(::preferences)
        readReleaseFeedWithFallback { url ->
            val officialApi = url == OfficialReleaseFeedUrl
            val cacheKey = if (officialApi) "release_feed_official_api" else "release_feed"
            val cached = prefs?.getString(cacheKey, null)
            val connection = openConnection(url, connectTimeoutMillis = 4_000, readTimeoutMillis = 6_000)
            if (officialApi) connection.setRequestProperty("Accept", "application/vnd.github.raw+json")
            if (cached != null) prefs?.getString(cacheKey + "_etag", null)?.let {
                connection.setRequestProperty("If-None-Match", it)
            }
            try {
                val code = connection.responseCode
                when {
                    code == HttpURLConnection.HTTP_NOT_MODIFIED && cached != null -> parseReleaseFeed(cached)
                    code in 200..299 -> {
                        val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val entries = parseReleaseFeed(body)
                        require(entries.isNotEmpty()) { "GitHub 更新清单为空" }
                        prefs?.edit {
                            putString(cacheKey, body)
                            putString(cacheKey + "_etag", connection.getHeaderField("ETag"))
                        }
                        entries
                    }
                    code == HttpURLConnection.HTTP_NOT_FOUND -> null
                    else -> error("GitHub 更新清单暂不可用（HTTP $code）")
                }.also { entries ->
                    if (!entries.isNullOrEmpty()) android.util.Log.i("GnomonUpdate",
                        "source=${if (officialApi) "official-api" else "raw"} entries=${entries.size}")
                }
            } finally { connection.disconnect() }
        }?.let { return it }
        // Compatibility for repositories whose first static feed has not been published yet.
        val releases = mutableListOf<JsonObject>()
        var page = 1
        do {
            val endpoint = "$GiteeApiBase/repos/$GiteeOwner/$GiteeRepository/releases?page=$page&per_page=100"
            val entries = json.parseToJsonElement(readText(endpoint)) as? JsonArray
                ?: error("GitHub 返回了无法识别的版本列表")
            releases += entries.map { it.jsonObjectOrThrow() }
            page++
        } while (entries.size == 100 && page <= 3)
        return releases
    }

    internal fun readReleaseFeedWithFallback(read: (String) -> List<JsonObject>?): List<JsonObject>? {
        var missingFeed = false
        var lastFailure: Exception? = null
        for (url in listOf(ReleaseFeedUrl, OfficialReleaseFeedUrl)) {
            try {
                val entries = read(url)
                if (entries == null) { missingFeed = true; continue }
                require(entries.isNotEmpty()) { "GitHub 更新清单为空" }
                return entries
            } catch (failure: Exception) {
                lastFailure = failure
            }
        }
        if (missingFeed) return null
        throw IllegalStateException("GitHub 更新线路暂不可用，请检查网络后重试或打开项目发布页。", lastFailure)
    }

    private fun parseReleaseFeed(text: String): List<JsonObject> =
        (json.parseToJsonElement(text) as? JsonArray)?.map { it.jsonObjectOrThrow() }
            ?: error("GitHub 更新清单格式不正确")

    private fun JsonObject.releaseAssets(): List<ReleaseAsset> {
        val containers = listOfNotNull(this["assets"], this["attach_files"])
        return containers.flatMap { it.collectReleaseAssets() }.distinctBy { it.url }
    }

    private fun JsonElement.collectReleaseAssets(): List<ReleaseAsset> = when (this) {
        is JsonArray -> flatMap { it.collectReleaseAssets() }
        is JsonObject -> {
            val name = string("name").ifBlank { string("filename") }
            val url = listOf("browser_download_url", "download_url", "url")
                .asSequence()
                .map(::string)
                .firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
            val current = if (url != null) listOf(ReleaseAsset(name, url)) else emptyList()
            current + values.flatMap { child ->
                if (child is JsonArray || child is JsonObject) child.collectReleaseAssets() else emptyList()
            }
        }
        else -> emptyList()
    }

    private fun readText(url: String): String {
        val connection = openConnection(url)
        return connection.useResponse { input -> input.bufferedReader(Charsets.UTF_8).use { it.readText() } }
    }

    private fun downloadToFile(url: String, target: File, onProgress: (Long, Long) -> Unit) {
        val connection = openConnection(url, connectTimeoutMillis = 20_000, readTimeoutMillis = 120_000)
        val totalBytes = connection.contentLengthLong
        connection.useResponse { input ->
            target.outputStream().buffered().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var downloaded = 0L
                var lastReportedAt = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    downloaded += count
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastReportedAt >= 180L || downloaded == totalBytes) {
                        onProgress(downloaded, totalBytes)
                        lastReportedAt = now
                    }
                }
                require(totalBytes <= 0L || totalBytes == downloaded) { "安装包下载不完整" }
                onProgress(downloaded, totalBytes)
            }
        }
    }

    private fun openConnection(
        url: String,
        connectTimeoutMillis: Int = 12_000,
        readTimeoutMillis: Int = 20_000
    ): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = connectTimeoutMillis
        readTimeout = readTimeoutMillis
        requestMethod = "GET"
        setRequestProperty("Accept", "application/json, application/octet-stream")
        setRequestProperty("User-Agent", "SCVTC-Kejian/${BuildConfig.VERSION_NAME}")
    }

    private inline fun <T> HttpURLConnection.useResponse(block: (java.io.InputStream) -> T): T {
        try {
            val status = responseCode
            if (status !in 200..299) {
                val message = if (status == 403 || status == 429) "GitHub 接口暂时限流，请稍后重试或打开项目发布页"
                    else "GitHub 请求失败（HTTP $status），请检查网络后重试"
                throw IllegalStateException(message)
            }
            return inputStream.use(block)
        } finally {
            disconnect()
        }
    }
}

class UpdateDownloadForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var downloadJob: Job? = null
    private var activeTag: String? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_DOWNLOAD) return START_NOT_STICKY
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val tag = intent.getStringExtra(EXTRA_TAG).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { tag }
        val apkName = intent.getStringExtra(EXTRA_APK_NAME)
        val packageKind = intent.getStringExtra(EXTRA_PACKAGE_KIND)
            ?.let { runCatching { DownloadPackageKind.valueOf(it) }.getOrNull() }
            ?: DownloadPackageKind.AppUpdate
        if (url.isBlank() || tag.isBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (downloadJob?.isActive == true) {
            if (activeTag != tag) {
                GiteeAppUpdater.publishDownloadState(
                    UpdateDownloadState.Failed(tag, "已有其他版本正在下载，请等待完成后重试")
                )
            }
            return START_NOT_STICKY
        }

        try {
            startForeground(NOTIFICATION_ID, progressNotification(name, null, packageKind))
        } catch (_: RuntimeException) {
            GiteeAppUpdater.publishDownloadState(UpdateDownloadState.Failed(tag, "系统未允许启动下载，请重试"))
            stopSelf(startId)
            return START_NOT_STICKY
        }
        activeTag = tag
        downloadJob = serviceScope.launch {
            try {
                var lastPercent: Int? = null
                GiteeAppUpdater.performDownload(this@UpdateDownloadForegroundService, url, tag, packageKind, apkName) { downloaded, total ->
                    val state = UpdateDownloadState.Downloading(tag, name, downloaded, total)
                    GiteeAppUpdater.publishDownloadState(state)
                    val percent = state.progressPercent
                    if (percent != lastPercent || percent == null) {
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, progressNotification(name, percent, packageKind))
                        lastPercent = percent
                    }
                }.fold(
                    onSuccess = { apk ->
                        GiteeAppUpdater.publishDownloadState(UpdateDownloadState.Completed(tag, apk))
                        finishForeground(completedNotification(name, apk, packageKind))
                    },
                    onFailure = { error ->
                        val message = error.message ?: "更新下载失败"
                        GiteeAppUpdater.publishDownloadState(UpdateDownloadState.Failed(tag, message))
                        finishForeground(failedNotification(name, message, packageKind))
                    }
                )
            } finally {
                activeTag = null
                stopSelf(startId)
            }
        }
        return START_REDELIVER_INTENT
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        val downloading = GiteeAppUpdater.downloadState.value as? UpdateDownloadState.Downloading
        if (downloading != null && downloading.releaseTag == activeTag) {
            GiteeAppUpdater.publishDownloadState(UpdateDownloadState.Failed(downloading.releaseTag, "下载已中断，请重试"))
        }
        downloadJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun progressNotification(
        name: String,
        progress: Int?,
        packageKind: DownloadPackageKind
    ): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            6101,
            packageManager.getLaunchIntentForPackage(packageName) ?: Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .applyAppNotificationIcon(this)
            .setContentTitle(if (packageKind == DownloadPackageKind.CourseComponent) "正在下载课程组件" else "正在下载更新")
            .setContentText(if (progress == null) name else "$name · $progress%")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setColor(Notification.COLOR_DEFAULT)
            .requestPromotedOngoing(if (progress == null) "下载中" else "$progress%")
        if (Build.VERSION.SDK_INT >= 36) {
            builder.setStyle(downloadProgressStyle(progress))
        } else {
            builder.setProgress(100, progress ?: 0, progress == null)
        }
        return builder.build()
    }

    @Suppress("NewApi")
    private fun downloadProgressStyle(progress: Int?): Notification.ProgressStyle =
        Notification.ProgressStyle()
            // 与课程进度实时活动一致：用单个白色小圆点作为 tracker 图标，
            // 不再叠加 Point，避免进度条上出现两个重叠的进度图示。
            .setProgressTrackerIcon(
                Icon.createWithResource(this, R.drawable.ic_live_dot)
            )
            .setProgressSegments(
                listOf(
                    Notification.ProgressStyle.Segment(100)
                )
            )
            .setProgress(progress ?: 0)
            .setProgressIndeterminate(progress == null)

    private fun completedNotification(
        name: String,
        apk: File,
        packageKind: DownloadPackageKind
    ): Notification {
        val installIntent = if (packageKind == DownloadPackageKind.CourseComponent) {
            // The settings page checks the downloaded component's identity and version before
            // installation. A notification must not bypass that check.
            packageManager.getLaunchIntentForPackage(packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?: Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, ApkMimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val install = PendingIntent.getActivity(
            this,
            6102,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .applyAppNotificationIcon(this)
            .setContentTitle(if (packageKind == DownloadPackageKind.CourseComponent) "课程组件下载完成" else "更新下载完成")
            .setContentText(if (packageKind == DownloadPackageKind.CourseComponent)
                "返回 Gnomon 查看组件检查结果" else "点击安装 $name")
            .setContentIntent(install)
            .setOngoing(packageKind != DownloadPackageKind.CourseComponent)
            .setAutoCancel(packageKind == DownloadPackageKind.CourseComponent)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STATUS)
            .setColor(Notification.COLOR_DEFAULT)
            .let { builder ->
                if (packageKind == DownloadPackageKind.CourseComponent) builder
                else builder.requestPromotedOngoing("待安装")
            }
            .let { builder ->
                if (Build.VERSION.SDK_INT >= 36) {
                    builder.setStyle(downloadProgressStyle(100))
                } else {
                    builder.setProgress(100, 100, false)
                }
            }
            .build()
    }

    private fun failedNotification(
        name: String,
        message: String,
        packageKind: DownloadPackageKind
    ): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .applyAppNotificationIcon(this)
            .setContentTitle(if (packageKind == DownloadPackageKind.CourseComponent) "课程组件下载失败" else "更新下载失败")
            .setContentText("$name · $message")
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ERROR)
            .build()

    private fun finishForeground(notification: Notification) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        stopForeground(STOP_FOREGROUND_DETACH)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "应用更新", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "显示应用更新包的下载进度"
                setShowBadge(false)
            }
        )
    }

    private fun Notification.Builder.requestPromotedOngoing(shortText: String): Notification.Builder = apply {
        // 不设置 largeIcon，避免卡片里出现第二个应用图标（与课程实时活动一致）。
        runCatching {
            javaClass.getMethod("setRequestPromotedOngoing", java.lang.Boolean.TYPE).invoke(this, true)
            extras.putBoolean("android.requestPromotedOngoing", true)
            javaClass.getMethod("setShortCriticalText", String::class.java).invoke(this, shortText)
        }
    }

    companion object {
        val ACTION_DOWNLOAD = "${BuildConfig.APPLICATION_ID}.action.DOWNLOAD_UPDATE"
        const val EXTRA_URL = "update_url"
        const val EXTRA_TAG = "update_tag"
        const val EXTRA_NAME = "update_name"
        const val EXTRA_APK_NAME = "update_apk_name"
        const val EXTRA_PACKAGE_KIND = "update_package_kind"
        private const val CHANNEL_ID = "app_update_live_progress"
        private const val NOTIFICATION_ID = 20260720
    }
}

private data class ReleaseAsset(val name: String, val url: String)

internal class ParsedVersion private constructor(
    private val numbers: List<Int>,
    private val stage: Int,
    private val sequence: Int
) : Comparable<ParsedVersion> {
    override fun compareTo(other: ParsedVersion): Int {
        repeat(maxOf(numbers.size, other.numbers.size)) { index ->
            val comparison = numbers.getOrElse(index) { 0 }.compareTo(other.numbers.getOrElse(index) { 0 })
            if (comparison != 0) return comparison
        }
        return if (stage != other.stage) stage.compareTo(other.stage) else sequence.compareTo(other.sequence)
    }

    companion object {
        private val versionPattern = Regex(
            """v?(\d+(?:\.\d+)*)(?:[\s._-]*(experimental|exp|dev|alpha|beta|preview|rc)[\s._-]*(\d*))?""",
            RegexOption.IGNORE_CASE
        )

        fun parse(raw: String): ParsedVersion? {
            val match = versionPattern.matchEntire(raw.trim().substringBefore('+')) ?: return null
            val (numeric, stageName, sequenceText) = match.destructured
            val numbers = numeric.split('.').map { it.toIntOrNull() ?: return null }
            val stage = when (stageName.lowercase()) {
                "experimental", "exp", "dev" -> 0
                "alpha" -> 1
                "beta" -> 2
                "preview" -> 3
                "rc" -> 4
                else -> 5
            }
            val sequence = if (sequenceText.isEmpty()) 0 else sequenceText.toIntOrNull() ?: return null
            return ParsedVersion(numbers, stage, sequence)
        }
    }
}

private fun ReleaseAsset.isAppUpdateApk(): Boolean {
    val normalizedName = name.lowercase()
    val normalizedUrl = url.substringBefore('?').lowercase()
    val isApk = normalizedName.endsWith(".apk") || normalizedUrl.endsWith(".apk")
    return isApk && !isCourseComponent()
}

private fun ReleaseAsset.isCourseComponent(): Boolean {
    val fileName = name.lowercase()
    val urlName = url.substringBefore('?').substringAfterLast('/').lowercase()
    return listOf("coloros-course-component", "wakeup-proxy").any { it in fileName || it in urlName }
}
private fun JsonObject.string(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonElement.jsonObjectOrThrow(): JsonObject =
    this as? JsonObject ?: error("GitHub 返回了无法识别的数据")
