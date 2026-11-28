package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.app.ui.*
import com.xiaomanjun.sleepdownschedule.*

import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownSecondaryPageList

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import java.math.BigDecimal

private data class PrivacyPolicySection(val title: String, val body: String)

private val SleepDownPrivacyPolicySections = listOf(
    PrivacyPolicySection("设备隐私", "隐藏后台卡片开启时，系统不会截取最近任务预览。开启隐私防截屏后，应用窗口阻止系统截图和录屏。此防护默认关闭，可在主题与交互偏好中调整。"),
    PrivacyPolicySection("匿名在线统计", "应用可读取公开在线总数。匿名上报默认关闭，开启后只在前台发送随机会话编号、应用版本和平台。活跃天数与赞赏徽章匹配保存在本机。"),
    PrivacyPolicySection("一、本机与学校", "Gnomon 课程表由 zwwd1 维护，是基于 SleepDown 的非官方适配项目。登录仅访问学校 CAS 和教务系统；课表数据由已验证身份的官方 JSON 接口读取。"),
    PrivacyPolicySection("二、凭据加密", "账号密码、认证备份由 Android Keystore 管理的 AES-GCM 密钥在本机加密，身份核验成功后才正式保存。私钥不能随课表导出。WebView 保留学校 Cookie，App 每次以真实学生接口确认会话有效。"),
    PrivacyPolicySection("三、课表与系统备份", "课表存储于应用私有 Room 数据库，受 Android 沙箱和设备文件加密保护；并非 SQLCipher 全库加密。系统云备份和设备迁移备份已关闭。用户主动导出的课表含课程与地点，请自行保管。"),
    PrivacyPolicySection("四、公共配置与可选联网", "应用会联网读取公开的功能配置、公告与版本信息。请求不包含教务账号或课表。学校导入、AI、天气和第三方适配器按功能连接相关服务，AI 上下文可能包含你选定的课程。"),
    PrivacyPolicySection("五、退出与故障", "退出教务连接会取消自动同步，移除本机保存的密码与 WebView 登录状态，保留离线课表。网络故障、过期会话或解析失败不会清空课表。学校要求补充验证时仍需本人操作。"),
    PrivacyPolicySection("六、权限与反馈", "通知、闹钟和后台任务用于课程提醒与同步；文件和照片由系统选择器授权。反馈请使用 github.com/zwwd1/gnomon-timetable/issues，只提交脱敏信息，不发送账号密码、Cookie 或原始抓包。")
)

@Composable
fun PrivacyPolicySettingsScreen(state: AppState, backdrop: Backdrop?) {
    SleepDownSecondaryPageList(
        contentTopPadding = detailContentTopPadding(),
        contentBottomPadding = DockScrollPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "privacy-meta") {
            SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    "Gnomon 课程表隐私政策",
                    "版本 1.0\n更新日期：2026 年 10 月 8 日\n生效日期：2026 年 10 月 8 日\n\n请在使用前完整阅读。各项联网能力均不影响本机课表的基本查看与编辑。"
                )
            }
        }
        SleepDownPrivacyPolicySections.forEachIndexed { index, section ->
            item(key = "privacy-section-$index") {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SettingsInfoRow(section.title, section.body)
                }
            }
        }
    }
}

private fun RemoteDonationEntry.formattedAmount(): String {
    val number = BigDecimal.valueOf(amountCents, 2).toPlainString()
    return when (currency) {
        "CNY" -> "¥$number"
		"USD" -> "\$$number"
        "EUR" -> "€$number"
        else -> "$currency $number"
    }
}

@Composable
fun DonationThanksPanel(
	state: AppState,
	backdrop: Backdrop?,
	section: RemoteDonationSection
) {
	SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
		SettingsInfoRow(
			section.title.ifBlank { "捐赠致谢" },
			section.message.ifBlank { "感谢每一份支持。" }
		)
        val podium = section.podium()
        Text("累计赞助", Modifier.padding(horizontal = 20.dp, vertical = 5.dp),
            fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            listOf(1, 0, 2).forEach { index ->
                val donor = podium.getOrNull(index)
                val medal = listOf(Color(0xFFBC8A36), Color(0xFF8494A7), Color(0xFFAD704E))[index]
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(if (index == 0) 43.dp else 36.dp)
                            .background(medal.copy(alpha = .15f), CircleShape).border(1.dp, medal.copy(alpha = .65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("#${index + 1}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    }
                    Column(
                        Modifier.fillMaxWidth().padding(top = 7.dp)
                            .height(listOf(100.dp, 81.dp, 69.dp)[index])
                            .background(Brush.verticalGradient(listOf(medal.copy(alpha = .29f), medal.copy(alpha = .08f))),
                                RoundedCornerShape(topStart = 15.dp, topEnd = 15.dp)).padding(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(donor?.supporter ?: "—", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        Text(donor?.let { "¥" + BigDecimal.valueOf(it.amountCents, 2).toPlainString() } ?: "—",
                            maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
		SettingsDivider()
		Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
			Text("最近支持", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
			Text("捐赠金额", modifier = Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
        val recent = if (section.published) section.entries.filter(RemoteDonationEntry::enabled).sortedByDescending { it.id }.take(20)
            else emptyList()
		recent.forEach { item ->
			SettingsDivider()
			Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 15.dp)) {
				Text(item.supporterId, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
				Text(item.formattedAmount(), modifier = Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
			}
		}
		if (recent.isEmpty()) {
			SettingsDivider()
			Text("暂无公开记录", modifier = Modifier.fillMaxWidth().padding(20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
    }
}
