package cn.scvtc.campus.guide

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** A finite native scene, not a video or a separate copy of the real account state. */
@Composable
internal fun GuideScenePlayer(page: Int, warm: Boolean, dark: Boolean, active: Boolean,
    reduceMotion: Boolean, modifier: Modifier = Modifier, onStep: (Int) -> Unit) {
    val clock = remember(page) { Animatable(if (reduceMotion) 1f else 0f) }
    val scope = rememberCoroutineScope()
    var playing by remember(page) { mutableStateOf(!reduceMotion) }
    var manual by remember(page) { mutableStateOf(false) }
    var replayRevision by remember(page) { mutableIntStateOf(0) }
    var reminder by remember(page) { mutableStateOf(true) }
    var demoDark by remember(page) { mutableStateOf(dark) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.create("sans-serif", 0) } }
    val life = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(life) { mutableStateOf(life.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(life) {
        val observer = LifecycleEventObserver { _, _ -> resumed = life.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        life.addObserver(observer); onDispose { life.removeObserver(observer) }
    }
    val stepCallback by rememberUpdatedState(onStep)
    LaunchedEffect(clock) { snapshotFlow { (clock.value * 3f).toInt().coerceIn(0, 2) }.distinctUntilChanged().collect { stepCallback(it) } }
    LaunchedEffect(playing, active, resumed, reduceMotion, manual, replayRevision) {
        if (reduceMotion && !manual) { clock.snapTo(1f); playing = false }
        else if (playing && active && resumed && !manual) {
            if (clock.value >= .999f) clock.snapTo(0f)
            clock.animateTo(1f, tween(((1f-clock.value)*9000).toInt().coerceAtLeast(1), easing = LinearEasing))
            playing = false
        }
    }
    fun act() {
        manual = true; playing = false
        if (page == 2) reminder = !reminder
        if (page == 5) demoDark = !demoDark
        scope.launch {
            val target = when (page) {
                0 -> if (clock.value < .4f) .55f else if (clock.value < .75f) .88f else .18f
                1 -> if (clock.value > .5f) .18f else .55f
                else -> if (clock.value > .7f && page != 2 && page != 5) .18f else .88f
            }
            if (reduceMotion) clock.snapTo(target) else clock.animateTo(target, tween(480))
        }
    }
    val accent = if (warm) Color(0xFF4385EF) else Color(0xFF2AA991)
    Column(modifier) {
        Text("操作演示 · 示例内容", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp))
        Canvas(Modifier.fillMaxWidth().height(230.dp).clipToBounds()
            .semantics { contentDescription = "课表操作演示，可使用下方播放、重播与试用按钮" }
            .pointerInput(page, manual) { detectTapGestures { at ->
                if (manual) {
                    val s = min(size.width/280f, size.height/310f)
                    val x = (at.x - (size.width/2f-140f*s))/s
                    val y = (at.y - (size.height/2f-155f*s))/s
                    val hit = when (page) {
                        1 -> if (clock.value > .5f) x in 51f..229f && y in 225f..268f else x in 84f..126f && y in 73f..126f
                        2 -> x in 175f..222f && y in 175f..215f
                        5 -> x in 52f..228f && y in 83f..122f
                        else -> x in 52f..228f && y in 220f..279f
                    }
                    if (hit) act()
                }
            } }) {
            drawGuideScene(page, clock.value, warm, demoDark, reminder, !manual && !reduceMotion, paint)
        }
        SceneTransport(clock, playing && !manual, reduceMotion,
            onToggle = { manual = false; playing = !playing },
            onReplay = { manual = false; scope.launch { clock.snapTo(0f); playing = !reduceMotion; replayRevision++ } },
            onTry = { if (manual) act() else { manual = true; playing = false; scope.launch { clock.snapTo(.18f) } } },
            onSeek = { value -> playing = false; scope.launch { clock.snapTo(value) } }, manual = manual, accent = accent)
    }
}

@Composable
private fun SceneTransport(clock: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>, playing: Boolean,
    reduceMotion: Boolean, onToggle: () -> Unit, onReplay: () -> Unit, onTry: () -> Unit, onSeek: (Float) -> Unit,
    manual: Boolean, accent: Color) {
    Column(Modifier.padding(horizontal = 14.dp)) {
        Slider(value = clock.value, onValueChange = onSeek, modifier = Modifier.fillMaxWidth().height(28.dp),
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onToggle, enabled = !reduceMotion) { Text(if (playing) "暂停" else "播放", fontSize = 12.sp) }
            TextButton(onClick = onReplay, enabled = !reduceMotion) { Text("重播", fontSize = 12.sp) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onTry) { Text(if (manual) "执行演示操作" else "我来试试", fontSize = 12.sp) }
        }
        if (manual) Text("可以点演示画面，也可以点“执行演示操作”；不会修改课表。", fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 10.dp))
    }
}

