package com.xiaomanjun.sleepdownschedule.core.ui.designsystem

import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
internal fun appIconTint(default: Color): Color {
    val global = LocalGlobalIconColor.current
    return if (global.isSpecified && default.isSpecified) global.copy(alpha = default.alpha) else default
}

@Composable
internal fun AppIcon(painter: Painter, contentDescription: String?, modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current) {
    Icon(painter, contentDescription, modifier, appIconTint(tint))
}

@Composable
internal fun AppIcon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current) {
    Icon(imageVector, contentDescription, modifier, appIconTint(tint))
}

@Composable
internal fun AppIcon(bitmap: ImageBitmap, contentDescription: String?, modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current) {
    Icon(bitmap, contentDescription, modifier, appIconTint(tint))
}
