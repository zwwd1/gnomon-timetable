package cn.scvtc.campus.guide

import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun GuideNotice(alreadyRead: Boolean, onBack: () -> Unit, onContinue: () -> Unit) {
    var checked by rememberSaveable { mutableStateOf(alreadyRead) }
    var details by rememberSaveable { mutableStateOf(false) }
    GuideStepPage("开始前，说清楚", "使用说明与非官方声明",
        onBack, "继续", checked, onContinue) {
        GuideFact("01", "非官方项目声明", "项目由社区维护，不代表学校。课程、成绩和作息以学校教务系统及学校通知为准。")
        GuideFact("02", "学校认证由本人完成", "输入学号和学校密码，按学校要求完成额外验证。登录成功后还需要等待课程同步保存。不要把密码、验证码或 Cookie 发给维护者。")
        GuideFact("03", "演示不操作真实数据", "这些是原生绘制的示例，不会替你登录、改课或导出。通知可按需授权；未授权也能查看课表。")
        TextButton(onClick={ details=!details }) { Text(if(details) "收起隐私与开源说明" else "隐私与开源说明 ⌄") }
        if(details) Text(guidePrivacySummary, fontSize=13.sp, lineHeight=23.sp, color=MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = { checked = it })
            .padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked, onCheckedChange = null)
            Text("我已了解使用说明与非官方声明", Modifier.padding(start = 10.dp), fontSize = 15.sp)
        }
    }
}

private data class Readiness(val network: Boolean, val notifications: Boolean)

@Composable
internal fun GuideReadiness(onBack: () -> Unit, onContinue: () -> Unit) {
    val context = LocalContext.current
    val life = LocalLifecycleOwner.current.lifecycle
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
            Readiness(capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
                NotificationManagerCompat.from(context).areNotificationsEnabled())
        }
    }
    fun settings(intent: Intent, fallback: Intent) {
        try { context.startActivity(intent) }
        catch (_: android.content.ActivityNotFoundException) { context.startActivity(fallback) }
    }
    GuideStepPage("准备好了，就开始", "这些是当前手机的真实状态；也可以稍后设置",
        onBack, "看操作步骤", true, onContinue) {
        GuideFact("01", "网络连接",
            when (status?.network) {
                true -> "系统已验证网络连接。学校服务器是否可用，要在登录时确认。"
                false -> "系统尚未验证网络。可以先看演示和本机课表，联网后再同步。"
                null -> "正在读取系统网络状态…"
            })
        if (status?.network == false) TextButton(onClick = {
            settings(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY), Intent(Settings.ACTION_WIRELESS_SETTINGS))
        }) { Text("打开网络设置 ↗") }
        GuideFact("02", "上课通知",
            when (status?.notifications) {
                true -> "系统通知已允许。导入后，再检查课表里的提醒开关和提前时间。"
                false -> "系统通知尚未开启，不影响查看课表。需要上课提醒时再开启。"
                null -> "正在读取通知权限…"
            })
        if (status?.notifications == false) TextButton(onClick = {
            settings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName)))
        }) { Text("去开启通知 ↗") }
        TextButton(onClick = { refresh++ }) { Text("重新检查") }
        Text("学校登录与验证码将在真实教务页面完成，不在这里模拟验证通过。",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 22.sp,
            modifier = Modifier.padding(top = 18.dp))
    }
}

@Composable
internal fun GuideCompletion(warm: Boolean, reduceMotion: Boolean, onBack: () -> Unit, onFinish: () -> Unit) {
    val arrival = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) arrival.snapTo(1f) else arrival.animateTo(1f, tween(600))
    }
    GuideStepPage("开始你的校园日常", "步骤随时可以从「使用指南」重新查看",
        onBack, "开始使用", true, onFinish) {
        Column(Modifier.fillMaxWidth().padding(vertical = 35.dp).graphicsLayer {
            alpha = arrival.value
            translationY = if (reduceMotion) 0f else (1f - arrival.value) * 40.dp.toPx()
        }, horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(com.xiaomanjun.sleepdownschedule.R.drawable.brand_app_icon), contentDescription = null, modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(28.dp))
            Text("先导入，再核对，最后开启提醒", fontWeight = FontWeight.Medium, fontSize = 18.sp)
            Spacer(Modifier.height(14.dp))
            Text("还没登录也没关系，回到应用后继续。", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
    }
}

@Composable
private fun GuideStepPage(title: String, subtitle: String, onBack: () -> Unit,
    action: String, enabled: Boolean, onContinue: () -> Unit,
    body: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp)) {
            TextButton(onClick = onBack, modifier = Modifier.padding(top = 8.dp)) { Text("‹ 返回") }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 22.dp, bottom = 24.dp)) {
                Text(title, fontSize = 29.sp, lineHeight = 39.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, fontSize = 13.sp, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp, bottom = 28.dp))
                body()
            }
            Button(onClick = onContinue, enabled = enabled,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp).heightIn(min = 54.dp)) { Text(action) }
        }
    }
}

@Composable
private fun GuideFact(number: String, title: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Text(number, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(32.dp).padding(top = 4.dp))
        Column {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(detail, fontSize = 14.sp, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 7.dp))
        }
    }
}
