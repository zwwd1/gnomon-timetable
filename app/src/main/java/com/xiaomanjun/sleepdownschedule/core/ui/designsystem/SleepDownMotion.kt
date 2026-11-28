package com.xiaomanjun.sleepdownschedule.core.ui.designsystem

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

internal val LocalSystemAnimationsEnabled = compositionLocalOf { true }
internal val LocalSleepDownMotionEnabled = compositionLocalOf { true }

internal object SleepDownMotion {
    const val PressedScale = 0.97f

    fun <T> control(enabled: Boolean): FiniteAnimationSpec<T> =
        if (enabled) spring(dampingRatio = 0.90f, stiffness = 560f) else snap()

    fun <T> surface(enabled: Boolean): FiniteAnimationSpec<T> =
        if (enabled) spring(dampingRatio = 0.94f, stiffness = 420f) else snap()

    fun dockPosition(response: Float): FiniteAnimationSpec<Float> =
        spring(dampingRatio = 1f, stiffness = 850f * response, visibilityThreshold = 0.001f)
}

@Composable
internal fun rememberSystemAnimationsEnabled(): Boolean {
    val resolver = LocalContext.current.applicationContext.contentResolver
    var enabled by remember(resolver) { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled = ValueAnimator.areAnimatorsEnabled()
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer
        )
        enabled = ValueAnimator.areAnimatorsEnabled()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return enabled
}

@Composable
internal fun Modifier.sleepDownPressFeedback(interactionSource: InteractionSource): Modifier {
    val motionEnabled = LocalSleepDownMotionEnabled.current
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && motionEnabled) SleepDownMotion.PressedScale else 1f,
        animationSpec = SleepDownMotion.control(motionEnabled),
        label = "按压反馈"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
