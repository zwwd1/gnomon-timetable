package cn.scvtc.campus.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A finite demonstration and three concise interactive steps per page. */
@Composable
fun SchoolGuideDeck(
    appName: String,
    settingsLabel: String,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
    reduceMotion: Boolean = false,
    onPageChanged: (Int) -> Unit,
    onClose: () -> Unit,
    onFinish: () -> Unit,
    onConnect: () -> Unit,
    onBackToWelcome: () -> Unit
) {
    val warm = appName.startsWith("Gnomon")
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val palette = guideCanvasColors(dark)
    val pager = rememberPagerState(initialPage.coerceIn(0, 5)) { 6 }
    val scope = rememberCoroutineScope()
    val callback by rememberUpdatedState(onPageChanged)
    LaunchedEffect(pager.settledPage) { callback(pager.settledPage) }
    val copy = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val actions = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) { copy.snapTo(1f); actions.snapTo(1f) }
        else {
            launch { delay(45); copy.animateTo(1f, tween(310, easing = FastOutSlowInEasing)) }
            launch { delay(100); actions.animateTo(1f, tween(250)) }
        }
    }
    fun navigate(target: Int) {
        if (!pager.isScrollInProgress) scope.launch {
            if (reduceMotion) pager.scrollToPage(target) else pager.animateScrollToPage(target)
        }
    }
    val page = pager.currentPage
    BackHandler { if (page > 0) navigate(page - 1) else onBackToWelcome() }
    Box(modifier.guideAtmosphericBackdrop(dark).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentSoft)
                            .border(1.dp, palette.cardBorder, RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painterResource(com.xiaomanjun.sleepdownschedule.R.drawable.brand_app_icon),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Text(appName, color = palette.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Box(
                        Modifier
                            .clip(Capsule())
                            .background(palette.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "${page + 1} / 6",
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Box(
                    Modifier
                        .clip(Capsule())
                        .background(palette.cardSurface)
                        .border(1.dp, palette.cardBorder, Capsule())
                        .clickable(role = Role.Button, onClick = onClose)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("跳过", color = palette.muted, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                }
            }

            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                beyondViewportPageCount = 0
            ) { index ->
                val lesson = paperLesson(index, settingsLabel, warm)
                var expanded by rememberSaveable(index) { mutableStateOf(false) }
                var activeStep by remember(index) { mutableIntStateOf(0) }
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 4.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GuideFrostedCard(
                        dark = dark,
                        corner = 26.dp,
                        contentPadding = PaddingValues(10.dp)
                    ) {
                        GuideScenePlayer(
                            page = index,
                            warm = warm,
                            dark = dark,
                            active = pager.settledPage == index && !pager.isScrollInProgress,
                            reduceMotion = reduceMotion,
                            onStep = { activeStep = it }
                        )
                    }

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = copy.value
                                translationY = if (reduceMotion) 0f else (1f - copy.value) * 20.dp.toPx()
                            },
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            lesson.title,
                            color = palette.ink,
                            fontSize = 23.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        lesson.steps.forEachIndexed { number, step ->
                            val isActive = number == activeStep
                            val rowBg by animateColorAsState(
                                if (isActive) palette.cardHighlight else palette.cardSurface.copy(alpha = if (dark) 0.52f else 0.56f),
                                if (reduceMotion) snap() else tween(220),
                                label = "step-row-bg"
                            )
                            val rowBorder by animateColorAsState(
                                if (isActive) palette.accentBorder else palette.cardBorder.copy(alpha = if (dark) 0.08f else 0.72f),
                                if (reduceMotion) snap() else tween(220),
                                label = "step-row-border"
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(rowBg)
                                    .border(if (isActive) 1.2.dp else 1.dp, rowBorder, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 13.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(11.dp)
                            ) {
                                Box(
                                    Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isActive) palette.accent else palette.accentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${number + 1}",
                                        color = if (isActive) Color.White else palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    step,
                                    color = if (isActive) palette.ink else palette.muted,
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        GuideFrostedCard(
                            dark = dark,
                            corner = 16.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { expanded = !expanded },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    if (expanded) "收起详细说明" else "查看补充说明",
                                    color = palette.muted,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Icon(
                                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = palette.muted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(
                                expanded,
                                enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
                                exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically()
                            ) {
                                Text(
                                    lesson.detail,
                                    color = palette.muted,
                                    fontSize = 12.5.sp,
                                    lineHeight = 19.sp,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (page == 0 || page == 5) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp)
                        .clip(Capsule())
                        .background(palette.accentSoft)
                        .border(BorderStroke(1.dp, palette.accent.copy(alpha = 0.25f)), Capsule())
                        .clickable(role = Role.Button, onClick = onConnect)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "现在去连接学校教务",
                        color = palette.accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 14.dp)
                    .graphicsLayer { alpha = actions.value },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(6) { dot ->
                        val width by animateDpAsState(
                            targetValue = if (dot == page) 20.dp else 6.dp,
                            animationSpec = if (reduceMotion) snap() else spring(dampingRatio = .76f, stiffness = 500f),
                            label = "guide-page-dot"
                        )
                        Box(
                            Modifier
                                .height(6.dp)
                                .width(width)
                                .clip(Capsule())
                                .background(if (dot == page) palette.accent else palette.muted.copy(alpha = .28f))
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GuideActionPill(
                        label = if (page == 0) "环境检查" else "上一步",
                        dark = dark,
                        reduceMotion = reduceMotion,
                        primary = false,
                        padding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
                        onClick = { if (page == 0) onBackToWelcome() else navigate(page - 1) }
                    )
                    GuideActionPill(
                        label = if (page == 5) "完成" else "下一步",
                        dark = dark,
                        reduceMotion = reduceMotion,
                        primary = true,
                        enabled = actions.value > .85f && !pager.isScrollInProgress,
                        padding = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
                        onClick = { if (page == 5) onFinish() else navigate(page + 1) },
                        trailing = {
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }
    }
}

private data class PaperLesson(val title: String, val steps: List<String>, val detail: String)

private fun paperLesson(page: Int, settings: String, warm: Boolean): PaperLesson {
    val schedule = if(warm) "当前课表详细设置" else "当前课表详情设置"
    return when(page) {
        0 -> PaperLesson("先导入你的课表",listOf(
            "点下方“现在去连接学校教务”，输入学号和学校密码。",
            "遇到验证码或安全确认时，按学校页面的提示完成。",
            "等待课程同步保存，返回后可离线查看已保存课表。"),
            "登录成功和课程保存是两个步骤。学校额外验证只在需要时出现；请本人完成。演示不执行登录，不代表学校已验证你的账号。也可以先手动添加或使用已有导入入口。")
        1 -> PaperLesson("看课、长按与换周",listOf(
            "点一门课，查看上课时间、教师和教室。",
            if(warm) "长按课程，使用编辑、复制等快捷操作。" else "长按教务课程，可开启提醒或复制教室。",
            if(warm) "点顶部“更多”切换日 / 周视图；“跳转周数”用于换周。" else "点顶部“日 / 周”切换；日视图需要先设置开学日期。"),
            if(warm) "Gnomon 详情从原课程卡展开；长按显示编辑与复制等操作。“今天没有课程”时先核对日期和教学周，不代表课表丢失。编辑后核对节次与周次再保存。"
            else "Lumen 的教务课程与自定义课程操作不同：长按教务课程不是编辑页。周视图可看已保存课表；日视图按开学日期计算周次，未设置时会提示。自定义课程从对应入口修改。")
        2 -> PaperLesson("校准作息与提醒",listOf(
            "在「"+settings+" → "+schedule+"」设置第一周周一。",
            "逐节核对开始和结束时间，修改后保存。",
            "按需开启上课提醒，并在系统设置允许通知。"),
            "普通教学默认上午 08:30、09:25、10:30、11:25；下午 14:00、14:55、15:50、16:45；晚课 19:20、20:15。已有自定义作息保留。实训时间为 08:30–11:40、14:00–17:10，具体分节以学校安排为准。演示只操作示例。")
        3 -> PaperLesson("刷新课表、成绩与学分",listOf(
            "在教务同步入口手动刷新，查看最近保存时间。",
            "进入成绩与学分，按学期查询；毕业要求以官方信息为准。",
            "学校会话过期时重新连接，再重试失败的数据项。"),
            "断网时可先查看最后成功保存的课表。网络失败、密码变更或学校验证可能影响刷新；失败不会自动清空已有课表。系统可能延后后台任务，急需最新信息时请手动刷新。")
        4 -> PaperLesson(if(warm)"换手机前先备份" else "选对课表导出方式",listOf(
            if(warm)"在「个人中心 → 课表备份与恢复」创建完整备份。" else "CSV 适合表格整理，导出后注意保管课程信息。",
            if(warm)"普通课表导出与完整备份内容不同，按用途选择。" else "ICS 用于日历，HTML 便于直接阅读课表。",
            if(warm)"恢复前核对预览；换手机后重新登录学校账号。" else "导入新手机后核对课程、作息和提醒，再重新登录。"),
            if(warm)"完整备份、普通导出和导入口令有各自用途。保存文件后再迁移，恢复前核对预览；两款应用不会自动共享数据。"
            else "CSV / ICS / HTML 是课程导出，不是完整设置备份。本机历史保护不能替代迁移文件；云服务暂停。导出可能含课程和地点，请当作个人文件保管。")
        else -> PaperLesson("把更多功能用起来",listOf(
            "在外观设置调整圆角、透明度、按压与高光；按需减少动效。",
            "把课表或下一节课小组件添加到桌面，按桌面需要调整大小。",
            "校园服务与 AI 按需使用；AI 先配置服务，再选择要发送的内容。"),
            "演示卡片下的三个圆点是不同用途，可左右切换，也会自动接续。以后从「使用指南」重看步骤；在「检查更新」查看新版本。账号、密码、验证码、Cookie 不用于公开反馈，也不发送给 AI。")
    }
}
