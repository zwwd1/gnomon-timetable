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
import androidx.compose.ui.graphics.luminance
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
        GuideScenePlayer(1, true, MaterialTheme.colorScheme.surface.luminance()<.5f, active, reduceMotion, onStep={})
    }
}

@Composable
fun FeatureBellPreview(start: String, end: String, modifier: Modifier = Modifier,
    reduceMotion: Boolean = !android.animation.ValueAnimator.areAnimatorsEnabled()) {
    val (active, bounds) = rememberPreviewVisibility()
    Surface(modifier.fillMaxWidth().onGloballyPositioned(bounds), shape=RoundedCornerShape(28.dp),
        color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.45f)) {
        Column {
            GuideScenePlayer(2, true, MaterialTheme.colorScheme.surface.luminance()<.5f, active, reduceMotion,
                look=currentGuideSceneLook().copy(start=start,end=end),onStep={})
            Text("当前第 1 节："+start.ifBlank{"待设置"}+" — "+end.ifBlank{"待设置"},
                fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(14.dp))
        }
    }
}
