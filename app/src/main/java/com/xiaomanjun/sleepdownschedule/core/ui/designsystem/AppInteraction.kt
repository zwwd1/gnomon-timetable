package com.xiaomanjun.sleepdownschedule.core.ui.designsystem

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import cn.scvtc.campus.LocalAppExperience
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun View.appHaptic(effect: Int) {
    performHapticFeedback(effect, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
}

@Composable
internal fun ProvideAppHaptics(enabled: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    val enabledState = rememberUpdatedState(enabled)
    val feedback = remember(view) {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                if (!enabledState.value) return
                val effect = when (hapticFeedbackType) {
                    HapticFeedbackType.SegmentTick, HapticFeedbackType.SegmentFrequentTick -> HapticFeedbackConstants.CLOCK_TICK
                    HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff, HapticFeedbackType.ContextClick ->
                        HapticFeedbackConstants.CONTEXT_CLICK
                    HapticFeedbackType.LongPress -> HapticFeedbackConstants.LONG_PRESS
                    HapticFeedbackType.Confirm -> HapticFeedbackConstants.CONFIRM
                    HapticFeedbackType.Reject -> HapticFeedbackConstants.REJECT
                    else -> HapticFeedbackConstants.KEYBOARD_TAP
                }
                view.appHaptic(effect)
            }
        }
    }
    CompositionLocalProvider(LocalHapticFeedback provides feedback, content = content)
}

@Composable
internal fun predictiveOverlayBack(active: Boolean, onDismiss: () -> Unit): Modifier {
    val animated = LocalAppExperience.current.predictiveBack && LocalSleepDownMotionEnabled.current
    val action = rememberUpdatedState(onDismiss)
    val progress = remember { Animatable(0f) }
    val side = remember { androidx.compose.runtime.mutableIntStateOf(1) }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = active && !animated) { action.value() }
    PredictiveBackHandler(enabled = active && animated) { events ->
        try {
            events.collect { event ->
                side.intValue = if (event.swipeEdge == BackEventCompat.EDGE_RIGHT) -1 else 1
                progress.snapTo(event.progress.coerceIn(0f, 1f))
            }
            action.value()
        } catch (cancelled: CancellationException) {
            scope.launch { progress.animateTo(0f, SleepDownMotion.surface(true)) }
            throw cancelled
        }
    }
    androidx.compose.runtime.LaunchedEffect(active, animated) {
        if (!animated) progress.snapTo(0f)
        else if (!active && progress.value > 0f) progress.animateTo(0f, SleepDownMotion.surface(true))
    }
    return Modifier.graphicsLayer {
        val completion = if (animated) progress.value else 0f
        scaleX = 1f - .08f * completion
        scaleY = scaleX
        translationX = side.intValue * 18f * density * completion
    }
}
