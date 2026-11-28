package cn.scvtc.campus.guide

import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kyant.shapes.Capsule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun GuideNotice(alreadyRead: Boolean, onBack: () -> Unit, onContinue: () -> Unit) {
    var checked by rememberSaveable { mutableStateOf(alreadyRead) }
    var details by rememberSaveable { mutableStateOf(false) }
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val palette = guideCanvasColors(dark)
    val haptic = LocalHapticFeedback.current
    GuideStepPage(
        stepTag = "第 1 步 · 使用说明",
        title = "开始前，先了解这几件事",
        subtitle = "透明说明数据边界与使用方式，安心导入你的校园课表。",
        onBack = onBack,
        action = "确认并继续",
        enabled = checked,
        reduceMotion = false,
        onContinue = onContinue
    ) {
        GuideFactCard("1", "社区维护，非学校官方", "课表、成绩与校历调整最终以学校教务系统及学院通知为准。", dark)
        GuideFactCard("2", "账号凭据仅本机安全使用", "学校认证及验证码全程由你本人完成，同步期间切勿将密码或 Cookie 发给他人。", dark)
        GuideFactCard("3", "演示页仅作交互示意", "后续动画为原生绘制示例，不会自动登录或改写真实课程；未开通知也能完整看课表。", dark)

        GuideFrostedCard(
            dark = dark,
            corner = 18.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 36.dp)
                    .clickable(role = Role.Button) { details = !details },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("隐私与开源项目说明", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.ink)
                Icon(
                    imageVector = if (details) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = palette.muted,
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(
                visible = details,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Text(
                    guidePrivacySummary,
                    fontSize = 12.5.sp,
                    lineHeight = 20.sp,
                    color = palette.muted,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }

        val checkFill by animateColorAsState(
            if (checked) palette.accent else Color.Transparent,
            tween(220),
            label = "guide-agree-fill"
        )
        GuideFrostedCard(
            dark = dark,
            corner = 20.dp,
            highlighted = checked,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .toggleable(checked, role = Role.Checkbox) {
                    haptic.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                    checked = it
                }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(checkFill)
                        .border(1.6.dp, if (checked) palette.accent else palette.muted.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (checked) {
                        Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }
                Text(
                    "我已阅读并了解使用说明与非官方声明",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.ink
                )
            }
        }
    }
}

private data class Readiness(val network: Boolean, val notifications: Boolean)

@Composable
internal fun GuideReadiness(onBack: () -> Unit, onContinue: () -> Unit) {
    val context = LocalContext.current
    val life = LocalLifecycleOwner.current.lifecycle
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val palette = guideCanvasColors(dark)
    var refresh by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<Readiness?>(null) }
    DisposableEffect(life) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh++ }
        life.addObserver(observer)
        onDispose { life.removeObserver(observer) }
    }
    LaunchedEffect(refresh) {
        status = withContext(Dispatchers.Default) {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val capabilities = manager?.activeNetwork?.let { manager.getNetworkCapabilities(it) }
            Readiness(
                capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            )
        }
    }
    fun settings(intent: Intent, fallback: Intent) {
        try { context.startActivity(intent) }
        catch (_: android.content.ActivityNotFoundException) { context.startActivity(fallback) }
    }
    GuideStepPage(
        stepTag = "第 2 步 · 环境检查",
        title = "检查网络与通知状态",
        subtitle = "读取当前设备真实权限；也可先看操作演示，稍后再开启。",
        onBack = onBack,
        action = "看操作演示",
        enabled = true,
        reduceMotion = false,
        onContinue = onContinue,
        headerExtra = {
            Box(
                Modifier
                    .clip(Capsule())
                    .background(palette.cardSurface)
                    .border(1.dp, palette.cardBorder, Capsule())
                    .clickable(role = Role.Button) { refresh++ }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("重新检测", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.accent)
            }
        }
    ) {
        GuideFactCard(
            number = "1",
            title = "网络连接",
            detail = when (status?.network) {
                true -> "系统已连通可用网络；教务内网能否访问将在登录时进一步核验。"
                false -> "当前尚未连网。可以先看操作演示与离线课表，联网后再同步。"
                null -> "正在读取系统网络状态…"
            },
            dark = dark,
            badgeText = when (status?.network) {
                true -> "已就绪"
                false -> "未连网"
                null -> "检测中"
            },
            badgePositive = status?.network,
            actionText = if (status?.network == false) "打开网络设置" else null,
            onAction = {
                settings(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY), Intent(Settings.ACTION_WIRELESS_SETTINGS))
            }
        )
        GuideFactCard(
            number = "2",
            title = "上课通知权限",
            detail = when (status?.notifications) {
                true -> "系统通知已允许。导入课表后可在课程设置中设定提前提醒时间。"
                false -> "系统通知暂未允许，不影响查看课表。需要课前推送提醒时再开启即可。"
                null -> "正在读取通知权限状态…"
            },
            dark = dark,
            badgeText = when (status?.notifications) {
                true -> "已开启"
                false -> "未授权"
                null -> "检测中"
            },
            badgePositive = status?.notifications,
            actionText = if (status?.notifications == false) "去开启通知" else null,
            onAction = {
                settings(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName))
                )
            }
        )
        Text(
            "学校身份验证与验证码将在真实教务页面中完成，此处仅作本地状态检查。",
            color = palette.muted,
            fontSize = 12.5.sp,
            lineHeight = 20.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
internal fun GuideCompletion(warm: Boolean, reduceMotion: Boolean, onBack: () -> Unit, onFinish: () -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val palette = guideCanvasColors(dark)
    val arrival = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) arrival.snapTo(1f) else arrival.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    GuideStepPage(
        stepTag = "全部完成",
        title = "准备好开始你的校园日常",
        subtitle = "随时可以从「个人中心 → 使用指南」再次打开这份演示。",
        onBack = onBack,
        action = "进入 Gnomon 课程表",
        enabled = true,
        reduceMotion = reduceMotion,
        onContinue = onFinish
    ) {
        GuideFrostedCard(
            dark = dark,
            corner = 26.dp,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
            modifier = Modifier.graphicsLayer {
                alpha = arrival.value
                translationY = if (reduceMotion) 0f else (1f - arrival.value) * 28.dp.toPx()
            }
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(palette.accentSoft)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painterResource(com.xiaomanjun.sleepdownschedule.R.drawable.brand_app_icon),
                        contentDescription = if (warm) "Gnomon 图标" else null,
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text("先导入，再核对，最后开启提醒", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = palette.ink)
                Spacer(Modifier.height(8.dp))
                Text(
                    "还没登录教务也没关系，进入主界面后可随时导入课表或手动添加课程。",
                    color = palette.muted,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("教务直连", "液态玻璃", "桌面组件").forEach { tag ->
                        Box(
                            Modifier
                                .clip(Capsule())
                                .background(palette.accentSoft)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(tag, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideStepPage(
    stepTag: String,
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    action: String,
    enabled: Boolean,
    reduceMotion: Boolean,
    onContinue: () -> Unit,
    headerExtra: (@Composable () -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val palette = guideCanvasColors(dark)
    Box(Modifier.fillMaxSize().guideAtmosphericBackdrop(dark)) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier
                        .clip(Capsule())
                        .background(palette.cardSurface)
                        .border(1.dp, palette.cardBorder, Capsule())
                        .clickable(role = Role.Button, onClick = onBack)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = palette.ink, modifier = Modifier.size(16.dp))
                    Text("返回", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.ink)
                }
                if (headerExtra != null) {
                    headerExtra()
                } else {
                    Box(
                        Modifier
                            .clip(Capsule())
                            .background(palette.accentSoft)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(stepTag, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.accent)
                    }
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Text(title, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                    Text(
                        subtitle,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = palette.muted,
                        modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
                    )
                }
                body()
            }

            GuideActionPill(
                label = action,
                dark = dark,
                reduceMotion = reduceMotion,
                onClick = onContinue,
                primary = true,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 16.dp),
                trailing = {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = if (enabled) Color.White else palette.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }
    }
}

@Composable
private fun GuideFactCard(
    number: String,
    title: String,
    detail: String,
    dark: Boolean,
    badgeText: String? = null,
    badgePositive: Boolean? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = guideCanvasColors(dark)
    val badgeBg = when (badgePositive) {
        true -> palette.positiveBg
        false -> palette.warnBg
        null -> palette.accentSoft
    }
    val badgeFg = when (badgePositive) {
        true -> palette.positiveFg
        false -> palette.warnFg
        null -> palette.muted
    }
    GuideFrostedCard(
        dark = dark,
        corner = 20.dp,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                Modifier
                    .padding(top = 1.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Text(number, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                    if (badgeText != null) {
                        Box(
                            Modifier
                                .clip(Capsule())
                                .background(badgeBg)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(badgeText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = badgeFg)
                        }
                    }
                }
                Text(detail, fontSize = 13.5.sp, lineHeight = 20.sp, color = palette.muted)
                if (actionText != null && onAction != null) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        Modifier
                            .clip(Capsule())
                            .background(palette.accentSoft)
                            .border(BorderStroke(1.dp, palette.accent.copy(alpha = 0.28f)), Capsule())
                            .clickable(role = Role.Button, onClick = onAction)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(actionText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                    }
                }
            }
        }
    }
}
