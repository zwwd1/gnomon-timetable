package com.xiaomanjun.sleepdownschedule.core.ui.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.xiaomanjun.sleepdownschedule.R
import kotlinx.coroutines.flow.collectLatest

internal val LocalIconMotion = staticCompositionLocalOf { true }
internal val LocalGlobalIconColor = staticCompositionLocalOf { Color.Unspecified }

@Composable
internal fun Modifier.iconPressMotion(interactions: InteractionSource, iconRes: Int): Modifier {
    val enabled = LocalIconMotion.current && LocalSleepDownMotionEnabled.current
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interactions, enabled) {
        scale.snapTo(1f)
        if (enabled) interactions.interactions.collectLatest { event ->
            when (event) {
                is PressInteraction.Press -> scale.animateTo(.88f, spring(1f, 650f))
                is PressInteraction.Release, is PressInteraction.Cancel -> scale.animateTo(1f, spring(.58f, 440f))
                else -> Unit
            }
        }
    }
    return if (enabled) graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        val press = (1f - scale.value) / .12f
        rotationZ = press * when (iconRes) {
            R.drawable.ic_live_dot -> 15f
            R.drawable.ic_tune, R.drawable.ic_settings -> 22f
            R.drawable.ic_material_backup, R.drawable.ic_history -> -9f
            else -> -5f
        }
    } else this
}
