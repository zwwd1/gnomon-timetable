package cn.scvtc.campus.guide

import android.graphics.Paint
import cn.scvtc.campus.motion.CoursePressFeedbackMotion
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.*

@Immutable
internal data class GuideSceneLook(val corner: Float = 3f, val opacity: Float = .9f,
    val highlight: Float = .35f, val pressAmplitude: Float = .03f,
    val start: String = "08:30", val end: String = "09:15") {
    val startHour = start.substringBefore(':').toIntOrNull()?.coerceIn(0,23) ?: 8
    val startMinute = start.substringAfter(':',"30").toIntOrNull()?.coerceIn(0,59) ?: 30
    val endHour = end.substringBefore(':').toIntOrNull()?.coerceIn(0,23) ?: 9
    val endMinute = end.substringAfter(':',"15").toIntOrNull()?.coerceIn(0,59) ?: 15
}

internal data class GuideCoursePose(val rect: Rect, val sourceAlpha: Float,
    val contentAlpha: Float, val corner: Float)

internal fun sceneCaption(page: Int, variant: Int, warm: Boolean): String = when (page) {
    0 -> listOf("学校账号登录", "遇到学校验证时", "保存后离线查看")
    1 -> listOf("点按查看详情", if (warm) "长按编辑与复制" else "长按提醒与复制教室", "切换视图与核对日期")
    2 -> listOf("设置第一周周一", "调整每节起止时间", "提醒与系统通知")
    3 -> listOf("手动刷新课表", "成绩与学分", "会话过期重新连接")
    4 -> if (warm) listOf("创建完整备份", "导出课表文件", "恢复前核对预览")
        else listOf("CSV 表格", "ICS 日历", "HTML 可读课表")
    else -> listOf("外观、按压与高光", "桌面课表小组件", "校园服务与 AI")
}[variant.coerceIn(0, 2)]

private val GuideCameraEase = CubicBezierEasing(.4f,0f,.2f,1f)
private val GuideFingerXEase = CubicBezierEasing(.15f,.7f,.3f,1f)
private val GuideFingerYEase = CubicBezierEasing(.45f,0f,.25f,1f)

