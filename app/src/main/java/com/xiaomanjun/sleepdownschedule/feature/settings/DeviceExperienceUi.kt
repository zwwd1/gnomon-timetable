package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.app.config.DeviceExperience
import com.xiaomanjun.sleepdownschedule.app.config.IconColorMode
import com.xiaomanjun.sleepdownschedule.app.config.Presence
import com.xiaomanjun.sleepdownschedule.app.config.SleepDownRemoteConfig
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.core.identity.LauncherPalette
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.AccentRecommendation
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.rgbPattern
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalIconMotion
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalSleepDownMotionEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownActionStyle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownCapsuleButton

private val localAccents = listOf(
    AccentRecommendation("蓝青", "#2878E5"), AccentRecommendation("暮光", "#984BC0"),
    AccentRecommendation("晨曦", "#B85513"), AccentRecommendation("翡翠", "#14785F")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeviceAppearanceControls(config: ScheduleConfigEntity, backdrop: Backdrop?) {
    val context = LocalContext.current
    val device by DeviceExperience.state.collectAsStateWithLifecycle()
    val remote by SleepDownRemoteConfig.publicConfig.collectAsStateWithLifecycle()
    val paletteRevision by AppIconManager.paletteRevision.collectAsStateWithLifecycle()
    val launcher = remember(context, paletteRevision) { AppIconManager.palette(context) }
    SettingsGroup(backdrop, config) {
        SettingsInfoRow("桌面图标颜色", launcher.label)
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LauncherPalette.entries.forEach { palette ->
                val selected = palette == launcher
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .selectable(selected, role = Role.RadioButton) { AppIconManager.setPalette(context, palette) }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LauncherSwatch(palette)
                    Text(palette.label, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        SettingsDivider()
        SettingsToggleRow("系统动态配色", "使用系统壁纸动态强调色", device.monet, backdrop) {
            DeviceExperience.update { current -> current.copy(monet = it) }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("全局图标配色", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                IconColorMode.entries.forEach { mode ->
                    SleepDownCapsuleButton(
                        label = mode.title,
                        style = if (mode == device.iconColorMode) SleepDownActionStyle.Primary else SleepDownActionStyle.Secondary,
                        onClick = { DeviceExperience.update { it.copy(iconColorMode = mode) } }
                    )
                }
            }
            if (device.iconColorMode == IconColorMode.CUSTOM) {
                RgbColorEditor(device.iconColor, "图标颜色") { chosen ->
                    DeviceExperience.update { it.copy(iconColor = chosen) }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("应用强调色", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SleepDownCapsuleButton("推荐", onClick = { DeviceExperience.update { it.copy(accent = null, monet = false) } })
                (localAccents + remote.accents).distinctBy { it.rgb }.forEach { item ->
                    Swatch(item.name, item.rgb, device.accent == item.rgb && !device.monet) {
                        DeviceExperience.update { it.copy(accent = item.rgb, monet = false) }
                    }
                }
            }
            RgbColorEditor(device.accent ?: remote.recommendedAccent ?: "#2878E5", "应用强调色") { chosen ->
                DeviceExperience.update { it.copy(accent = chosen, monet = false) }
            }
        }
    }
}

@Composable
private fun RgbColorEditor(initial: String, label: String, onApply: (String) -> Unit) {
    var custom by remember(initial) { mutableStateOf(initial) }
    OutlinedTextField(custom, { custom = it.take(7) }, singleLine = true, label = { Text("$label · #RRGGBB") })
    val inputColor = custom.takeIf(rgbPattern::matches) ?: initial
    val hsv = remember(inputColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(inputColor), it) }
    }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Text("色相", style = MaterialTheme.typography.labelMedium)
    Slider(value = hsv[0], onValueChange = { hue ->
        if ((hue / 30f).toInt() != (hsv[0] / 30f).toInt()) {
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
        }
        val rgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, hsv[1].coerceAtLeast(.35f), hsv[2].coerceAtLeast(.4f)))
        custom = "#" + (rgb and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()
    }, valueRange = 0f..359.9f)
    SleepDownCapsuleButton("应用颜色", enabled = rgbPattern.matches(custom), onClick = { onApply(custom.uppercase()) })
}

@Composable
private fun LauncherSwatch(palette: LauncherPalette) {
    val background = when (palette) {
        LauncherPalette.FOLLOW -> if (androidx.compose.foundation.isSystemInDarkTheme()) {
            R.drawable.gnomon_icon_bg_dark
        } else R.drawable.campus_icon_background
        LauncherPalette.COBALT -> R.drawable.campus_icon_background
        LauncherPalette.OBSIDIAN -> R.drawable.gnomon_icon_bg_dark
        LauncherPalette.TWILIGHT -> R.drawable.gnomon_icon_bg_twilight
        LauncherPalette.AMBER -> R.drawable.gnomon_icon_bg_amber
        LauncherPalette.JADE -> R.drawable.gnomon_icon_bg_jade
        LauncherPalette.PORCELAIN -> R.drawable.gnomon_icon_bg_porcelain
    }
    val foreground = if (palette in listOf(LauncherPalette.JADE, LauncherPalette.OBSIDIAN, LauncherPalette.PORCELAIN)) R.drawable.gnomon_icon_fg_minimal
    else R.drawable.campus_icon_foreground
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))) {
        Image(painterResource(background), null, Modifier.matchParentSize())
        Image(painterResource(foreground), null, Modifier.matchParentSize())
    }
}

