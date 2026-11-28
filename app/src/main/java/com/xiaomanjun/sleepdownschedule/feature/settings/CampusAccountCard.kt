package com.xiaomanjun.sleepdownschedule.feature.settings

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.scvtc.campus.CampusSyncState
import cn.scvtc.campus.CampusSyncStatus
import cn.scvtc.campus.ScvtcLoginActivity
import cn.scvtc.campus.ScvtcNativeBridge
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.EduImportActivity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownActionState
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownActionStyle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownCapsuleButton
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownPreferenceDivider
import com.xiaomanjun.sleepdownschedule.feature.importing.toIntentKey
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleProfile
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshWebSession
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.ShiguangApiAdapterCatalog
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.SwuUnifiedAuthActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.util.Date

@Composable
internal fun rememberCampusScheduleSync(profile: AutoRefreshScheduleProfile?): CampusSyncState {
    val context = LocalContext.current
    val status = CampusSyncStatus.schedule
    val sync by status.state.collectAsStateWithLifecycle()
    val nativeProfile = profile?.takeIf { it.schoolId == ScvtcNativeBridge.SCHOOL }
    val account = nativeProfile?.username
    val lastSuccess = nativeProfile?.lastRefreshAt ?: 0
    val accountKey = remember(account) { account?.let(status::accountKey) }
    LaunchedEffect(account, lastSuccess, sync.busy) {
        if (account != null && !sync.busy && sync.accountKey != accountKey) {
            withContext(Dispatchers.IO) {
                status.restore(CampusSyncStatus.preferences(context), account, lastSuccess)
            }
        }
    }
    return if (accountKey != null && sync.accountKey == accountKey) sync else CampusSyncState(
        lastSuccess = lastSuccess,
        message = if (lastSuccess > 0) "本机缓存" else "尚未同步"
    )
}

internal suspend fun refreshCampusSchedule(context: Context) {
    val needsLogin = withContext(Dispatchers.IO) {
        val profile = AutoRefreshScheduleStore.load(context)
        if (profile?.schoolId != ScvtcNativeBridge.SCHOOL) {
            true
        } else {
            ScvtcNativeBridge.sync(context, profile.username).requiresAuthentication
        }
    }
    if (needsLogin) withContext(Dispatchers.Main) {
        context.startActivity(Intent(context, ScvtcLoginActivity::class.java))
    }
}

