package cn.scvtc.campus.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** One illustration and three real steps per page. No simulated sign-in or nested demo cards. */
@Composable
fun SchoolGuideDeck(appName: String, settingsLabel: String, modifier: Modifier = Modifier,
    initialPage: Int = 0, reduceMotion: Boolean = false, onPageChanged: (Int) -> Unit,
    onClose: () -> Unit, onFinish: () -> Unit, onConnect: () -> Unit, onBackToWelcome: () -> Unit) {
    val warm = appName.startsWith("Gnomon")
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val paper = if (dark) Color(0xFF151515) else Color.White
    val ink = if (dark) Color(0xFFF1F1EF) else Color(0xFF242424)
    val muted = if (dark) Color(0xFFB8B8B4) else Color(0xFF686864)
    val pager = rememberPagerState(initialPage.coerceIn(0, 5)) { 6 }
    val scope = rememberCoroutineScope()
    val callback by rememberUpdatedState(onPageChanged)
    LaunchedEffect(pager.settledPage) { callback(pager.settledPage) }
    val admission = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val copy = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val actions = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) { admission.snapTo(1f); copy.snapTo(1f); actions.snapTo(1f) }
        else {
            launch { admission.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
            launch { delay(150); copy.animateTo(1f, tween(650)) }
            launch { delay(550); actions.animateTo(1f, tween(350)) }
        }
    }
    fun navigate(target: Int) { if (!pager.isScrollInProgress) scope.launch {
        if (reduceMotion) pager.scrollToPage(target) else pager.animateScrollToPage(target)
    } }
    val page = pager.currentPage
    BackHandler { if (page > 0) navigate(page - 1) else onBackToWelcome() }
    BoxWithConstraints(modifier.background(paper).safeDrawingPadding()) {
        val artHeight = if (maxHeight < 660.dp) 158.dp else 220.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(appName, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose, colors = ButtonDefaults.textButtonColors(contentColor = muted)) { Text("稍后再看") }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 0) { index ->
                val lesson = paperLesson(index, settingsLabel, warm)
                var expanded by rememberSaveable(index) { mutableStateOf(false) }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 12.dp)) {
                    PaperGuideArt(index, warm, dark, Modifier.fillMaxWidth().height(artHeight).graphicsLayer {
                        val distance = ((pager.currentPage - index) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                        translationX = if (reduceMotion) 0f else distance * size.width * .15f
                        translationY = if (reduceMotion) 0f else (1f - admission.value) * 24.dp.toPx()
                        alpha = admission.value * (1f - abs(distance) * .25f)
                        scaleX = .9f + .1f * admission.value; scaleY = scaleX
                    })
                    Column(Modifier.fillMaxWidth().graphicsLayer {
                        alpha = copy.value
                        translationY = if (reduceMotion) 0f else (1f - copy.value) * 28.dp.toPx()
                    }) {
                        Spacer(Modifier.height(18.dp))
                        Text(lesson.title, color = ink, fontSize = 27.sp, lineHeight = 37.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(18.dp))
                        lesson.steps.forEachIndexed { number, step ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.Top) {
                                Text("${number + 1}.", color = muted, fontSize = 14.sp, lineHeight = 23.sp, modifier = Modifier.width(25.dp))
                                Text(step, color = ink, fontSize = 14.sp, lineHeight = 23.sp, modifier = Modifier.weight(1f))
                            }
                        }
                        TextButton(onClick = { expanded = !expanded }, colors = ButtonDefaults.textButtonColors(contentColor = muted),
                            contentPadding = PaddingValues(vertical = 4.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(if (expanded) "收起详细说明 −" else "还有不清楚的？看详细说明 +", fontSize = 12.sp)
                        }
                        AnimatedVisibility(expanded,
                            enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
                            exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically()) {
                            Text(lesson.detail, color = muted, fontSize = 13.sp, lineHeight = 22.sp,
                                modifier = Modifier.padding(bottom = 16.dp))
                        }
                        if (index == 0 || index == 5) TextButton(onClick = onConnect,
                            colors = ButtonDefaults.textButtonColors(contentColor = ink), contentPadding = PaddingValues(vertical = 4.dp)) {
                            Text("现在去连接学校教务 ↗", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp).graphicsLayer { alpha = actions.value },
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${page + 1} / 6", color = muted, fontSize = 12.sp)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(6) { dot -> Box(Modifier.size(if (dot == page) 6.dp else 4.dp)
                            .background(if (dot == page) ink else muted.copy(alpha = .25f), CircleShape)) }
                    }
                }
                TextButton(onClick = { if (page == 0) onBackToWelcome() else navigate(page - 1) },
                    colors = ButtonDefaults.textButtonColors(contentColor = muted)) { Text(if (page == 0) "欢迎页" else "上一步", fontSize = 12.sp) }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PaperGuideArrow(warm, dark, reduceMotion,
                        if (page == 5) "完成指南，开始使用" else "下一步，第 ${page + 2} 页",
                        enabled = actions.value > .95f && !pager.isScrollInProgress,
                        onClick = { if (page == 5) onFinish() else navigate(page + 1) })
                    Text(if (page == 5) "开始使用" else "下一步", color = muted, fontSize = 10.sp,
                        modifier = Modifier.padding(top = 5.dp))
                }
            }
        }
    }
}

