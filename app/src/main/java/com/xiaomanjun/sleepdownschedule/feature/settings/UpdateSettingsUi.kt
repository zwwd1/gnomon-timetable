package com.xiaomanjun.sleepdownschedule.feature.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.app.ui.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.feature.update.*
import kotlinx.coroutines.launch
import java.io.File

internal data class UpdateCheckUiOutcome(
    val latest: GiteeReleaseInfo?,
    val dialog: SettingsUpdateDialog?,
    val message: String
)

internal fun resolveUpdateCheckUiOutcome(
    result: GiteeUpdateCheckResult,
    currentVersionName: String
): UpdateCheckUiOutcome = when (result) {
    is GiteeUpdateCheckResult.UpToDate -> UpdateCheckUiOutcome(
        latest = null,
        dialog = null,
        message = "当前已是最新版本（$currentVersionName）"
    )
    is GiteeUpdateCheckResult.UpdateAvailable -> {
        val release = result.release
        val mandatory = GiteeAppUpdater.isMandatoryUpdate(release, currentVersionName)
        UpdateCheckUiOutcome(
            latest = release,
            dialog = if (release.apkUrl.isNullOrBlank()) SettingsUpdateDialog.NoApk(release, mandatory)
                else SettingsUpdateDialog.Available(release, mandatory),
            message = if (mandatory) "发现重要更新 ${release.tagName}" else "发现新版本 ${release.tagName}"
        )
    }
}