/** Each feature owns three separate scenes. Only its settled, visible scene has a frame clock. */
@Composable
internal fun GuideScenePlayer(page: Int, warm: Boolean, dark: Boolean, active: Boolean,
    reduceMotion: Boolean, modifier: Modifier = Modifier, look: GuideSceneLook? = null,
    frameRateLimit: Int = 0,
    onStep: (Int) -> Unit) {
    // Matching end pages let the loop continue forward without a two-page reverse jump.
    val pager = rememberPagerState(initialPage = 1) { 5 }
    val scope = rememberCoroutineScope()
    val callback by rememberUpdatedState(onStep)
    val currentLook = look ?: currentGuideSceneLook()
    val (visible, bounds) = rememberGuidePreviewVisibility()
    var replay by remember { mutableIntStateOf(0) }
    val selectedVariant = (pager.settledPage + 2) % 3
    LaunchedEffect(pager.settledPage) {
        if (!pager.isScrollInProgress) when (pager.settledPage) {
            0 -> pager.scrollToPage(3)
            4 -> pager.scrollToPage(1)
            else -> callback(selectedVariant)
        }
    }
    Column(modifier.fillMaxWidth().onGloballyPositioned(bounds)) {
        HorizontalPager(pager, Modifier.fillMaxWidth().height(300.dp).semantics {
            collectionInfo = CollectionInfo(1,3)
        }, beyondViewportPageCount = 0) { slot ->
            val variant = (slot + 2) % 3
            SceneActor(page, variant, warm, dark,
                active && visible && slot in 1..3 && !pager.isScrollInProgress && pager.settledPage == slot,
                reduceMotion, currentLook, replay, frameRateLimit) {
                scope.launch {
                    if (!active || !visible || pager.isScrollInProgress || pager.settledPage != slot) return@launch
                    pager.animateScrollToPage(slot + 1, animationSpec = tween(220, easing = GuideCameraEase))
                }
            }
        }
        Text(sceneCaption(page, selectedVariant, warm), fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 5.dp))
        Row(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { index ->
                Box(Modifier.size(44.dp).clickable(role = Role.Tab, onClick = {
                    scope.launch {
                        if (!pager.isScrollInProgress && selectedVariant == index) replay++
                        else if (reduceMotion) pager.scrollToPage(index + 1)
                        else pager.animateScrollToPage(index + 1, animationSpec = tween(220, easing = GuideCameraEase))
                    }
                }).semantics { contentDescription = sceneCaption(page, index, warm); selected = selectedVariant == index },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.onSurface.copy(
                        alpha = if (selectedVariant == index) .75f else .18f), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun SceneActor(page: Int, variant: Int, warm: Boolean, dark: Boolean, active: Boolean,
    reduced: Boolean, look: GuideSceneLook, replay: Int, frameRateLimit: Int, onDone: () -> Unit) {
    val clock = remember(page, variant) { Animatable(if (reduced) guideReducedSceneElapsed(page,variant,warm) else 0f) }
    // Budget autoplay separately from touch feedback, preserving the timeline and system duration scale.
    val drawTime by remember(clock, reduced, frameRateLimit) {
        derivedStateOf(structuralEqualityPolicy()) {
            val elapsed = clock.value
            if (reduced || frameRateLimit <= 0) elapsed else {
                val frameMillis = 1000f / frameRateLimit
                (elapsed / frameMillis).toInt() * frameMillis
            }
        }
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
    } }
    val focused = LocalWindowInfo.current.isWindowFocused
    val latestLook by rememberUpdatedState(look)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(active, focused, reduced, replay) {
        if (reduced) clock.snapTo(guideReducedSceneElapsed(page,variant,warm))
        else if (active && focused) {
            clock.snapTo(0f)
            val duration = guideSceneDurationMillis(page, variant, warm)
            clock.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
            done()
        }
    }
    Canvas(Modifier.fillMaxSize().clipToBounds().semantics {
        contentDescription = "操作示意：${sceneCaption(page, variant, warm)}。示例不操作真实账号或课表。"
    }) { ScenePainter(this, paint, warm, dark, latestLook).draw(page, variant, drawTime, reduced) }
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
    private val muted = Color(if (dark) 0xFF99A6B8 else 0xFF5C687A)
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
    private fun cardPress(t: Float, down: Float, up: Float): Float {
        val reached=demoSpring(min(t,up)-down,CoursePressFeedbackMotion.Damping,CoursePressFeedbackMotion.Stiffness)
        return (reached*(1-demoSpring(t-up,CoursePressFeedbackMotion.Damping,CoursePressFeedbackMotion.Stiffness))).coerceIn(0f,1f)
    }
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
        val t = guideSceneSourceTime(page,variant,time)
        val duration = guideSceneDurationMillis(page,variant,g).toFloat()
        val focus = if (reduced) 1f else GuideCameraEase.transform((time/380f).coerceIn(0f,1f))*
            (1-GuideCameraEase.transform(((time-duration+420f)/360f).coerceIn(0f,1f)))
        val detailFocus = ease(820f,1250f,t)*(1-ease(2480f,2900f,t))
        val targetY = if (page == 1) {
            if(variant == 0) { if(g)128f-16f*detailFocus else 63f+80f*detailFocus }
            else if(variant == 1) { if(g)106f else 94f }
            else 112f-58f*ease(1750f,2250f,t)
        } else if (page == 2) {
            if (g && variant == 1) 112f-66f*ease(3450f,3820f,t)*(1-ease(4380f,4800f,t)) else 112f
        } else 125f
        val base = min(size.width/128f,size.height/230f)
        val wideScale = base*.88f
        val nearScale = base*(if(page==2)1.8f else if(page==1)1.68f else 1.54f)
        val scale = wideScale+(nearScale-wideScale)*focus
        val wideOrigin = Offset(size.width/2-50*wideScale,size.height/2-108*wideScale)
        val nearOrigin = Offset(size.width/2-50*nearScale,size.height/2-targetY*nearScale)
        val origin = wideOrigin+(nearOrigin-wideOrigin)*focus
        pressure = press(t,720f,810f,820f,1010f)
        withTransform({ translate(origin.x,origin.y); scale(scale,scale,Offset.Zero) }) {
            box(0f,0f,100f,216f,12f,phone);edge(0f,0f,100f,216f,12f,.55f)
            if(page!=1 && !(g && page==2 && variant==1))text(if(page==2)"课表设置" else if(page==5)"外观与工具" else if(page==3)"教务与成绩" else if(page==4)"备份与导出" else "连接学校",9f,14f,5.1f)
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
            val a = ((t-arrival)/travel).coerceIn(0f,1f)
            val ax = GuideFingerXEase.transform(a); val ay = GuideFingerYEase.transform(a)
            val shown = ease(arrival,arrival+100,t)*(1-ease(lift,lift+300,t))
            val at = origin + Offset(fingerX+14*(1-ax),fingerY-13*(1-ay))*scale
            val r = 6.dp.toPx()
            if(shown>.001f){drawCircle(blue.copy(alpha=.2f*shown*pressure.coerceIn(0f,1f)),r*(1+.95f*pressure.coerceIn(0f,1f)),at)
                drawCircle(blue.copy(alpha=shown),r*(1-.12f*pressure.coerceIn(0f,1f)),at)}
            val ring=ease(lift,lift+620,t)
            if(ring>0 && ring<1)drawCircle(blue.copy(alpha=.45f*(1-ring)),r*(1.3f+2.3f*ring),
                origin+Offset(fingerX,fingerY)*scale,style=Stroke(1.15.dp.toPx()))
        }
    }

    private val courseRect get() = if(g) Rect(12f,112f,24f,144f) else Rect(17f,48f,27.7f,77f)
    private val courseName get() = if(g) "高等数学" else "数据结构"
    private fun scheduleHeader(week: Int = 8, day: Boolean = false) {
        if(g) { text("第 ${week} 周",6f,9f,3.2f,muted);text("10月30日 周五",6f,19f,6.1f)
            listOf(65f,78f,91f).forEach{x->box(x-5,7f,10f,11f,6f,panel,.6f);edge(x-5,7f,10f,11f,6f,.45f)}
            line(62f,15f,68f,9f,.9f);text("···",75f,14f,4f);text("↻",88f,15f,5f)
        } else { text("10月30日⌄",5f,17f,7.5f);text("开学日期待设置",6f,25f,3.1f,muted)
            box(55f,7f,22f,12f,6f,tile,.4f);box(if(day)56f else 66f,8f,10f,10f,5f,stroke,.25f)
            text("日",59f,15f,3.8f);text("周",69f,15f,3.8f);edge(80f,7f,8f,12f,5f,.45f);text("···",81f,14f,4f);edge(90f,7f,8f,12f,5f,.45f);text("↻",92f,15f,5f)
        }
        if(!g||!day)listOf("一","二","三","四","五","六","日").forEachIndexed{i,v->
            val x=if(g)17f+i*12 else 21f+i*11;val y=if(g)29f else 34f
            if(i==4)box(x-3,y-5,8f,14f,5f,stroke,.18f)
            text(v,x,y,3.2f,muted);text(listOf("26","27","28","29","30","31","1")[i],x-1,y+6,3.9f)}
        if(g) {box(27f,194f,48f,12f,6f,panel);edge(27f,194f,48f,12f,6f,.5f)
            box(43f,195f,16f,10f,5f,stroke,.2f);text("成绩",31f,202f,2.9f);text("课表",47f,202f,2.9f);text("我的",63f,202f,2.9f)
        }else{box(4f,194f,92f,12f,6f,panel,.9f);listOf("课程","课表","服务中心","设置").forEachIndexed{i,v->text(v,11f+i*22,202f,2.9f)}}
    }
    private fun grid(week: Int = 8) {
        scheduleHeader(week)
        val starts=GuidePeriodStarts
        val ends=GuidePeriodEnds
        if(!g)edge(5f,46f,90f,145f,7f,.45f)
        if(g) {
            val ys=listOf(40f,56f,80f,96f,112f,128f,155f,172f)
            ys.forEachIndexed{i,y->val period=i+2;text("${period+1}",7f,y+4,3.8f)
                text(starts[period],3f,y+9,2.3f,muted);text(ends[period],3f,y+13,2.3f,muted)}
            box(1f,72f,98f,6f,0f,tile,.35f);text("午休 12:10–14:00",39f,76f,2.5f,muted)
            box(1f,146f,98f,6f,0f,tile,.35f);text("晚休 17:30–19:20",39f,150f,2.5f,muted)
        } else repeat(10){i->val y=48f+i*14.2f;text("${i+1}",9f,y+4,3.8f)
            text(starts[i],6f,y+8,2f,muted);text(ends[i],6f,y+11,2f,muted)
            if(!g&&i>0)line(16f,y-1,95f,y-1,.15f)}
        if(!g)repeat(8){line(16f+it*11,46f,16f+it*11,191f,.19f)}
        // G uses filled cards on an open grid; L uses a bounded grid and outlined, tinted cards.
        if(!g) {
            listOf(Rect(50f,48f,60.7f,77f),Rect(61f,48f,71.7f,77f),Rect(17f,77f,27.7f,106f),Rect(39f,77f,49.7f,106f),Rect(50f,106f,60.7f,135f)).forEachIndexed{i,r->
                box(r.left,r.top,r.width,r.height,3f,tile,.5f);edge(r.left,r.top,r.width,r.height,3f,.55f)
                box(r.left+.3f,r.top+3,.6f,r.height-6,.3f,stroke,.5f)
                text(if(i%2==0)"大学" else "课程",r.left+1,r.top+5,3.1f,muted);text(if(i%2==0)"英语" else "安排",r.left+1,r.top+9,3.1f,muted)}
        }
    }
    private fun course(variant: Int,t: Float){grid()
        val long=cardPress(t,3320f,3830f);val p=if(variant==1)long else cardPress(t,720f,820f)
        val shrink=1-look.pressAmplitude.coerceIn(0f,.08f)*p.coerceIn(0f,1f)
        val source=courseRect;val cx=source.center.x;val cy=source.center.y
        val radius=look.corner.coerceIn(.5f,min(source.width,source.height)*.5f)
        val opening=t<2480f
        val raw=if(opening)((t-820f)/guideCourseOpenMillis()).coerceIn(0f,1f) else 1-((t-2480f)/guideCourseCloseMillis()).coerceIn(0f,1f)
        val morphPose=if(g && variant==0 && t>=820f && raw>0f)guideCoursePose(raw,!opening) else null
        val homeAlpha=if(morphPose==null)1f else 0f
        fingerX=cx;fingerY=cy
        with(s){withTransform({translate(cx,cy);scale(shrink,shrink,Offset.Zero);translate(-cx,-cy)}){
            box(source.left,source.top,source.width,source.height,radius,tile,look.opacity*(if(g)1f else .55f)*homeAlpha)
            if(!g){edge(source.left,source.top,source.width,source.height,radius);box(source.left+.4f,source.top+3,.7f,source.height-6,.3f,stroke,.65f)}
            text(if(g)"高等" else "数据",source.left+1,source.top+5,3.4f,ink,homeAlpha);text(if(g)"数学" else "结构",source.left+1,source.top+9,3.4f,ink,homeAlpha)
            text(if(g)"教学楼" else "示例",source.left+1,source.top+15,2.7f,muted,homeAlpha);text(if(g)"A203" else "教师",source.left+1,source.top+19,2.7f,muted,homeAlpha);text(if(g)"示例教师" else "A203",source.left+1,source.top+25,2.7f,muted,homeAlpha);shine(source.left,source.top,source.width,source.height,radius,p*homeAlpha)
        }}
        if(variant==0){
            if(t>=820 && raw>0){box(1f,18f,98f,187f,3f,Color.Black,.15f*raw)
                if(g){val pose=morphPose?:guideCoursePose(raw,!opening);val r=pose.rect;box(r.left,r.top,r.width,r.height,pose.corner,tile);edge(r.left,r.top,r.width,r.height,pose.corner)
                    with(s){clipRect(r.left,r.top,r.right,r.bottom){
                        if(pose.sourceAlpha>.001f){val k=min(r.width/source.width,r.height/source.height)
                            withTransform({translate(r.left,r.top);scale(k,k,Offset.Zero)}){
                                text("高等",1f,5f,3.4f,ink,pose.sourceAlpha);text("数学",1f,9f,3.4f,ink,pose.sourceAlpha)
                                text("教学楼",1f,15f,2.7f,muted,pose.sourceAlpha);text("A203",1f,19f,2.7f,muted,pose.sourceAlpha);text("示例教师",1f,25f,2.7f,muted,pose.sourceAlpha)
                            }
                        }
                        val a=pose.contentAlpha;val x=r.left;val y=r.top
                        text("第 8 周 · 周一",x+7,y+10,3.8f,muted,a);text("关闭",x+r.width-16,y+10,3.8f,ink,a);text("高等数学",x+7,y+23,7f,ink,a)
                        text("上课时间",x+7,y+36,3.7f,muted,a);text("15:50–17:30",x+7,y+45,5.5f,ink,a);text("上课地点",x+7,y+58,3.7f,muted,a);text("教学楼 A203",x+7,y+67,5.4f,ink,a)
                        text("授课教师 · 示例教师",x+7,y+79,3.7f,muted,a);text("上课周次 · 1–18 周",x+7,y+88,3.7f,muted,a);text("编辑课程",x+r.width-25,y+r.height-7,4f,ink,a)
                    }}
                }else{val open=if(opening)guideSheetProgress(t-820) else raw;val y=216-110*open
                    box(4f,y,92f,106f,8f,panel);edge(4f,y,92f,106f,8f);box(46f,y+3,8f,1.1f,1f,stroke,.6f)
                    text("课程详情",11f,y+12,3.6f,muted);text("×",87f,y+14,7f,muted);text(courseName,11f,y+23,7f)
                    box(10f,y+30,38f,27f);box(52f,y+30,38f,27f);text("上课时间",13f,y+37,3.5f,muted);text("08:30–10:10",13f,y+45,4.1f);text("周一 · 第 1–2 节",13f,y+52,3.4f)
                    text("上课地点",55f,y+37,3.5f,muted);text("教学楼 A203",55f,y+47,4.1f);text("教师  示例教师",11f,y+66,4f,muted);text("周次  1–18 周",11f,y+75,4f,muted)
                    box(10f,y+83,80f,17f);text("课程提醒",15f,y+93,4f);box(72f,y+87,13f,7f,4f,stroke,.7f);box(73f,y+88,6f,5f,3f,Color.White,.9f)
                }
            }
            finger(if(t>=2100){if(g)86f else 89f}else cx,if(t>=2100){if(g)68f else 120f}else cy,
                if(t>=2100)2140f else 350f,if(t>=2100)260f else 370f,if(t>=2100)2480f else 820f)
            pressure=if(t>=2100)cardPress(t,2400f,2480f) else p
        }else{finger(cx,cy,3000f,320f,3830f);pressure=long
            val menu=guideMenuProgress(t-3830)*(1-ease(5400f,5580f,t))
            if(menu>.001f){val x=if(g)12f else 9f;val y=if(g)67f else 88f;val w=if(g)47f else 82f;val h=if(g)43f else 48f
                with(s){withTransform({translate(x+w/2,y+h*.9f);scale(.86f+.14f*menu,.86f+.14f*menu,Offset.Zero);translate(-x-w/2,-y-h*.9f)}){
                    box(x,y,w,h,6f,panel,menu);edge(x,y,w,h,6f)
                    if(!g)text(courseName,x+7,y+9,4.5f,muted,menu)
                    (if(g)listOf("快速编辑模式","编辑单节课","复制课程","移除课程") else listOf("开启提醒","复制教室")).forEachIndexed{i,v->
                        val at=y+(if(g)8 else 23)+i*(if(g)10 else 14)
                        val c=if(g&&i==3)Color(0xFFE5574B) else ink
                        box(x+5,at-3,2.4f,3f,.4f,c,.7f*menu);text(v,x+10,at,4.6f,c,menu)}
                }}
            }
        }
    }
    private fun weekSwitch(t: Float) {
        val day=ease(if(g)3500f else 3100f,if(g)3820f else 3450f,t)
        if(day<.5f) {
            grid();val r=courseRect;box(r.left,r.top,r.width,r.height,3f,tile,.7f)
            text(if(g)"高等" else "数据",r.left+1,r.top+6,3.3f);text(if(g)"数学" else "结构",r.left+1,r.top+11,3.3f)
        } else {
            scheduleHeader(day=true)
            if(g)text("今天没有课程",8f,48f,5.6f,muted)
            else{ text("设置开学日期后显示当天课程",16f,72f,4.3f,muted);text("设置开学日期",35f,88f,4.8f) }
        }
        if(g&&t>2250&&t<4500) {
            val a=guideMenuProgress(t-2250)*(1-ease(4300f,4500f,t))
            box(35f,24f,49f,80f,7f,panel,a);edge(35f,24f,49f,80f,7f,a)
            box(39f,28f,19f,16f,4f,tile,if(day>.5f)1f else .5f);box(61f,28f,19f,16f,4f,tile,if(day>.5f).5f else 1f)
            text("日视图",41f,39f,4.1f,ink,a);text("周视图",63f,39f,4.1f,ink,a);line(40f,47f,80f,47f)
            listOf("添加单节课","手动导入课表","教务系统导入","课程管理","跳转周数","课表设置").forEachIndexed{i,v->text(v,43f,54f+i*9,3.9f,ink,a)}
        }
        when {
            t<1950 -> {finger(if(g)78f else 61f,13f,1950f,230f,2250f);pressure=0f}
            !g -> {finger(61f,13f,2700f,350f,3100f);pressure=press(t,3000f,3100f,3200f,3400f)}
            t<2700 -> {finger(78f,12f,1950f,230f,2250f);pressure=press(t,2170f,2250f,2290f,2450f)}
            t<3900 -> {finger(48f,37f,2780f,330f,3500f);pressure=press(t,3400f,3500f,3560f,3740f)}
            else -> {finger(78f,12f,3950f,230f,4300f);pressure=press(t,4200f,4300f,4350f,4500f)}
        }
    }
    private fun bell(t: Float) {
        if(g){gnomonBell(t);return}
        fun digits(value:Int)=value.toString().padStart(2,'0')
        val sh=look.startHour;val sm=(look.startMinute/5f).roundToInt().coerceIn(0,11)*5
        val eh=look.endHour;val em=(look.endMinute/5f).roundToInt().coerceIn(0,11)*5
        val valid=eh*60+em>sh*60+sm
        val step=if(sm<55 && eh*60+em>sh*60+sm+5)5 else if(sm>0)-5 else 0
        val selected=digits(sh)+":"+digits(sm+step)
        val result=if(t>=3550f && valid)selected+"–"+digits(eh)+":"+digits(em) else look.start+"–"+look.end
        text("节次时间",9f,35f,4.2f,muted)
        listOf(result,"09:25–10:10","10:30–11:15","11:25–12:10").forEachIndexed{i,value->
            val y=49f+i*24;box(7f,y,86f,22f,5f,tile,.6f);text("第 "+(i+1)+" 节",12f,y+13,4.3f)
            box(49f,y+4,38f,14f,7f,panel);text(value,52f,y+13,3.7f)}
        finger(69f,60f);shine(49f,53f,38f,14f,7f,pressure)
        val show=guideMenuProgress(t-820f)*(if(valid)1-ease(3300f,3550f,t) else 1f)
        if(show>.001f) {
            box(1f,20f,98f,186f,3f,Color.Black,.13f*show.coerceIn(0f,1f));box(6f,79f,88f,88f,9f,panel,show);edge(6f,79f,88f,88f,9f)
            text("第 1 节",13f,91f,7f);text("开始",28f,103f,4f,muted);text("结束",67f,103f,4f,muted)
            box(12f,116f,35f,12f,4f);box(52f,116f,35f,12f,4f)
            text(digits(sh),18f,124f,5.9f);if(sh>0)text(digits(sh-1),18f,113f,4.5f,muted);if(sh<23)text(digits(sh+1),18f,135f,4.5f,muted)
            val shift=11f*(step/5f)*ease(1850f,2240f,t)
            with(s){clipRect(31f,106f,47f,138f){for(i in -1..2) {
                val value=sm+i*5;val y=124f+i*11f-shift
                if(value in 0..55){val weight=(1-abs(y-124f)/11f).coerceIn(0f,1f)
                    text(digits(value),35f,y,4.5f+1.4f*weight,if(weight>.5f)ink else muted)}
            }}}
            text(digits(eh),57f,124f,5.9f);if(eh>0)text(digits(eh-1),57f,113f,4.5f,muted);if(eh<23)text(digits(eh+1),57f,135f,4.5f,muted)
            text(digits(em),75f,124f,5.9f);if(em>0)text(digits(em-5),75f,113f,4.5f,muted);if(em<55)text(digits(em+5),75f,135f,4.5f,muted)
            if(!valid)text("结束时间须晚于开始",12f,143f,3.5f,Color(0xFFE5574B))
            box(12f,146f,35f,13f,7f);box(52f,146f,35f,13f,7f,stroke,if(valid).4f else .15f)
            text("取消",24f,154f,4.2f);text("保存",64f,154f,4.2f,if(valid)ink else muted)
        }
        if(t in 1450f..2680f){finger(40f,124f-11f*(step/5f)*ease(1850f,2240f,t),1500f,300f,2300f);pressure=press(t,1780f,1850f,2300f,2470f)}
        if(t>=2750f && valid){finger(70f,152f,2770f,300f,3300f);pressure=press(t,3100f,3200f,3300f,3470f);shine(52f,146f,35f,13f,7f,pressure)}
    }
    private fun gnomonBell(t: Float) {
        val hour=look.startHour;val minute=look.startMinute
        val endHour=look.endHour;val endMinute=look.endMinute
        val step=if(minute<59 && endHour*60+endMinute>hour*60+minute+1)1 else if(minute>0)-1 else 0
        fun digits(value:Int)=value.toString().padStart(2,'0')
        val changed=digits(hour)+":"+digits(minute+step)
        val editing=t>=820f && t<4300f
        if(editing) {
            text("取消",6f,14f,4f);text("逐节编辑作息",25f,14f,4.8f);text("完成",83f,14f,4f)
            text("开始与结束分别选择，核对后完成",8f,34f,3.6f,muted);text("上午",10f,55f,4f,muted)
            box(7f,64f,86f,62f);text("第 1 节 · 开始",12f,82f,4.1f);text(if(t>=3300f)changed else look.start,65f,82f,4.2f)
            line(11f,94f,89f,94f);text("结束",12f,112f,4.1f);text(look.end,65f,112f,4.2f)
            box(7f,133f,86f,51f);text("第 2 节 · 开始",12f,151f,4f);text("09:25",65f,151f,4f);text("结束",12f,172f,4f);text("10:10",65f,172f,4f)
        } else {
            text("编辑作息",10f,14f,5.1f);box(7f,28f,86f,38f);text("作息名称",12f,42f,4.3f);text("默认作息",64f,42f,4f,muted);text("生效方式 · 始终生效",12f,57f,3.7f,muted)
            box(7f,73f,34f,13f,7f,panel);edge(7f,73f,34f,13f,7f);text("逐节编辑",13f,82f,3.8f);text("时间轴与课间",47f,82f,3.8f,muted);text("上午",45f,97f,3.8f,muted)
            box(7f,102f,86f,86f);listOf((if(t>=4300f)changed else look.start)+"–"+look.end,"09:25–10:10","10:30–11:15","11:25–12:10").forEachIndexed{i,value->
                val y=116f+i*20;text("第 ${i+1} 节",12f,y,4.2f);text(value,53f,y,3.8f);text("›",87f,y,4.6f,muted)}
        }
        finger(71f,114f);shine(51f,104f,39f,18f,6f,pressure)
        val show=guideMenuProgress(t-820f)*(1-ease(3300f,3550f,t))
        if(show>.001f) {
            box(1f,20f,98f,186f,3f,Color.Black,.13f*show.coerceIn(0f,1f));box(6f,79f,88f,88f,9f,panel,show);edge(6f,79f,88f,88f,9f)
            text("选择时间",29f,95f,7f);box(12f,116f,76f,12f,4f,tile)
            text(digits((hour+23)%24)+"时",25f,113f,4.5f,muted);text(digits(hour)+"时",24f,124f,5.9f);text(digits((hour+1)%24)+"时",25f,135f,4.5f,muted)
            val shift=11f*step*ease(1850f,2240f,t)
            with(s){clipRect(57f,103f,87f,141f){for(i in -2..2) {
                val value=minute+i;val y=124f+i*11f-shift;val weight=(1-abs(y-124f)/11f).coerceIn(0f,1f)
                if(value in 0..59)text(digits(value)+"分",64f,y,4.5f+1.4f*weight,if(weight>.5f)ink else muted)
            }}}
            box(12f,146f,35f,13f,7f);box(52f,146f,35f,13f,7f,stroke,.4f);text("取消",24f,154f,4.2f);text("确定",64f,154f,4.2f)
        }
        if(t in 1450f..2680f){finger(73f,124f-11f*step*ease(1850f,2240f,t),1500f,300f,2300f);pressure=press(t,1780f,1850f,2300f,2470f)}
        if(t>=2750f && t<3450f){finger(70f,152f,2770f,300f,3300f);pressure=press(t,3100f,3200f,3300f,3470f);shine(52f,146f,35f,13f,7f,pressure)}
        if(t>=3450f){finger(87f,12f,3500f,350f,4150f);pressure=press(t,4000f,4100f,4150f,4300f);shine(79f,5f,17f,15f,5f,pressure)}
    }
    private fun calendar(t: Float){text("学期与周次",10f,39f,5.2f);box(8f,56f,84f,23f);text(if(g)"学期开始日期" else "第一周开始日期",14f,70f,4.4f);finger(65f,67f)
        val p=guideMenuProgress(t-820)*(1-ease(3500f,3750f,t))
        if(p>.001f){box(1f,20f,98f,186f,3f,Color.Black,.13f*p.coerceIn(0f,1f));box(6f,78f,88f,93f,9f,panel,p);edge(6f,78f,88f,93f,9f)
            text(if(g)"选择日期" else "选择第一周日期",13f,92f,6f)
            box(12f,116f,76f,12f,4f,tile)
            text("2025年",17f,111f,4.5f,muted);text("2026年",16f,124f,5.5f);text("2027年",17f,138f,4.5f,muted)
            text("9月",49f,111f,4.5f,muted);text("10月",48f,124f,5.5f);text("11月",48f,138f,4.5f,muted)
            val move=13*ease(1850f,2300f,t)
            with(s){clipRect(68f,103f,87f,141f){
                text("25日",72f,98+move,4.5f,muted);text("26日",72f,111+move,5.5f);text("27日",72f,124+move,5.5f);text("28日",72f,137+move,4.5f,muted)}}
            box(12f,148f,35f,14f,7f,tile);box(52f,148f,35f,14f,7f,stroke,.3f);text("取消",24f,157f,4.4f);text("确定",64f,157f,4.4f)}
        if(t in 1450f..2700f){finger(77f,118+13*ease(1850f,2300f,t),1500f,300f,2350f);pressure=press(t,1780f,1850f,2350f,2500f)}
        if(t>=2800){finger(70f,155f,2800f,300f,3500f);pressure=press(t,3300f,3400f,3500f,3650f)}
        if(t>3750)text("按所在周的周一核对周次",13f,102f,4f,muted)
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
        if(t>1150){box(5f,131f,90f,67f,7f,panel,ease(1150f,1430f,t));text(if(g&&v==2)"课程  ·  作息  ·  提醒" else "选择保存位置",12f,145f,4.8f);text(if(g){if(v==1)"我的课表.json" else "课表备份.sleepdown"} else listOf("我的课表.csv","我的课表.ics","我的课表.html")[v],12f,160f,4.1f,muted);text(if(g&&v==2)"确认恢复" else "保存",70f,185f,4.3f)}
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