private fun ramp(a: Float, b: Float, p: Float): Float { val v = ((p-a)/(b-a)).coerceIn(0f,1f); return v*v*(3-2*v) }

private fun DrawScope.drawGuideScene(page: Int, p: Float, warm: Boolean, dark: Boolean, reminder: Boolean, finger: Boolean, paint: Paint) {
    val accent = if (warm) Color(0xFF4385EF) else Color(0xFF2AA991)
    val surface = if (dark) Color(0xFF292D34) else Color(0xFFF7F8FA)
    val ink = if (dark) Color(0xFFDADEE7) else Color(0xFF566174)
    val muted = if (dark) Color(0xFF454C58) else Color(0xFFE0E5ED)
    val camera = if (finger) sin(PI.toFloat()*p).coerceAtLeast(0f)*.18f else 0f
    val s = min(size.width/280f, size.height/310f)*(1f+camera)
    val origin = Offset(size.width/2f-140f*s, size.height/2f-155f*s)
    val opened = ramp(.30f,.48f,p)
    fun map(x: Float, y: Float) = Offset(origin.x+x*s,origin.y+y*s)
    withTransform({ translate(origin.x,origin.y); scale(s,s,Offset.Zero) }) {
        drawRoundRect(surface, Offset(36f,9f),Size(208f,292f),CornerRadius(28f))
        drawRoundRect(muted,Offset(36f,9f),Size(208f,292f),CornerRadius(28f),style=Stroke(3f))
        fun label(text: String,x:Float,y:Float,sz:Float=10f,col:Color=ink) {
            paint.color=col.toArgb();paint.textSize=sz;paint.textAlign=Paint.Align.LEFT
            drawContext.canvas.nativeCanvas.drawText(text,x,y,paint)
        }
        fun panel(x:Float,y:Float,w:Float,h:Float,col:Color=muted) = drawRoundRect(col,Offset(x,y),Size(w,h),CornerRadius(7f))
        fun button(text:String,y:Float=244f) { panel(52f,y,176f,30f,accent);label(text,67f,y+19f,11f,Color.White) }
        label(if(warm) "Gnomon" else "Lumen",52f,39f,14f)
        label(if(page==1) "第 9 周 · 周三" else if(page==2) "课表详细设置" else "课程表",52f,58f,9f)
        when(page) {
            0 -> {
                for(i in 0..2)panel(53f,78f+i*43f,172f,31f)
                button("连接学校教务")
                if(opened>0f) {
                    withTransform({ translate(0f, (1-opened)*120f) }) {
                    panel(44f,73f,192f,207f,surface)
                    label("学校统一认证",58f,100f,12f)
                    panel(58f,115f,164f,29f);label("学号",66f,133f)
                    panel(58f,152f,164f,29f);label("学校密码  ••••",66f,170f)
                    button(if(p>.76f) "课程已保存  ✓" else "登录并自动同步",222f)
                    }
                }
            }
            1 -> {
                for(i in 0..4)for(j in 0..2)panel(54f+i*34f,78f+j*50f,28f,42f,if(i==1&&j==0)accent.copy(alpha=.62f)else muted)
                if(p<.75f&&opened>0f) {
                    drawRect(Color.Black.copy(alpha=.13f*opened),Offset(38f,65f),Size(204f,216f))
                    val x=88f+(51f-88f)*opened;val y=78f+(109f-78f)*opened
                    panel(x,y,28f+150f*opened,42f+115f*opened,surface)
                    if(opened>.85f) {label("高等数学",65f,137f,14f);label("08:30–09:15 · 第 1 节",65f,162f);label("李老师 · A203",65f,184f);label("关闭详情",106f,245f,10f,accent)}
                }
                if(p>.8f) {panel(71f,115f,145f,66f,surface);label("长按后的快捷操作",81f,137f,10f);label("编辑课程",81f,162f,12f,accent)}
            }
            2 -> {
                panel(52f,78f,176f,38f);label("第一周周一",62f,101f)
                panel(52f,125f,176f,38f);label("第 1 节  08:30–09:15",62f,148f)
                panel(52f,172f,176f,45f);label("上课提醒",62f,198f)
                panel(181f,184f,35f,19f,if(reminder)accent else muted)
                drawCircle(Color.White,7f,Offset(if(reminder)206f else 191f,193.5f))
                label(if(reminder) "提前 5 分钟提醒" else "提醒已关闭",62f,237f,10f,accent)
            }
            3 -> {
                panel(52f,83f,176f,74f);label("最近一次保存",62f,108f);label(if(p>.76f)"刚刚 · 同步完成 ✓" else "今天 08:15",62f,135f,11f,accent)
                label("已有课表可离线查看",61f,190f)
                button(if(p in .34f.. .75f) "正在同步…" else if(p>.76f)"已保存新课程 ✓" else "手动同步")
            }
            4 -> {
                panel(52f,81f,176f,96f);label(if(warm)"课表备份与恢复" else "CSV / ICS / HTML",63f,108f,12f)
                label(if(warm)"创建完整备份" else "导出当前课表",63f,139f)
                button(if(p>.70f)"文件已导出 ✓" else if(warm)"创建备份" else "导出课表")
                if(p>.7f){panel(63f,182f,155f,44f,accent.copy(alpha=.14f));label(if(warm)"课表备份.sleepdown" else "我的课表.ics",73f,209f,10f,accent)}
            }
            else -> {
                for(i in 0..2)panel(52f,83f+i*48f,176f,37f)
                label("外观与动效",63f,107f);label("检查更新",63f,155f);label("使用指南",63f,203f)
                button("开始校园日常")
            }
        }
        panel(116f,289f,48f,3f,ink.copy(alpha=.3f))
    }
    if(finger && p<.92f) {
        val touch = Color(0xFF3281FF)
        val target=when(page){1->Offset(102f,104f);2->Offset(202f,194f);5->Offset(176f,101f);else->Offset(153f,257f)}
        val arrive=ramp(.05f,.25f,p);val at=map(target.x+42f*(1-arrive),target.y-44f*(1-arrive))
        val press=ramp(.24f,.28f,p)*(1-ramp(.31f,.39f,p));val shown=ramp(0f,.10f,p)*(1-ramp(.43f,.52f,p))
        if(shown>0f){drawCircle(touch.copy(alpha=.18f*press),13.dp.toPx(),at);drawCircle(touch.copy(alpha=shown),5.dp.toPx(),at)}
        val ring=ramp(.31f,.46f,p)
        if(ring>0f&&ring<1f)drawCircle(touch.copy(alpha=(1-ring)*.5f),(6f+12f*ring).dp.toPx(),map(target.x,target.y),style=Stroke(1.3.dp.toPx()))
    }
}
