package com.xiaomanjun.sleepdownschedule.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.app.config.SleepDownRemoteConfig
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalSleepDownMotionEnabled
import com.xiaomanjun.sleepdownschedule.domain.schedule.coursesForDate
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun ClassEndSparkles(state: AppState, enabled: Boolean) {
    val remote = SleepDownRemoteConfig.publicConfig.collectAsStateWithLifecycle().value
    val foreground = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState().value
        .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    if (!enabled || !foreground || !state.loaded || !remote.switches.fireworks || !LocalSleepDownMotionEnabled.current) return
    val progress = remember { Animatable(1f) }
    val colors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onSurface)
    LaunchedEffect(state.config, state.courses, state.periods) {
        while (true) {
            val now = LocalDateTime.now()
            val date = now.toLocalDate()
            val end = coursesForDate(state, date).mapNotNull { course ->
                val raw = course.customEndTime ?: state.periods.filter { it.periodIndex in course.periods }
                    .maxByOrNull { it.periodIndex }?.endTime
                raw?.let { runCatching { date.atTime(LocalTime.parse(it)) }.getOrNull() }
            }.filter { it > now }.minOrNull()
            val next = end ?: date.plusDays(1).atStartOfDay()
            delay(Duration.between(now, next).toMillis().coerceAtLeast(1))
            if (end != null && Duration.between(end, LocalDateTime.now()).toMillis() in 0..2500) {
                progress.snapTo(0f)
                progress.animateTo(1f, tween(700))
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val phase = progress.value
        if (phase >= 1f) return@Canvas
        val origin = Offset(size.width * .5f, size.height * .44f)
        for (index in 0 until 18) {
            val angle = index * (Math.PI * 2 / 18)
            val distance = size.minDimension * (.09f + (index % 3) * .025f) * phase
            drawCircle(
                colors[index % colors.size].copy(alpha = (1f - phase) * .8f),
                radius = (2f + (index % 3)) * (1f - phase * .65f),
                center = origin + Offset(cos(angle).toFloat() * distance, sin(angle).toFloat() * distance)
            )
        }
    }
}