@Composable
internal fun CampusAccountCard(
    title: String,
    profile: AutoRefreshScheduleProfile?,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    selected: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    surfaceModifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sync = rememberCampusScheduleSync(profile)
    val native = profile?.schoolId == ScvtcNativeBridge.SCHOOL
    var refreshing by remember { mutableStateOf(false) }
    var loggingIn by remember { mutableStateOf(false) }
    val busy = refreshing || sync.busy
    val lastSuccess = maxOf(profile?.lastRefreshAt ?: 0, sync.lastSuccess)
    val lastRefresh = remember(lastSuccess) {
        if (lastSuccess == 0L) "尚未刷新" else
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(lastSuccess))
    }
    val account = when {
        profile == null -> "尚未连接学校账号"
        profile.username.isNotBlank() -> "学号 ${maskAccount(profile.username)}"
        profile.sessionOnly -> "已保留教务登录态"
        else -> "教务账号已连接"
    }

    SettingsGroup(backdrop, config, modifier, surfaceModifier = surfaceModifier) {
        val body: @Composable (Bitmap?, (() -> Unit)?) -> Unit = { avatar, editAvatar ->
            Row(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 0.10f else 0f))
                    .clickable(role = Role.Button, onClick = onOpenSettings)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(52.dp).then(
                        if (editAvatar == null) Modifier else Modifier
                            .clickable(role = Role.Button, onClick = editAvatar)
                            .semantics { contentDescription = "更换头像" }
                    )
                ) {
                    CampusAvatarImage(avatar, Modifier.matchParentSize(), iconSize = 32.dp)
                    if (editAvatar != null) {
                        Icon(
                            painterResource(R.drawable.ic_edit),
                            contentDescription = null,
                            modifier = Modifier.align(Alignment.BottomEnd)
                                .size(20.dp)
                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                .padding(3.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    profile?.let { Text(it.schoolName, style = MaterialTheme.typography.bodyMedium) }
                    Text(account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("最近成功刷新 · $lastRefresh", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        when {
                            native -> sync.message
                            refreshing -> "正在刷新课表…"
                            profile != null -> profile.lastResult
                            else -> "尚未同步"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SettingsForwardIndicator()
            }
        }
        if (profile == null) body(null, null) else
            EditableCampusAvatar(profile, config, backdrop) { avatar, edit -> body(avatar, edit) }

        SleepDownPreferenceDivider()
        BoxWithConstraints(Modifier.fillMaxWidth().padding(14.dp)) {
            val refresh: @Composable (Modifier) -> Unit = { buttonModifier ->
                SleepDownCapsuleButton(
                    label = if (busy) "正在刷新" else "立即刷新",
                    modifier = buttonModifier,
                    state = if (busy) SleepDownActionState.Busy else SleepDownActionState.Ready,
                    enabled = !loggingIn,
                    onClick = {
                        refreshing = true
                        scope.launch {
                            try {
                                when {
                                    profile == null || native -> refreshCampusSchedule(context)
                                    profile.sessionOnly -> openCampusAdapter(context, profile, relogin = false)
                                    else -> AutoRefreshScheduleCoordinator.refreshSaved(context)
                                }
                            } finally {
                                refreshing = false
                            }
                        }
                    }
                )
            }
            val relogin: @Composable (Modifier) -> Unit = { buttonModifier ->
                SleepDownCapsuleButton(
                    label = if (loggingIn) "正在打开" else "重新登录",
                    modifier = buttonModifier,
                    style = SleepDownActionStyle.Secondary,
                    state = if (loggingIn) SleepDownActionState.Busy else SleepDownActionState.Ready,
                    enabled = !busy,
                    onClick = {
                        if (profile == null || native) {
                            context.startActivity(Intent(context, ScvtcLoginActivity::class.java))
                        } else {
                            loggingIn = true
                            scope.launch {
                                try {
                                    openCampusAdapter(context, profile, relogin = true)
                                } finally {
                                    loggingIn = false
                                }
                            }
                        }
                    }
                )
            }
            if (shouldStackCampusCardActions(maxWidth.value, LocalDensity.current.fontScale)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    refresh(Modifier.fillMaxWidth())
                    relogin(Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    refresh(Modifier.weight(1f))
                    relogin(Modifier.weight(1f))
                }
            }
        }
    }
}

internal fun shouldStackCampusCardActions(
    maxWidthDp: Float,
    fontScale: Float
): Boolean = maxWidthDp < 224f * fontScale.coerceAtLeast(1f)

private suspend fun openCampusAdapter(context: Context, profile: AutoRefreshScheduleProfile, relogin: Boolean) {
    val adapters = try {
        if (profile.sessionOnly) ShiguangApiAdapterCatalog.loadLoginAdapters(context)
        else ShiguangApiAdapterCatalog.loadSupported(context)
    } catch (_: IOException) {
        Toast.makeText(context, "学校列表读取失败，请重试", Toast.LENGTH_SHORT).show()
        return
    }
    val adapter = ShiguangApiAdapterCatalog.find(adapters, profile.schoolId, profile.adapterId)
    if (adapter == null) {
        Toast.makeText(context, "该教务入口已更新，请到同步设置重新选择学校", Toast.LENGTH_LONG).show()
        return
    }
    val intent = if (relogin) {
        SwuUnifiedAuthActivity.intent(context, adapter, profile.scheduleId)
    } else {
        Intent(context, EduImportActivity::class.java)
            .putExtra("edu_adapter", adapter.toIntentKey())
            .putExtra(AutoRefreshWebSession.RestoreSessionExtra, true)
    }
    context.startActivity(intent)
}