private data class PaperLesson(val title: String, val steps: List<String>, val detail: String)

private fun paperLesson(page: Int, settings: String, warm: Boolean): PaperLesson {
    val sync = if (warm) "自动刷新课表" else "教务同步与本机备份"
    val schedule = if (warm) "当前课表详细设置" else "当前课表详情设置"
    return when (page) {
        0 -> PaperLesson("先导入你的课表", listOf("点本页下方“现在去连接学校教务”。", "输入学号和学校密码，点“登录并自动同步”。", "完成验证码或安全确认，等课程保存后返回课表。"),
            "也可以点下方“现在去连接学校教务”，直接打开真实登录入口。登录成功和课程保存是两个步骤，请等同步完成。暂时不想登录，可以先手动添加课程或使用导入入口。")
        1 -> PaperLesson("找到下一节课", listOf("打开课表，先确认学期和当前教学周。", "点一门课，查看老师、教室和上课时间。", "需要修改时长按课程，再编辑并保存。"),
            "左右切换教学周，按需要选择日视图或周视图。本周没有课时，先核对学期和周次，再查看同步是否成功；不要急着重新导入。成绩未出时，可切换往期学期查看。")
        2 -> PaperLesson("校准上课时间", listOf("在「$settings」打开「$schedule」。", "核对第一周周一，再检查每一节的起止时间。", "时间无误后开启上课提醒，并允许通知。"),
            "普通教学默认：上午 08:30–09:15、09:25–10:10、10:30–11:15、11:25–12:10；下午 14:00–14:45、14:55–15:40、15:50–16:35、16:45–17:30；晚上 19:20–20:05、20:15–21:00。已有自定义时间保留。实训为上午 08:30–11:40、下午 14:00–17:10，课间十分钟，分节以学校安排为准。")
        3 -> PaperLesson("刷新课程和成绩", listOf("进入「$sync」，查看最近保存时间。", "需要新数据时点同步；失败项按提示单独重试。", "断网时先看已保存课表，联网后再刷新。"),
            "修改学校密码、会话过期或遇到学校安全确认时，需要重新登录。后台同步可能被系统延后，急需最新结果时请手动刷新。同步失败不会自动清空已经保存的数据。")
        4 -> PaperLesson(if (warm) "换手机前先备份" else "换手机前先导出", listOf(
            if (warm) "在「个人中心 → 课表备份与恢复」创建完整备份。" else "在「设置 → CSV / ICS / HTML」导出当前课表。",
            "把导出的文件保存好，再到新手机导入并核对预览。", "检查课程、作息和提醒，最后重新登录学校账号。"),
            if (warm) "完整备份与普通课表导出的内容不同；迁移时选择需要的方式，并在恢复前核对预览。普通导出不包含学校密码。两款应用的数据不会自动共享。"
            else "CSV / ICS / HTML 是课程导出，不是完整设置备份。本机历史保护不能替代可迁移文件，云服务目前暂停。换手机后重新核对学期日期、节次作息和提醒；普通导出不包含学校密码。")
        else -> PaperLesson("按你的习惯来", listOf("在「$settings」调整外观、字体和动效。", "用「检查更新」查看版本，原签名安装包可直接覆盖。", "以后想再看步骤，从「使用指南」重新打开。"),
            "感觉动画太多时可以开启减少动效。反馈问题时请写清版本、机型、从哪个入口点了什么，并隐藏学号、密码和个人成绩。点击右下角箭头会完成指南，回到应用。")
    }
}
