package cn.scvtc.campus.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

internal object CoursePressFeedbackMotion {
    const val Damping = .82f
    const val Stiffness = 420f
    const val Amplitude = .025f
    fun spring() = androidx.compose.animation.core.spring<Float>(Damping, Stiffness)
}

/** Observe contact without consuming it: scrolling, long press and drag retain their owners. */
@Composable
internal fun Modifier.coursePressFeedback(shape: Shape, enabled: Boolean = true,
    amplitude: Float = CoursePressFeedbackMotion.Amplitude, highlight: Float = .35f,
    scaleEnabled: Boolean = true, reduced: Boolean = !android.animation.ValueAnimator.areAnimatorsEnabled(),
    animationSpec: SpringSpec<Float> = CoursePressFeedbackMotion.spring()): Modifier {
    var down by remember { mutableStateOf(false) }
    var point by remember { mutableStateOf(Offset.Unspecified) }
    val progress = remember { Animatable(0f) }
    val spec = remember(animationSpec.dampingRatio, animationSpec.stiffness) { animationSpec }
    LaunchedEffect(down, reduced, spec) {
        if (reduced) progress.snapTo(0f)
        else progress.animateTo(if (down) 1f else 0f, spec)
    }
    return this.then(if (scaleEnabled) Modifier.graphicsLayer {
        val factor = 1f - amplitude.coerceIn(0f,.08f) * progress.value
        scaleX = factor; scaleY = factor
    } else Modifier).drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val at = point.takeIf { it.isSpecified } ?: Offset(size.width/2,size.height/2)
        val shine = Brush.radialGradient(listOf(Color.White.copy(alpha=.65f),Color.Transparent),
            center=at,radius=size.maxDimension.coerceAtLeast(1f)*1.2f)
        onDrawWithContent {
            drawContent()
            val p=progress.value.coerceIn(0f,1f)
            if(p>.001f) {
                clipPath(path) { drawRect(shine,alpha=p*highlight.coerceIn(0f,.8f)) }
                drawPath(path,Color.White.copy(alpha=.55f*p),style=Stroke(.8.dp.toPx()))
            }
        }
    }.pointerInput(enabled,reduced) {
        if(!enabled || reduced) return@pointerInput
        awaitEachGesture {
            val contact=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
            point=contact.position;down=true
            try {
                while(true) {
                    val event=awaitPointerEvent(PointerEventPass.Final)
                    val current=event.changes.firstOrNull{it.id==contact.id} ?: break
                    if(!current.pressed) break
                    if((current.position-contact.position).getDistance()>viewConfiguration.touchSlop) down=false
                }
            } finally { down=false }
        }
    }
}