@Composable
private fun Swatch(label: String, rgb: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(12.dp).background(Color(android.graphics.Color.parseColor(rgb)), CircleShape))
        SleepDownCapsuleButton(label, onClick = onClick, style =
            if (selected) SleepDownActionStyle.Primary else SleepDownActionStyle.Secondary)
    }
}

@Composable
internal fun DevicePrivacyControls(config: ScheduleConfigEntity, backdrop: Backdrop?) {
    val device by DeviceExperience.state.collectAsStateWithLifecycle()
    var code by remember(device.supporterCode) { mutableStateOf(device.supporterCode) }
    SettingsGroup(backdrop, config) {
        SettingsToggleRow("隐私防截屏", "阻止系统截图、录屏以及最近任务缩略图", device.secureScreen, backdrop) {
            DeviceExperience.update { current -> current.copy(secureScreen = it) }
        }
        SettingsToggleRow("参与匿名在线统计", "仅在前台发送随机会话标识、版本和平台", device.sharePresence, backdrop) {
            DeviceExperience.update { current -> current.copy(sharePresence = it) }
        }
        SettingsDivider()
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(code, { code = it.take(64) }, label = { Text("赞赏徽章码") }, singleLine = true)
            SleepDownCapsuleButton("保存徽章码", onClick = { DeviceExperience.update { it.copy(supporterCode = code) } })
        }
    }
}

@Composable
internal fun UserActivityChip(config: ScheduleConfigEntity, backdrop: Backdrop?, foreground: Color = MaterialTheme.colorScheme.onSurface) {
    val days by Presence.days.collectAsStateWithLifecycle()
    val summary by Presence.summary.collectAsStateWithLifecycle()
    val remote by SleepDownRemoteConfig.publicConfig.collectAsStateWithLifecycle()
    val device by DeviceExperience.state.collectAsStateWithLifecycle()
    val thresholds = listOf(0, 7, 30, 90, 180, 365)
    val rank = thresholds.indexOfLast { days >= it }.coerceAtLeast(0)
    val supporter = remote.supporterBadges.firstOrNull { it.code == device.supporterCode }?.title
    var details by remember { mutableStateOf(false) }
    val pulse = if (LocalIconMotion.current && LocalSleepDownMotionEnabled.current) {
        rememberInfiniteTransition(label = "在线状态").animateFloat(
            .56f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "呼吸"
        )
    } else null
    val dot = if (summary != null) Color(0xFF23B47F) else Color(0xFF469F9F)
    Row(
        Modifier.clip(CircleShape).background(foreground.copy(alpha = .085f))
            .clickable(role = Role.Button) { details = true }.padding(horizontal = 9.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).graphicsLayer { alpha = pulse?.value ?: 1f }.background(dot, CircleShape))
        Text(summary?.let { "${it.onlineCount} 人在线" } ?: "在用 · Lv.${rank + 1}",
            color = foreground, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
    if (details) {
        LiquidAlertDialog(
            title = "在用 · Lv.${rank + 1}",
            message = listOfNotNull("本机活跃 $days 天", supporter).joinToString("\n"),
            actions = listOf(LiquidAlertAction("完成", LiquidAlertActionStyle.Primary, onClick = { details = false })),
            backdrop = backdrop, config = config, onDismissRequest = { details = false }
        )
    }
}
