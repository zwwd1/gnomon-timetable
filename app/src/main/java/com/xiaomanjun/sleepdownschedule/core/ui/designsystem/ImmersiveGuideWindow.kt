package com.xiaomanjun.sleepdownschedule.core.ui.designsystem

import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

/** Full-window host for an immersive guide; it owns no backdrop sampling layer. */
@Composable
fun ImmersiveGuideWindow(onDismiss: () -> Unit, lightSystemBars: Boolean? = null, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
        securePolicy = com.xiaomanjun.sleepdownschedule.app.config.secureDialogPolicy()
    )) {
        val view = LocalView.current
        val surface = MaterialTheme.colorScheme.surface
        val lightBars = lightSystemBars ?: (surface.luminance() >= .5f)
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                window.setBackgroundDrawable(ColorDrawable(surface.toArgb()))
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = surface, content = content)
    }
}
