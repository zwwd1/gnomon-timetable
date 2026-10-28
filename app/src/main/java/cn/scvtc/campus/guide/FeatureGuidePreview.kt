package cn.scvtc.campus.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

/** A preview only ticks while at least half of it is visible in the resumed window. */
@Composable
private fun rememberPreviewVisibility(): Pair<Boolean, (androidx.compose.ui.layout.LayoutCoordinates) -> Unit> {
    var visible by remember { mutableStateOf(false) }
    val life = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(life) { mutableStateOf(life.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(life) {
        val observer = LifecycleEventObserver { _, _ -> resumed = life.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        life.addObserver(observer); onDispose { life.removeObserver(observer) }
    }
    val bounds: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = remember {
        { coords ->
            val b = coords.boundsInWindow()
            val root = coords.findRootCoordinates().boundsInWindow()
            visible = b.height > 0 && b.width > 0 && b.intersect(root).height >= coords.size.height * .5f
        }
    }
    return (visible && resumed) to bounds
}

@Composable
fun FeatureCoursePreview(modifier: Modifier = Modifier, reduceMotion: Boolean = !android.animation.ValueAnimator.areAnimatorsEnabled()) {
    val (active, bounds) = rememberPreviewVisibility()
    Surface(modifier.fillMaxWidth().onGloballyPositioned(bounds), shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f)) {
        GuideCourseScene(active, reduceMotion, Modifier)
    }
}

@Composable
fun FeatureBellPreview(start: String, end: String, modifier: Modifier = Modifier,
    reduceMotion: Boolean = !android.animation.ValueAnimator.areAnimatorsEnabled()) {
    val (active, bounds) = rememberPreviewVisibility()
    val clock = remember { Animatable(0f) }
    LaunchedEffect(active, reduceMotion) {
        if (reduceMotion) clock.snapTo(1f)
        else if (active) while (true) {
            clock.snapTo(0f); clock.animateTo(1f, tween(1800)); delay(850)
        }
    }
    val currentStart = start.ifBlank { "待设置" }
    val currentEnd = end.ifBlank { "待设置" }
    val accent = MaterialTheme.colorScheme.primary
    Surface(modifier.fillMaxWidth().onGloballyPositioned(bounds), shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f)) {
        Box {
            Column(Modifier.fillMaxWidth().padding(22.dp)) {
                Text("作息预览", fontSize = 14.sp)
                Spacer(Modifier.height(20.dp))
                Text("第 1 节", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text(currentStart + " — " + currentEnd, fontSize = 27.sp, modifier = Modifier.padding(top = 6.dp))
                Text("修改下方节次时间，这里立即更新", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp))
            }
            Canvas(Modifier.matchParentSize()) {
                if (!reduceMotion) {
                    val p = clock.value
                    val alpha = ((p / .15f).coerceIn(0f,1f) * ((1f-p)/.2f).coerceIn(0f,1f))
                    val x = size.width * (.25f + .5f * p)
                    drawCircle(accent.copy(alpha = .12f*alpha), 12.dp.toPx(), Offset(x, size.height-17.dp.toPx()))
                    drawCircle(accent.copy(alpha = alpha), 4.dp.toPx(), Offset(x, size.height-17.dp.toPx()))
                }
            }
        }
    }
}
