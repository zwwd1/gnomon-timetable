package cn.scvtc.campus.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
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
internal fun rememberGuidePreviewVisibility(): Pair<Boolean, (androidx.compose.ui.layout.LayoutCoordinates) -> Unit> {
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
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    GuideFrostedCard(
        dark = dark,
        modifier = modifier,
        corner = 24.dp,
        contentPadding = PaddingValues(10.dp)
    ) {
        GuideScenePlayer(1, true, dark, true, reduceMotion, onStep = {})
    }
}

@Composable
fun FeatureBellPreview(
    start: String,
    end: String,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = !android.animation.ValueAnimator.areAnimatorsEnabled()
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val palette = guideCanvasColors(dark)
    GuideFrostedCard(
        dark = dark,
        modifier = modifier,
        corner = 24.dp,
        contentPadding = PaddingValues(10.dp)
    ) {
        GuideScenePlayer(
            2, true, dark, true, reduceMotion,
            look = currentGuideSceneLook().copy(start = start, end = end), onStep = {}
        )
        Text(
            "当前第 1 节：" + start.ifBlank { "待设置" } + " — " + end.ifBlank { "待设置" },
            fontSize = 12.5.sp,
            color = palette.muted,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        )
    }
}
