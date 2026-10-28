package cn.scvtc.campus.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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

/** A read-only example of the actual application course card; never connected to saved courses. */
@Composable
internal fun GuideCourseScene(clock: Animatable<Float, *>, reduced: Boolean, modifier: Modifier) {
    val phase by remember(clock) { derivedStateOf {
        if (clock.value < .24f) 0 else if (clock.value < .72f) 1 else 2
    } }
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier.fillMaxWidth().height(250.dp).clipToBounds()
        .clearAndSetSemantics { contentDescription = "示例：点课程查看详情，关闭后长按课程进入编辑。不会修改实际课表。" }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }) {
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Text("第 9 周 · 周三", fontSize = 13.sp, color = ink, fontWeight = FontWeight.Medium)
            Text("实际课程卡片 · 示例数据", fontSize = 10.sp, color = muted, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
            GuideExampleCourse(Modifier.fillMaxWidth().height(125.dp).graphicsLayer {
                val p = clock.value
                val press = if (p in .18f.. .24f) 1f - (p - .18f) / .06f else if (p in .78f.. .92f) 1f else 0f
                scaleX = 1f - .018f * press.coerceIn(0f, 1f); scaleY = scaleX
            })
            Text("08:30–09:15 · 第 1 节", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 13.dp))
        }
        if (phase == 1) Surface(Modifier.matchParentSize().padding(14.dp).graphicsLayer {
            val p = clock.value
            val show = ((p - .24f) / .10f).coerceIn(0f, 1f) * ((.72f - p) / .07f).coerceIn(0f, 1f)
            alpha = show; scaleX = .94f + .06f * show; scaleY = scaleX
        }, shape = RoundedCornerShape(24.dp), tonalElevation = 3.dp) {
            Column(Modifier.padding(22.dp)) {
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
        if (phase == 2) Surface(Modifier.align(Alignment.BottomCenter).padding(20.dp).fillMaxWidth().graphicsLayer {
            val show = ((clock.value - .91f) / .06f).coerceIn(0f, 1f)
            alpha = show; translationY = (1f - show) * 16.dp.toPx()
        }, shape = RoundedCornerShape(20.dp), shadowElevation = 4.dp) {
            Column(Modifier.padding(18.dp)) {
                Text("编辑课程", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text("长按课程，出现快捷操作", fontSize = 12.sp, color = muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (!reduced) Canvas(Modifier.matchParentSize()) {
            val p = clock.value
            val first = p < .34f
            val close = p in .55f.. .68f
            val hold = p in .73f.. .95f
            if (first || close || hold) {
                val approach = when {
                    first -> ((p - .04f) / .12f).coerceIn(0f, 1f)
                    close -> ((p - .55f) / .06f).coerceIn(0f, 1f)
                    else -> ((p - .73f) / .05f).coerceIn(0f, 1f)
                }
                val target = if (close) Offset(size.width - 45.dp.toPx(), 51.dp.toPx()) else Offset(size.width * .5f, 112.dp.toPx())
                val at = target + Offset(26.dp.toPx(), -20.dp.toPx()) * (1f - approach)
                val visible = if (first) ((.34f - p) / .08f).coerceIn(0f,1f) else if (close) ((.68f-p)/.04f).coerceIn(0f,1f) else ((.95f-p)/.03f).coerceIn(0f,1f)
                drawCircle(Color(0xFF3281FF).copy(alpha = visible * .13f), 12.dp.toPx(), at)
                drawCircle(Color(0xFF3281FF).copy(alpha = visible), 5.dp.toPx(), at)
                if (hold && p > .80f) drawArc(Color(0xFF3281FF).copy(alpha = visible * .6f), -90f,
                    ((p - .80f) / .12f).coerceIn(0f,1f) * 360f, false,
                    at - Offset(10.dp.toPx(),10.dp.toPx()), androidx.compose.ui.geometry.Size(20.dp.toPx(),20.dp.toPx()), style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}