@Composable
internal fun UpdateSettingsScreen(state: AppState, backdrop: Backdrop?, update: (ScheduleConfigEntity) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val latest by GiteeAppUpdater.latestRelease.collectAsState()
    var checkedAt by remember { mutableLongStateOf(GiteeAppUpdater.lastSuccessfulCheck(context)) }
    var automatic by remember(state.config.autoCheckUpdates) { mutableStateOf(state.config.autoCheckUpdates) }
    val reminder by GiteeAppUpdater.showUpdateBadge.collectAsState()
    val downloadState by GiteeAppUpdater.downloadState.collectAsState()
    var dialog by remember { mutableStateOf<SettingsUpdateDialog?>(null) }
    var downloaded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    fun install(file: File) {
        if (GiteeAppUpdater.latestRelease.value?.let {
                GiteeAppUpdater.isMandatoryUpdate(it, BuildConfig.VERSION_NAME)
            } == true
        ) return
        try {
            GiteeAppUpdater.launchInstaller(context, file)
            dialog = null
        } catch (_: ActivityNotFoundException) {
            dialog = SettingsUpdateDialog.Error("无法启动安装", "请确认设备有可用的系统安装程序后重试") {
                install(file)
            }
        } catch (_: IllegalArgumentException) {
            dialog = SettingsUpdateDialog.Error("无法打开安装包", "请返回更新页重新下载")
        } catch (_: SecurityException) {
            dialog = SettingsUpdateDialog.Error("无法启动安装", "系统拒绝了安装请求，请检查安装权限后重试")
        }
    }
    val installPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        downloaded?.let { path ->
            if (GiteeAppUpdater.canRequestPackageInstalls(context)) install(File(path))
        }
    }
    fun check() {
        if (busy) return
        busy = true
        message = null
        dialog = null
        scope.launch {
            try {
                GiteeAppUpdater.checkForUpdate(context, BuildConfig.VERSION_NAME).fold(onSuccess = { result ->
                    checkedAt = GiteeAppUpdater.lastSuccessfulCheck(context)
                    val outcome = resolveUpdateCheckUiOutcome(result, BuildConfig.VERSION_NAME)
                    message = outcome.message
                    dialog = outcome.dialog?.takeUnless { it.mandatory }
                }, onFailure = { dialog = SettingsUpdateDialog.Error("检查更新失败", "请检查网络后重试", retry = ::check) })
            } finally { busy = false }
        }
    }
    fun download(release: GiteeReleaseInfo) {
        if (busy || GiteeAppUpdater.isMandatoryUpdate(release, BuildConfig.VERSION_NAME)) return
        busy = true
        scope.launch {
            dialog = SettingsUpdateDialog.Downloading(release)
            try {
                GiteeAppUpdater.downloadApk(context, release).fold(onSuccess = { file ->
                    downloaded = file.absolutePath
                    if (GiteeAppUpdater.canRequestPackageInstalls(context)) install(file)
                    else dialog = SettingsUpdateDialog.InstallPermissionRequired()
                }, onFailure = { error ->
                    dialog = SettingsUpdateDialog.Error(
                        title = "下载未完成",
                        message = error.message ?: "请检查网络后重试",
                        retry = { download(release) }
                    )
                })
            } finally { busy = false }
        }
    }
    SleepDownSecondaryPageList(detailContentTopPadding(), DockScrollPadding, Modifier.fillMaxSize()) {
        item { GlassPreferenceSection("版本") { SettingsGroup(backdrop, state.config) {
            SettingsInfoRow("当前版本", "Gnomon 课程表 ${BuildConfig.VERSION_NAME}")
            SettingsDivider()
            SettingsActionRow(
                title = "检查更新",
                subtitle = "发现新版时在应用内下载，随后由系统确认安装",
                buttonText = if (busy) "检查中…" else "检查",
                iconRes = R.drawable.ic_refresh,
                backdrop = backdrop,
                actionState = if (busy) SleepDownActionState.Busy else SleepDownActionState.Ready,
                onClick = ::check
            )
            SettingsDivider()
            SettingsInfoRow("上次检查", if (checkedAt == 0L) "尚未检查" else
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                    .format(java.util.Date(checkedAt)))
            message?.let {
                SettingsDivider()
                SettingsInfoRow("检查结果", it)
            }
            if (downloadState.releaseTag == latest?.tagName) {
                when (val dl = downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        SettingsDivider()
                        val detail = dl.progressPercent?.let { "正在后台下载 ${dl.releaseName} · $it%" }
                            ?: "正在后台下载 ${dl.releaseName}…"
                        SettingsInfoRow("下载进度", detail)
                    }
                    is UpdateDownloadState.Completed -> if (dl.apk.exists()) {
                        SettingsDivider()
                        SettingsActionRow(
                            title = "安装包已就绪",
                            subtitle = "点击直接调用系统安装 ${dl.apk.name}",
                            buttonText = "立即安装",
                            iconRes = R.drawable.ic_download,
                            backdrop = backdrop,
                            onClick = {
                                if (GiteeAppUpdater.canRequestPackageInstalls(context)) install(dl.apk)
                                else {
                                    downloaded = dl.apk.absolutePath
                                    dialog = SettingsUpdateDialog.InstallPermissionRequired()
                                }
                            }
                        )
                    }
                    else -> Unit
                }
            }
        } } }
        item { GlassPreferenceSection("检查与提醒") { SettingsGroup(backdrop, state.config) {
            SettingsToggleRow("自动更新弹窗", "打开应用时提示可选更新，必要更新始终提示", automatic, backdrop) {
                automatic = it; update(state.config.copy(autoCheckUpdates = it))
            }
            SettingsDivider()
            SettingsToggleRow("更新提醒", "有新版本时在「关于与更新」显示提醒红点", reminder, backdrop) {
                GiteeAppUpdater.setRemindersEnabled(context, it)
            }
            SettingsDivider()
            SettingsInfoRow("更新通道", "所有版本统一使用 GitHub 官方更新通道")
        } } }
        latest?.let { release -> item { SettingsGroup(backdrop, state.config) {
            Text(release.notes, Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
            if (!release.apkUrl.isNullOrBlank()) {
                SettingsActionRow(
                    title = "下载此版本",
                    subtitle = "在应用内下载 APK 安装包",
                    buttonText = "下载",
                    iconRes = R.drawable.ic_download,
                    backdrop = backdrop,
                    enabled = !busy,
                    actionStyle = SleepDownActionStyle.Secondary,
                    onClick = { download(release) }
                )
                SettingsDivider()
            }
            SettingsNavigationRow("查看发布页", "在应用内打开 GitHub 版本说明，可随时切到浏览器", onClick = { context.openInAppProjectPage(release.releaseUrl) })
        } } }
    }
    SettingsUpdateDialogHost(dialog, backdrop, state.config, onDismiss = { dialog = null },
        onDownload = ::download, onOpenRelease = { context.openInAppProjectPage(it.releaseUrl) },
        onOpenBackup = { context.openInAppProjectPage("https://github.com/zwwd1/gnomon-timetable/releases") },
        onRequestInstallPermission = { installPermission.launch(GiteeAppUpdater.unknownSourcesSettingsIntent(context)) },
        onInstallReadyApk = ::install)
}
