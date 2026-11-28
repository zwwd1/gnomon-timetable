package com.xiaomanjun.sleepdownschedule.feature.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.scvtc.campus.LocalAppExperience
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.core.performance.rememberHomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.feature.home.day.homeForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalCourseCardColorAssignments
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardColorKey
import com.xiaomanjun.sleepdownschedule.model.courseCardBlurMaximum

@Composable
internal fun TimetableAppearancePreview(state: AppState, week: Int) {
    val config = state.config
    val options = LocalAppExperience.current
    val images by rememberHomeWallpaperImages(config)
    val wallpaper = images.blurredSource ?: images.reducedSource ?: images.source
    val image = remember(wallpaper) { wallpaper?.asImageBitmap() }
    val base = MaterialTheme.colorScheme.surface
    val accent = MaterialTheme.colorScheme.primary
    val foreground = homeForegroundColor(config)
    val assignments = LocalCourseCardColorAssignments.current
    val periods = remember(state.periods) { state.periods.map { it.periodIndex }.distinct().sorted() }
    val rows = periods.size.coerceAtLeast(1)
    val visible = remember(state.courses, week) { state.courses.filter { week in it.weeks && it.weekday in 1..7 } }
    val textMeasurer = rememberTextMeasurer()
    Box(Modifier.fillMaxWidth().height(166.dp).clip(RoundedCornerShape(21.dp))
        .background(base).semantics { contentDescription = "第 ${week} 周课表外观预览" }) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Canvas(Modifier.fillMaxSize()) {
            if (image != null) drawRect(Color.Black.copy(alpha = 1f - config.wallpaperBrightness.coerceIn(.35f, 1f)))
            val top = 19.dp.toPx()
            val column = size.width / 7f
            val row = (size.height - top) / rows
            val headerColor = foreground
            for (day in 0..6) {
                if (day > 0) drawLine(headerColor.copy(alpha = .12f), Offset(day * column, top), Offset(day * column, size.height))
                drawText(textMeasurer, "一二三四五六日"[day].toString(),
                    topLeft = Offset(day * column + column * .42f, 3.dp.toPx()),
                    style = TextStyle(color = headerColor, fontSize = 8.sp))
            }
            if (options.showBreakDividers) {
                listOf(4, 8).filter { it < rows }.forEach { index ->
                    val y = top + row * index
                    drawLine(headerColor.copy(alpha = .38f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
            }
            val gap = 1.5.dp.toPx()
            visible.forEach { course ->
                val start = course.periods.map(periods::indexOf).filter { it >= 0 }.minOrNull() ?: return@forEach
                val end = course.periods.map(periods::indexOf).maxOrNull() ?: start
                val x = (course.weekday - 1) * column + gap
                val y = top + start * row + gap
                val cellSize = Size((column - gap * 2).coerceAtLeast(1f), ((end - start + 1) * row - gap * 2).coerceAtLeast(1f))
                val tint = Color(course.customColorArgb ?: assignments[courseCardColorKey(course)] ?: config.cardColorArgb)
                val diffusion = (config.courseCardBlur / courseCardBlurMaximum(config.courseCardGlassEnabled)).coerceIn(0f, 1f)
                val alpha = config.cardAlpha.coerceIn(0f, 1f) * if (image == null) .93f else (.54f + .24f * diffusion)
                val corner = CornerRadius((2f + config.weekCardCornerProgress * 4f).dp.toPx())
                val refraction = config.courseCardRefractionStrength.coerceIn(0f, 1f)
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(tint.copy(alpha = alpha * (1f - refraction * .22f)), tint.copy(alpha = alpha)),
                        startY = y, endY = y + cellSize.height),
                    topLeft = Offset(x, y), size = cellSize, cornerRadius = corner
                )
                if (config.courseCardGlassEnabled) drawRoundRect(Color.White.copy(alpha = .15f + refraction * .22f),
                    topLeft = Offset(x, y), size = cellSize, cornerRadius = corner, style = Stroke(.55.dp.toPx()))
                val label = listOfNotNull(course.name, course.teacher?.takeIf { options.showTeacher },
                    course.location?.takeIf { options.showLocation }).joinToString("\n")
                val font = (6.3f * config.courseCardFontScale.coerceIn(.75f, 1.6f)).sp
                val estimatedUnderlay = if (image != null) {
                    if (foreground.luminance() < .45f) Color(0xFFDFE5EB) else Color(0xFF24252A)
                } else base
                val ink = if (tint.copy(alpha = alpha).compositeOver(estimatedUnderlay).luminance() > .179f) {
                    Color(0xFF171F30)
                } else Color.White
                val padding = 2.dp.toPx()
                val layout = textMeasurer.measure(label, TextStyle(color = ink, fontSize = font),
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = (cellSize.width - padding * 2).toInt().coerceAtLeast(1),
                        maxHeight = (cellSize.height - padding).toInt().coerceAtLeast(1)))
                drawText(layout, topLeft = Offset(x + padding, y + padding))
            }
            drawLine(accent.copy(alpha = .34f), Offset(0f, top), Offset(size.width, top))
        }
    }
}
