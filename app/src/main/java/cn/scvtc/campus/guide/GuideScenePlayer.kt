package cn.scvtc.campus.guide

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

@Immutable
internal data class GuideSceneLook(val corner: Float = 3f, val opacity: Float = .9f,
    val highlight: Float = .35f, val pressAmplitude: Float = .03f,
    val start: String = "08:30", val end: String = "09:15")

internal data class GuideCoursePose(val rect: Rect, val sourceAlpha: Float,
    val contentAlpha: Float, val corner: Float)

internal fun sceneCaption(page: Int, variant: Int, warm: Boolean): String = when (page) {
    0 -> listOf("学校账号登录", "遇到学校验证时", "保存后离线查看")
    1 -> listOf("点按查看详情", if (warm) "长按编辑与复制" else "长按提醒与复制教室", "换周与切换视图")
    2 -> listOf("设置第一周周一", "调整每节起止时间", "提醒与系统通知")
    3 -> listOf("手动刷新课表", "成绩与学分", "会话过期重新连接")
    4 -> if (warm) listOf("创建完整备份", "导出课表文件", "恢复前核对预览")
        else listOf("CSV 表格", "ICS 日历", "HTML 可读课表")
    else -> listOf("外观、按压与高光", "桌面课表小组件", "校园服务与 AI")
}[variant.coerceIn(0, 2)]

private fun sceneDuration(page: Int, variant: Int) = if (page == 1 && variant == 1) 4100 else 6800

