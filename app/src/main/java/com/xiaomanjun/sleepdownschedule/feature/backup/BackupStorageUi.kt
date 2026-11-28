package com.xiaomanjun.sleepdownschedule.feature.backup

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.feature.settings.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField

private enum class WebDavAction(
    val ready: String,
    val working: String,
    val done: String,
    val style: SleepDownActionStyle
) {
    Save("加密保存连接", "正在保存连接…", "连接已保存", SleepDownActionStyle.Secondary),
    Test("测试连接 / 刷新历史", "正在连接 WebDAV…", "连接成功 · 刷新历史", SleepDownActionStyle.Secondary),
    Upload("上传一份完整备份", "正在备份并上传…", "已上传 · 再上传一份", SleepDownActionStyle.Primary),
    Remove("移除本机连接信息", "正在移除连接…", "本机连接已移除", SleepDownActionStyle.Warning)
}

@Composable
internal fun BackupStoragePanel(state: AppState, backdrop: Backdrop?, onOpenPreview: (Uri) -> Unit) {
    val app = LocalContext.current.applicationContext as CourseScheduleApp
    val scope = rememberCoroutineScope()
    val history = remember(app) { LocalBackupHistory(app) }
    val store = remember(app) { WebDavConfigStore(app) }
    var local by remember { mutableStateOf<List<File>>(emptyList()) }
    var remote by remember { mutableStateOf<List<WebDavEntry>>(emptyList()) }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var loadingConnection by remember { mutableStateOf(true) }
    var activeAction by remember { mutableStateOf<WebDavAction?>(null) }
    var completedAction by remember { mutableStateOf<WebDavAction?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    fun task(label: String, action: WebDavAction? = null, block: suspend () -> String) {
        if (busy != null) return
        busy = label
        activeAction = action
        completedAction = null
        notice = null
        scope.launch {
            try {
                notice = block()
                completedAction = action
            }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { notice = if (error is java.net.SocketTimeoutException) "连接超时，请检查网络与 WebDAV 地址" else error.message ?: "备份操作未完成" }
            finally {
                activeAction = null
                busy = null
            }
        }
    }
    LaunchedEffect(store) {
        try {
            local = withContext(Dispatchers.IO) { history.list() }
            withContext(Dispatchers.IO) { store.load() }?.let { url = it.url; username = it.username; password = it.password }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            notice = error.message ?: "读取 WebDAV 连接失败"
        } finally {
            loadingConnection = false
        }
    }
    fun client(): WebDavBackupClient {
        require(username.isNotBlank() && password.isNotBlank()) { "请填写 WebDAV 账号与应用密码" }
        return WebDavBackupClient(WebDavConfig(url, username, password))
    }
    val canEditConnection = busy == null && !loadingConnection
    fun connectionEdited() {
        completedAction = null
        remote = emptyList()
        notice = null
    }
    @Composable
    fun Action(action: WebDavAction, block: suspend () -> String) {
        val isActive = activeAction == action
        val done = completedAction == action
        val repeatable = action == WebDavAction.Test || action == WebDavAction.Upload
        SleepDownCapsuleButton(
            label = when {
                isActive -> action.working
                done -> action.done
                else -> action.ready
            },
            style = action.style,
            state = when {
                isActive -> SleepDownActionState.Busy
                done -> SleepDownActionState.Done
                else -> SleepDownActionState.Ready
            },
            enabled = isActive || (canEditConnection && (!done || repeatable)),
            modifier = Modifier.fillMaxWidth(),
            onClick = { task(action.working, action, block) }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassPreferenceSection("本地备份历史") {
            SettingsGroup(backdrop, state.config) {
                SleepDownPreferenceRow(
                    title = "新建完整备份",
                    summary = "全部课表、设置与图片 · 仅保存在本机",
                    enabled = canEditConnection,
                    tail = SleepDownRowTail.Arrow {
                        task("正在保存本地备份…") {
                            local = listOf(history.create()) + local
                            "本地备份已完成"
                        }
                    }
                )
                local.forEach { file ->
                    SettingsDivider()
                    SettingsNavigationRow(file.name.removePrefix("Gnomon-").substringBeforeLast('-').take(24),
                        "%.2f MB · 点此预览恢复".format(file.length() / 1048576.0), onClick = { if (busy == null) onOpenPreview(Uri.fromFile(file)) })
                    SleepDownCapsuleButton(
                        "删除这份备份",
                        onClick = { deleteTarget = file },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        style = SleepDownActionStyle.Warning,
                        enabled = busy == null
                    )
                }
                if (local.isEmpty()) Text(
                    if (loadingConnection) "正在读取本地备份…" else "还没有本地备份",
                    Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall
                )
            }
        }
        GlassPreferenceSection("WebDAV 手动备份") {
            SettingsGroup(backdrop, state.config) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("使用自己的 HTTPS WebDAV 目录。连接信息加密留在本机，不进入备份。上传内容与完整本地备份相同。", style = MaterialTheme.typography.bodySmall)
                    MiuixTextField(url, { url = it; connectionEdited() }, label = "WebDAV 目录地址 · HTTPS",
                        singleLine = true, enabled = canEditConnection, modifier = Modifier.fillMaxWidth())
                    MiuixTextField(username, { username = it; connectionEdited() }, label = "账号", singleLine = true,
                        enabled = canEditConnection, modifier = Modifier.fillMaxWidth())
                    MiuixTextField(password, { password = it; connectionEdited() }, label = "应用密码", singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { TextButton(onClick = { showPassword = !showPassword }, enabled = canEditConnection) { Text(if (showPassword) "隐藏" else "显示") } },
                        enabled = canEditConnection, modifier = Modifier.fillMaxWidth())
                    Action(WebDavAction.Save) {
                        withContext(Dispatchers.IO) { store.save(WebDavConfig(url, username, password)) }
                        "连接信息已加密保存"
                    }
                    Action(WebDavAction.Test) {
                        val entries = withContext(Dispatchers.IO) { client().run { prepare(); list() } }
                        remote = entries
                        "连接成功，找到 ${entries.size} 份 Gnomon 备份"
                    }
                    Action(WebDavAction.Upload) {
                        val dav = client()
                        val file = history.create()
                        local = listOf(file) + local
                        val name = withContext(Dispatchers.IO) { dav.prepare(); dav.upload(file) }
                        try {
                            remote = withContext(Dispatchers.IO) { dav.list() }
                            "上传完成：$name。本机同时保留一份。"
                        } catch (error: java.io.IOException) {
                            "备份已上传，本机也已保存；远端列表刷新失败，请手动刷新历史。"
                        }
                    }
                    Action(WebDavAction.Remove) {
                        withContext(Dispatchers.IO) { store.clear() }
                        password = ""
                        username = ""
                        url = ""
                        remote = emptyList()
                        showPassword = false
                        "本机连接已移除，远端备份未改动"
                    }
                    Text("每次上传独立保存，不覆盖旧历史。恢复前将下载、校验并展示范围，确认后才替换当前数据。", style = MaterialTheme.typography.bodySmall)
                }
                remote.forEach { entry ->
                    SettingsDivider()
                    SettingsNavigationRow(entry.name.removePrefix("Gnomon-").take(24),
                        "%.2f MB · ${entry.modified} · 下载并预览".format(entry.bytes / 1048576.0), onClick = {
                            task("正在下载并校验备份…") {
                                val file = withContext(Dispatchers.IO) {
                                    val target = File.createTempFile("webdav-", ".sleepdown", app.cacheDir)
                                    client().download(entry.name, target); target
                                }
                                onOpenPreview(Uri.fromFile(file)); "已校验，等待确认恢复"
                            }
                        })
                }
            }
        }
        if (activeAction == null) busy?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
    deleteTarget?.let { target -> LiquidAlertDialog("删除这份本地备份？", target.name,
        listOf(LiquidAlertAction("取消", LiquidAlertActionStyle.Secondary) { deleteTarget = null },
            LiquidAlertAction("删除", LiquidAlertActionStyle.Destructive) {
                deleteTarget = null
                task("正在删除…") {
                    withContext(Dispatchers.IO) { history.delete(target) }
                    local = local - target
                    "已删除所选备份"
                }
            }), backdrop, state.config, { deleteTarget = null }) }
}
