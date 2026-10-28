package cn.scvtc.campus.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Stable
private class CourseDemoMotion {
    val detail = Animatable(0f)
    val menu = Animatable(0f)
    val press = Animatable(0f)
    val finger = Animatable(0f)
    val x = Animatable(.72f)
    val y = Animatable(.24f)
    val ring = Animatable(1f)
    var phase by mutableIntStateOf(0)
    suspend fun reset() {
        detail.snapTo(0f); menu.snapTo(0f); press.snapTo(0f)
        finger.snapTo(0f); ring.snapTo(1f); phase = 0
    }
    suspend fun arrive(tx: Float, ty: Float, duration: Int) = coroutineScope {
        x.snapTo(tx + .08f); y.snapTo(ty - .08f)
        launch { finger.animateTo(1f, tween(100)) }
        launch { x.animateTo(tx, tween(duration, easing = androidx.compose.animation.core.CubicBezierEasing(.16f,.8f,.25f,1f))) }
        launch { y.animateTo(ty, tween(duration, easing = androidx.compose.animation.core.CubicBezierEasing(.3f,.65f,.2f,1f))) }
    }
    suspend fun lift() = coroutineScope {
        ring.snapTo(0f)
        launch { ring.animateTo(1f, tween(450)) }
        launch { finger.animateTo(0f, tween(180)) }
        launch { press.animateTo(0f, tween(150)) }
    }
}

/** Shared by first-run teaching and real feature pages. No course editor or database is invoked. */
@Composable
internal fun GuideCourseScene(active: Boolean, reduced: Boolean, modifier: Modifier, onStep: (Int) -> Unit = {}) {
    val motion = remember { CourseDemoMotion() }
    val life = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(life) { mutableStateOf(life.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(life) {
        val observer = LifecycleEventObserver { _, _ -> resumed = life.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        life.addObserver(observer); onDispose { life.removeObserver(observer) }
    }
    val callback by rememberUpdatedState(onStep)
    LaunchedEffect(motion.phase) { callback(motion.phase) }
    LaunchedEffect(active, resumed, reduced) {
        if (reduced) { motion.reset(); motion.detail.snapTo(1f); motion.phase = 1 }
        else if (active && resumed) while (true) {
            motion.reset()
            delay(180)
            motion.arrive(.5f, .44f, 360)
            motion.press.animateTo(1f, tween(90))
            motion.phase = 1
            coroutineScope {
                launch { motion.detail.animateTo(1f, guideCourseMotionSpec()) }
                launch { motion.lift() }
            }
            delay(650)
            motion.arrive(.86f, .20f, 260)
            motion.press.animateTo(1f, tween(80))
            coroutineScope {
                launch { motion.detail.animateTo(0f, guideCourseMotionSpec()) }
                launch { motion.lift() }
            }
            delay(160)
            motion.phase = 2
            motion.arrive(.5f, .44f, 260)
            motion.press.animateTo(1f, tween(110))
            delay(420)
            coroutineScope {
                launch { motion.menu.animateTo(1f, guideCourseMotionSpec()) }
                launch { motion.lift() }
            }
            delay(750)
            motion.menu.animateTo(0f, tween(180))
            delay(180)
        }
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val detailVisible by remember { derivedStateOf { motion.detail.value > .001f } }
    val menuVisible by remember { derivedStateOf { motion.menu.value > .001f } }
    Box(modifier.fillMaxWidth().height(250.dp).clipToBounds()
        .clearAndSetSemantics { contentDescription = "示例：点课程查看详情，关闭后长按课程进入编辑。不会修改实际课表。" }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }) {
        Column(Modifier.fillMaxSize().padding(20.dp).graphicsLayer {
            val open = motion.detail.value.coerceIn(0f, 1f)
            alpha = 1f - .35f * open
            scaleX = 1f - .025f * open; scaleY = scaleX
        }) {
            Text("第 9 周 · 周三", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text("课程操作 · 示例数据", fontSize = 10.sp, color = muted, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
            GuideExampleCourse(Modifier.fillMaxWidth().height(125.dp).graphicsLayer {
                scaleX = 1f - .025f * motion.press.value; scaleY = scaleX
            })
            Text("08:30–09:15 · 第 1 节", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 13.dp))
        }
        if (detailVisible) Surface(Modifier.matchParentSize().padding(14.dp).graphicsLayer {
            val p = motion.detail.value
            alpha = (p * 4f).coerceIn(0f,1f)
            scaleX = .94f + .06f * p
            scaleY = .58f + .42f * p
            translationY = (1f - p) * 16.dp.toPx()
        }, shape = RoundedCornerShape(24.dp), tonalElevation = 3.dp) {
            Column(Modifier.padding(22.dp).graphicsLayer { alpha = ((motion.detail.value - .35f) / .65f).coerceIn(0f,1f) }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("高等数学", fontSize = 21.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("×", fontSize = 23.sp, color = muted)
                }
                Spacer(Modifier.height(20.dp))
                Text("08:30–09:15 · 第 1 节", fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                Text("示例教师   ·   教学楼 A203", fontSize = 14.sp, color = muted)
                Text("点课程看详情，核对时间和教室", fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 24.dp))
            }
        }
        if (menuVisible) Surface(Modifier.align(Alignment.BottomCenter).padding(20.dp).fillMaxWidth().graphicsLayer {
            val p = motion.menu.value
            alpha = p.coerceIn(0f,1f); translationY = (1f - p) * 28.dp.toPx()
            scaleX = .94f + .06f * p; scaleY = scaleX
        }, shape = RoundedCornerShape(20.dp), shadowElevation = 4.dp) {
            Column(Modifier.padding(18.dp)) {
                Text("编辑课程", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text("长按课程，出现快捷操作", fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (!reduced) Canvas(Modifier.matchParentSize()) {
            val at = Offset(size.width * motion.x.value, size.height * motion.y.value)
            val alpha = motion.finger.value
            val r = 5.dp.toPx()
            drawCircle(Color(0xFF3281FF).copy(alpha = alpha * .18f * motion.press.value), r * 2.5f, at)
            drawCircle(Color(0xFF3281FF).copy(alpha = alpha), r * (1f - .12f * motion.press.value), at)
            val ring = motion.ring.value
            if (ring < 1f) drawCircle(Color(0xFF3281FF).copy(alpha = .45f * (1f-ring)),
                r * (1.2f + 2.5f * ring), at, style = Stroke(1.2.dp.toPx()))
        }
    }
}