/** Each feature owns three separate scenes. Only its settled, visible scene has a frame clock. */
@Composable
internal fun GuideScenePlayer(page: Int, warm: Boolean, dark: Boolean, active: Boolean,
    reduceMotion: Boolean, modifier: Modifier = Modifier, look: GuideSceneLook? = null,
    onStep: (Int) -> Unit) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val callback by rememberUpdatedState(onStep)
    val currentLook = look ?: currentGuideSceneLook()
    LaunchedEffect(pager.settledPage) { callback(pager.settledPage) }
    Column(modifier.fillMaxWidth()) {
        HorizontalPager(pager, Modifier.fillMaxWidth().height(300.dp), beyondViewportPageCount = 0) { variant ->
            SceneActor(page, variant, warm, dark,
                active && !pager.isScrollInProgress && pager.settledPage == variant,
                reduceMotion, currentLook) {
                scope.launch {
                    if (!active || pager.isScrollInProgress || pager.settledPage != variant) return@launch
                    if (variant == 2) pager.scrollToPage(0) else pager.animateScrollToPage(variant + 1)
                }
            }
        }
        Text(sceneCaption(page, pager.settledPage, warm), fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 5.dp))
        Row(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { index ->
                Box(Modifier.size(30.dp).clickable(role = Role.Tab, onClick = {
                    scope.launch { if (reduceMotion) pager.scrollToPage(index) else pager.animateScrollToPage(index) }
                }).semantics { contentDescription = sceneCaption(page, index, warm) },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.onSurface.copy(
                        alpha = if (pager.settledPage == index) .75f else .18f), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun SceneActor(page: Int, variant: Int, warm: Boolean, dark: Boolean, active: Boolean,
    reduced: Boolean, look: GuideSceneLook, onDone: () -> Unit) {
    val clock = remember(page, variant) { Animatable(if (reduced) 1700f else 0f) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
    } }
    val life = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(life) { mutableStateOf(life.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(life) {
        val observer = LifecycleEventObserver { _, _ -> resumed = life.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        life.addObserver(observer); onDispose { life.removeObserver(observer) }
    }
    val focused = LocalWindowInfo.current.isWindowFocused
    val latestLook by rememberUpdatedState(look)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(active, resumed, focused, reduced) {
        if (reduced) clock.snapTo(1700f)
        else if (active && resumed && focused) {
            clock.snapTo(0f)
            val duration = sceneDuration(page, variant)
            clock.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
            delay(250)
            done()
        }
    }
    Canvas(Modifier.fillMaxSize().clipToBounds().semantics {
        contentDescription = "操作示意：${sceneCaption(page, variant, warm)}。示例不操作真实账号或课表。"
    }) { ScenePainter(this, paint, warm, dark, latestLook).draw(page, variant, clock.value, reduced) }
}

private fun ease(a: Float, b: Float, p: Float): Float {
    val q = ((p-a)/(b-a)).coerceIn(0f, 1f); return q*q*(3f-2f*q)
}

internal fun demoSpring(ms: Float, damping: Float, stiffness: Float): Float {
    if (ms <= 0) return 0f
    val w = sqrt(stiffness); val t = ms / 1000f
    if (damping >= .999f) return 1f - (1f+w*t)*exp(-w*t)
    val d = sqrt(1f-damping*damping)
    return 1f-exp(-damping*w*t)*(cos(w*d*t)+damping/d*sin(w*d*t))
}

private class ScenePainter(private val s: DrawScope, private val paint: Paint,
    private val g: Boolean, dark: Boolean, private val look: GuideSceneLook) {
    private val phone = Color(if (dark) 0xFF25282E else 0xFFF7F8FA)
    private val stroke = Color(if (dark) 0xFF6B7481 else 0xFFABB4C0)
    private val tile = Color(if (dark) 0xFF383E48 else 0xFFE4E8EF)
    private val panel = Color(if (dark) 0xFF353C47 else 0xFFF9FAFC)
    private val ink = Color(if (dark) 0xFFDDE3EB else 0xFF48556A)
    private val muted = Color(if (dark) 0xFF99A6B8 else 0xFF8995A6)
    private val blue = Color(0xFF3281FF)
    private var fingerX = 52f; private var fingerY = 139f
    private var arrival = 350f; private var travel = 370f; private var lift = 820f
    private var pressure = 0f

    private fun box(x: Float, y: Float, w: Float, h: Float, r: Float = 5f, c: Color = tile, a: Float = 1f) = with(s) {
        drawRoundRect(c.copy(alpha = c.alpha*a.coerceIn(0f,1f)), Offset(x,y), Size(w,h), CornerRadius(r))
    }
    private fun edge(x: Float, y: Float, w: Float, h: Float, r: Float = 5f, a: Float = .6f) = with(s) {
        drawRoundRect(stroke.copy(alpha = a.coerceIn(0f,1f)), Offset(x,y), Size(w,h), CornerRadius(r), style = Stroke(.65f))
    }
    private fun text(value: String, x: Float, y: Float, size: Float = 4.5f, c: Color = ink, a: Float = 1f) {
        paint.color = c.copy(alpha = c.alpha*a.coerceIn(0f,1f)).toArgb(); paint.textSize = size
        s.drawContext.canvas.nativeCanvas.drawText(value, x, y, paint)
    }
    private fun line(x: Float, y: Float, endX: Float, endY: Float, a: Float = .25f) = with(s) {
        drawLine(stroke.copy(alpha = a), Offset(x,y), Offset(endX,endY), .35f)
    }
    private fun press(t: Float, a: Float, b: Float, c: Float, d: Float) = ease(a,b,t)*(1-ease(c,d,t))
    private fun shine(x: Float,y: Float,w: Float,h: Float,r: Float,p: Float) = with(s) {
        if (p <= .001f) return@with
        val amount = p.coerceIn(0f,1f)
        val brush = Brush.radialGradient(listOf(Color.White.copy(alpha = .5f),Color.Transparent),
            center = Offset(fingerX.coerceIn(x,x+w),fingerY.coerceIn(y,y+h)), radius = max(w,h)*1.2f)
        drawRoundRect(brush, Offset(x,y), Size(w,h), CornerRadius(r), alpha = amount*look.highlight.coerceIn(0f,.8f))
        drawRoundRect(Color.White.copy(alpha = .65f*amount), Offset(x,y), Size(w,h), CornerRadius(r), style = Stroke(.8f))
    }
    private fun finger(x: Float,y: Float,from: Float=350f,ms: Float=370f,up: Float=820f) {
        fingerX=x;fingerY=y;arrival=from;travel=ms;lift=up
    }

    fun draw(page: Int, variant: Int, time: Float, reduced: Boolean) = with(s) {
        val t = if (page == 1 && variant == 1) time + 3000 else time
        val duration = sceneDuration(page,variant).toFloat()
        val focus = if (reduced) 1f else ease(0f,560f,time)*(1-ease(duration-950,duration-350,time))
        val menuFocus = if (page == 1 && variant == 1 && g) 1f else 0f
        val targetY = if (page == 1) 146f-30f*menuFocus else if (page == 2) 112f else 125f
        val k = .88f + ((if(page == 2)1.8f else if(page == 1)1.68f else 1.54f)-.88f)*focus
        val scale = min(size.width/128f,size.height/230f)*k
        val origin = Offset(size.width/2-50*scale,size.height/2-(108+(targetY-108)*focus)*scale)
        pressure = press(t,720f,810f,820f,1010f)
        withTransform({ translate(origin.x,origin.y); scale(scale,scale,Offset.Zero) }) {
            box(0f,0f,100f,216f,12f,phone);edge(0f,0f,100f,216f,12f,.55f)
            text(if(page==2)"课表设置" else if(page==5)"外观与工具" else if(page==3)"教务与成绩" else if(page==4)"备份与导出" else if(page==0)"连接学校" else "课程表",9f,14f,5.1f)
            box(37f,208f,26f,1.8f,1f,stroke,.5f)
            when(page) {
                0 -> connection(variant,t)
                1 -> if(variant==2) weekSwitch(t) else course(variant,t)
                2 -> when(variant){0->calendar(t);1->bell(t);else->notification(t)}
                3 -> when(variant){0->sync(t);1->grades(t);else->reconnect(t)}
                4 -> backup(variant,t)
                else -> when(variant){0->appearance(t);1->widget(t);else->services(t)}
            }
        }
        if (!reduced) {
            val a = ease(arrival,arrival+travel,t)
            val shown = ease(arrival,arrival+100,t)*(1-ease(lift,lift+200,t))
            val at = origin + Offset(fingerX+14*(1-a),fingerY-13*(1-a))*scale
            val r = 5.dp.toPx()
            if(shown>.001f){drawCircle(blue.copy(alpha=.16f*shown*pressure.coerceIn(0f,1f)),r*2.4f,at)
                drawCircle(blue.copy(alpha=shown),r*(1-.12f*pressure.coerceIn(0f,1f)),at)}
            val ring=ease(lift,lift+450,t)
            if(ring>0 && ring<1)drawCircle(blue.copy(alpha=.45f*(1-ring)),r*(1.3f+2.3f*ring),
                origin+Offset(fingerX,fingerY)*scale,style=Stroke(1.15.dp.toPx()))
        }
    }

    private fun grid(){text("第 9 周",9f,27f,4.2f,muted)
        listOf("一","二","三","四","五").forEachIndexed{i,v->text(v,24f+i*14,39f,3.7f,muted)}
        repeat(11){line(18f,46f+it*13,92f,46f+it*13,.2f)};repeat(6){line(20f+it*14,44f,20f+it*14,178f,.16f)}
        listOf("1","3","5","7","9").forEachIndexed{i,v->text(v,8f,54f+i*26,3.8f,muted)}
        box(23f,48f,12f,25f,2.5f,tile,.6f);box(65f,87f,12f,25f,2.5f,tile,.6f);box(78f,140f,12f,25f,2.5f,tile,.55f)
    }
    private fun course(variant: Int,t: Float){grid()
        val long=press(t,3320f,3430f,3830f,4010f);val p=pressure+long
        val shrink=1-look.pressAmplitude.coerceIn(0f,.08f)*p.coerceIn(0f,1f)
        with(s){withTransform({translate(52f,139f);scale(shrink,shrink,Offset.Zero);translate(-52f,-139f)}){
            box(44f,126f,16f,26f,look.corner,tile,look.opacity);edge(44f,126f,16f,26f,look.corner)
            text("高等",46f,133f,3.9f);text("数学",46f,138f,3.9f);text("A203",46f,147f,3.2f,muted);shine(44f,126f,16f,26f,look.corner,p)
        }}
        if(variant==0){val opening=t<2480;val raw=if(opening)((t-820)/guideCourseOpenMillis()).coerceIn(0f,1f) else 1-((t-2480)/guideCourseCloseMillis()).coerceIn(0f,1f)
            if(t>=820 && raw>0){box(1f,18f,98f,187f,3f,Color.Black,.15f*raw)
                if(g){val pose=guideCoursePose(raw,!opening);val r=pose.rect;box(r.left,r.top,r.width,r.height,pose.corner,panel);edge(r.left,r.top,r.width,r.height,pose.corner)
                    with(s){clipRect(r.left,r.top,r.right,r.bottom){
                        val a=pose.contentAlpha;val x=r.left;val y=r.top
                        text("第 9 周 · 周三",x+7,y+10,3.8f,muted,a);text("关闭",x+r.width-16,y+10,3.8f,ink,a);text("高等数学",x+7,y+23,7f,ink,a)
                        text("上课时间",x+7,y+36,3.7f,muted,a);text("15:50–17:30",x+7,y+45,5.5f,ink,a);text("上课地点",x+7,y+58,3.7f,muted,a);text("教学楼 A203",x+7,y+67,5.4f,ink,a)
                        text("授课教师 · 示例教师",x+7,y+79,3.7f,muted,a);text("上课周次 · 1–18 周",x+7,y+88,3.7f,muted,a);text("编辑课程",x+r.width-25,y+r.height-7,4f,ink,a)
                    }}
                }else{val open=if(opening)guideSheetProgress(t-820) else raw;val y=216-110*open
                    box(4f,y,92f,106f,8f,panel);edge(4f,y,92f,106f,8f);box(46f,y+3,8f,1.1f,1f,stroke,.6f)
                    text("课程详情",11f,y+12,3.6f,muted);text("×",87f,y+14,7f,muted);text("高等数学",11f,y+23,7f)
                    box(10f,y+30,38f,27f);box(52f,y+30,38f,27f);text("上课时间",13f,y+37,3.5f,muted);text("15:50–17:30",13f,y+45,4.1f);text("周三 · 第 7–8 节",13f,y+52,3.4f)
                    text("上课地点",55f,y+37,3.5f,muted);text("教学楼 A203",55f,y+47,4.1f);text("教师  示例教师",11f,y+66,4f,muted);text("周次  1–18 周",11f,y+75,4f,muted)
                    box(10f,y+83,80f,17f);text("课程提醒",15f,y+93,4f);box(72f,y+87,13f,7f,4f,stroke,.7f);box(73f,y+88,6f,5f,3f,Color.White,.9f)
                }
            }
            finger(if(t>=2100){if(g)84f else 89f}else 52f,if(t>=2100){if(g)109f else 120f}else 139f,
                if(t>=2100)2140f else 350f,if(t>=2100)260f else 370f,if(t>=2100)2480f else 820f)
            if(t>=2100)pressure=press(t,2400f,2480f,2480f,2660f)
        }else{finger(52f,139f,3000f,320f,3830f);pressure=long
            val menu=guideMenuProgress(t-3830)*(1-ease(5400f,5580f,t))
            if(menu>.001f){val x=if(g)17f else 20f;val y=if(g)74f else 104f;val w=if(g)69f else 65f;val h=if(g)49f else 41f
                with(s){withTransform({translate(x+w/2,y+h*.9f);scale(.86f+.14f*menu,.86f+.14f*menu,Offset.Zero);translate(-x-w/2,-y-h*.9f)}){
                    box(x,y,w,h,6f,panel,menu);edge(x,y,w,h,6f);text("高等数学",x+7,y+9,4.2f,muted,menu)
                    (if(g)listOf("快速编辑模式","编辑单节课","复制课程","移除课程") else listOf("开启提醒","复制教室")).forEachIndexed{i,v->text(v,x+10,y+18+i*(if(g)8 else 11),4.6f,ink,menu)}
                }}
            }
        }
    }
    private fun weekSwitch(t: Float){val swipe=ease(1200f,1650f,t);val day=ease(3100f,3450f,t);text(if(swipe>.5f)"第 10 周" else "第 9 周",9f,29f,5f)
        box(61f,20f,30f,13f,7f);text(if(g)"日 双 周" else "日  周",65f,29f,4f)
        if(day<.5f){with(s){withTransform({translate(-80f*swipe,0f)}){grid()}};if(swipe>.1f){box(26f,70f,22f,40f,4f,tile,swipe);text("高等数学",29f,83f,4.5f,ink,swipe)}}
        else{repeat(3){i->box(9f,49f+i*45,82f,38f,7f);text(if(i==0)"高等数学" else if(i==1)"大学英语" else "课程安排",15f,62f+i*45,5.3f);text("时间 · 教室",15f,75f+i*45,4f,muted)}}
        val p=ease(1200f,1650f,t);finger(if(t<2600)75-45*p else 69f,if(t<2600)96f else 26f,if(t<2600)500f else 2700f,350f,if(t<2600)1650f else 3100f);pressure=if(t<2600)press(t,1000f,1150f,1650f,1800f) else press(t,3000f,3100f,3200f,3400f)
    }
    private fun bell(t: Float){text("节次时间",9f,35f,4.2f,muted)
        listOf(look.start+"–"+look.end,"09:25–10:10","10:30–11:15","11:25–12:10").forEachIndexed{i,v->val y=49f+i*24;box(7f,y,86f,22f,5f,tile,.6f);text("第 ${i+1} 节",12f,y+13,4.3f);box(49f,y+4,38f,14f,7f,panel);text(v,52f,y+13,3.7f)}
        finger(69f,60f);shine(49f,53f,38f,14f,7f,pressure)
        val show=guideMenuProgress(t-820)*(1-ease(3300f,3550f,t))
        if(show>.001f){box(1f,20f,98f,186f,3f,Color.Black,.13f*show.coerceIn(0f,1f));box(6f,79f,88f,88f,9f,panel,show);edge(6f,79f,88f,88f,9f)
            text("第 1 节",13f,91f,7f);text("开始",28f,103f,4f,muted);text("结束",67f,103f,4f,muted);box(12f,116f,35f,12f,4f);box(52f,116f,35f,12f,4f)
            val offset=11*ease(1850f,2240f,t);text("08",20f,124f,5.9f);text("07",20f,113f,4.5f,muted);text("09",20f,135f,4.5f,muted)
            with(s){clipRect(31f,106f,46f,138f){text("25",36f,113-offset,4.5f,muted);text("30",36f,124-offset,5.9f);text("35",36f,135-offset,5.9f);text("40",36f,146-offset,4.5f,muted)}}
            text("09",59f,124f,5.9f);text("15",75f,124f,5.9f);text("10",75f,113f,4.5f,muted);text("20",75f,135f,4.5f,muted);box(12f,146f,35f,13f,7f);box(52f,146f,35f,13f,7f,stroke,.4f);text("取消",24f,154f,4.2f);text("保存",64f,154f,4.2f)
        }
        if(t in 1450f..2680f){finger(40f,124-11*ease(1850f,2240f,t),1500f,300f,2300f);pressure=press(t,1780f,1850f,2300f,2470f)}
        if(t>=2750){finger(70f,152f,2770f,300f,3300f);pressure=press(t,3100f,3200f,3300f,3470f);shine(52f,146f,35f,13f,7f,pressure)}
    }
    private fun calendar(t: Float){text("学期与周次",10f,39f,5.2f);box(8f,56f,84f,23f);text("第一周开始日期",14f,70f,4.4f);finger(65f,67f)
        val p=guideMenuProgress(t-820);if(p>.001f){box(5f,91f,90f,103f,8f,panel,p);edge(5f,91f,90f,103f,8f);text("选择开学日期",12f,104f,6f)
            listOf("一","二","三","四","五","六","日").forEachIndexed{i,v->text(v,14f+i*11,119f,3.9f,muted)}
            repeat(28){i->val x=14f+(i%7)*11;val y=131f+(i/7)*12;if(i==7 && t>2200)box(x-2,y-6,8f,9f,4f,stroke,.65f);text((i+1).toString(),x,y,3.8f)};text("取消",20f,184f,4.3f);text("确定",72f,184f,4.3f)}
        if(t>1700){finger(if(t<2900)14f else 77f,if(t<2900)143f else 181f,if(t<2900)1700f else 2900f,300f,if(t<2900)2200f else 3400f);pressure=press(t,2050f,2200f,2300f,2450f)}
    }
    private fun notification(t: Float){text(if(t<1700)"上课提醒" else "系统通知设置",10f,37f,6f);box(8f,58f,84f,29f);text(if(t<1700)"上课前提醒" else "允许通知",15f,75f,4.8f)
        val on=ease(2400f,2670f,t);box(70f,66f,15f,8f,4f,stroke,.6f);box(71+6*on,67f,6f,6f,3f,Color.White,.95f);text(if(on>.5f)"返回应用核对提前时间" else "按需要开启通知",11f,112f,4.3f,muted)
        box(8f,137f,84f,22f);text("提前 15 分钟",15f,151f,4.7f);finger(77f,70f,1600f,400f,2400f);pressure=press(t,2200f,2400f,2670f,2820f)
    }
    private fun connection(v: Int,t: Float){if(v==2){grid();text("已保存课表可离线查看",10f,193f,4.5f,muted);finger(52f,139f);return}
        text(if(v==0)"学校账号登录" else "学校补充验证",10f,39f,6f);text("统一身份认证",10f,51f,3.8f,muted);box(9f,65f,82f,23f);text(if(v==0)"学号" else "按学校页面提示操作",15f,79f,4.6f,muted);box(9f,94f,82f,23f);text(if(v==0)"学校密码  ••••" else "需要时由本人完成",15f,108f,4.6f,muted)
        box(9f,132f,82f,21f,7f,stroke,.6f);text(if(v==0)"登录并自动同步" else "完成后返回同步",22f,145f,4.7f);finger(52f,143f);shine(9f,132f,82f,21f,7f,pressure);text("登录与课程保存是两个步骤",11f,181f,4f,muted)
    }
    private fun sync(t: Float){text("最近一次保存",11f,43f,4.7f);box(9f,52f,82f,34f);text("已有课表可离线查看",15f,67f,4f);text("失败不会自动清空课表",15f,78f,3.5f,muted);box(9f,127f,82f,23f,7f,stroke,.6f);text("手动同步",34f,142f,5f);finger(52f,139f);shine(9f,127f,82f,23f,7f,pressure);if(t>1000)text(if(t<3200)"正在刷新课程…" else "请查看实际同步结果",15f,111f,4.5f,muted)}
    private fun grades(t: Float){text("成绩与学分",10f,37f,6f);box(8f,48f,84f,20f,7f);text(if(t>1800)"往期学期  ⌄" else "当前学期  ⌄",14f,61f,4.6f)
        listOf("高等数学","大学英语","数据结构").forEachIndexed{i,v->val y=81f+i*25;line(9f,y+18,91f,y+18);text(v,13f,y+7,4.5f);text(listOf("90","88","92")[i],76f,y+7,5.5f)};text("示例成绩 · 学分以教务为准",10f,184f,3.8f,muted);finger(72f,58f)
    }
    private fun reconnect(t: Float){sync(0f);box(7f,84f,86f,55f,8f,panel);edge(7f,84f,86f,55f,8f);text("学校会话已过期",14f,98f,5.7f);text("重新登录后继续同步",14f,110f,4f,muted);text("保留已保存课表",14f,119f,3.7f,muted);text("重新连接",60f,131f,4.6f);finger(72f,128f);shine(57f,121f,29f,15f,6f,pressure);if(t>1800)text("学校验证仍由本人完成",9f,184f,3.9f,muted)}
    private fun backup(v: Int,t: Float){val label=if(g)listOf("创建完整备份","导出课表文件","备份恢复预览")[v] else listOf("CSV 表格导出","ICS 日历导出","HTML 课表导出")[v]
        text(label,9f,42f,5.6f);box(9f,57f,82f,48f);text(if(g&&v==2)"恢复前检查课程与设置" else "选择要导出的课表",15f,73f,4.5f);text(if(g)"备份与普通导出内容不同" else "课程导出不等于完整备份",15f,90f,3.6f,muted)
        box(9f,132f,82f,22f,7f,stroke,.6f);text(if(g&&v==2)"核对预览后确认" else "选择保存位置",25f,146f,4.7f);finger(52f,143f);shine(9f,132f,82f,22f,7f,pressure)
        if(t>1150){box(5f,131f,90f,67f,7f,panel,ease(1150f,1430f,t));text(if(g&&v==2)"课程  ·  作息  ·  提醒" else "选择保存位置",12f,145f,4.8f);text(if(g)"课表备份.sleepdown" else listOf("我的课表.csv","我的课表.ics","我的课表.html")[v],12f,160f,4.1f,muted);text(if(g&&v==2)"确认恢复" else "保存",70f,185f,4.3f)}
    }
    private fun appearance(t: Float){val q=ease(1850f,2350f,t);val radius=(look.corner+q*2).coerceIn(1f,8f);box(8f,43f,84f,47f,radius,tile,look.opacity);edge(8f,43f,84f,47f,radius);text("高等数学",15f,57f,6f);text("教学楼 A203",15f,69f,4f,muted);text("15:50–17:30",15f,80f,4f,muted);shine(8f,43f,84f,47f,radius,pressure)
        text("课程卡片",10f,111f,4.7f);text("圆角与透明度",12f,130f,4.5f,muted);line(13f,143f,87f,143f,.8f);val knob=28+44*q;box(13f,142f,knob-13,2f,1f,stroke,.8f);box(knob-3,140f,6f,6f,3f,Color.White,.9f);text("按压与高光",12f,169f,4.5f,muted)
        if(t<1500)finger(50f,65f) else{finger(knob,143f,1500f,350f,2400f);pressure=press(t,1800f,1850f,2400f,2580f)}
    }
    private fun widget(t: Float){text("桌面小组件",10f,37f,6f);repeat(8){i->box(13f+(i%4)*21,50f+(i/4)*24,12f,12f,4f,tile,.65f)}
        val p=ease(820f,1250f,t);box(9f,103f,82f,62f,8f,panel,p);edge(9f,103f,82f,62f,8f);text("下一节课",16f,116f,4.3f,muted,p);text("高等数学",16f,129f,6.5f,ink,p);text("15:50 · 教学楼 A203",16f,142f,4f,muted,p);text("添加后按桌面需要调整大小",9f,185f,3.8f,muted);finger(51f,131f)
    }
    private fun services(t: Float){text("校园服务",10f,37f,6f);listOf("教务官网","校历","成绩与学分","校园助手").forEachIndexed{i,v->val x=9f+(i%2)*43;val y=52f+(i/2)*35;box(x,y,39f,29f);text(v,x+5,y+17,4.4f)};finger(71f,102f)
        if(t>1500){box(5f,129f,90f,67f,7f,panel,ease(1500f,1850f,t));text("AI 服务需自行配置",12f,144f,5f);text("只发送你选择的内容",12f,158f,4f,muted);text("学校密码不用于 AI",12f,171f,3.8f,muted);text("去配置",72f,186f,4.5f)}
    }
}
