package com.xiaomanjun.sleepdownschedule.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.xiaomanjun.sleepdownschedule.glass.LocalGlassCoordinatesFrozen
import com.xiaomanjun.sleepdownschedule.glass.LocalGlassSampleRecordKey
import kotlin.math.min

private val SwitchPageSpring = spring<Float>(dampingRatio = 1f, stiffness = 620f, visibilityThreshold = 0.0015f)

internal enum class HomeSwitchClip { None, Page, TopBar }

/** A single position keeps the page, its background and text on the same frame. */
@Stable
internal class HomeSwitchMotion(initialSecondary: Boolean, private val target: State<Boolean>) {
    private val page = Animatable(if (initialSecondary) 1f else 0f)
    // Animatable resets velocity on cancellation. Keep the last frame for a continuous reversal.
    private var pageVelocity = 0f
    private var settledSecondary by mutableStateOf(initialSecondary)
    private var running by mutableStateOf(false)
    val progress: Float get() = page.value.coerceIn(0f, 1f)
    val moving: Boolean get() = running || settledSecondary != target.value

    val cornerFraction: Float by derivedStateOf {
        val distance = min(progress, 1f - progress)
        val fraction = (distance / 0.06f).coerceIn(0f, 1f)
        fraction * fraction * (3f - 2f * fraction)
    }

    fun retains(secondary: Boolean): Boolean = moving || settledSecondary == secondary

    suspend fun animateTo(secondary: Boolean) {
        val destination = if (secondary) 1f else 0f
        if (page.value == destination && pageVelocity == 0f) {
            settledSecondary = secondary
            running = false
            return
        }
        running = true
        // Keep both panes mounted if the effect is cancelled for a reversal.
        page.animateTo(destination, animationSpec = SwitchPageSpring, initialVelocity = pageVelocity) {
            pageVelocity = velocity
        }
        pageVelocity = 0f
        settledSecondary = secondary
        running = false
    }
}

@Composable
internal fun rememberHomeSwitchMotion(secondary: Boolean, label: String): HomeSwitchMotion {
    val target = rememberUpdatedState(secondary)
    val motion = remember(label) { HomeSwitchMotion(secondary, target) }
    LaunchedEffect(motion, secondary) { motion.animateTo(secondary) }
    return motion
}

@Composable
internal fun Modifier.homeSwitchLayer(
    motion: HomeSwitchMotion,
    secondary: Boolean,
    pageClip: HomeSwitchClip = HomeSwitchClip.None
): Modifier {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    return graphicsLayer {
        translationX = direction * size.width * ((if (secondary) 1f else 0f) - motion.progress)
        clip = pageClip != HomeSwitchClip.None && motion.moving
        shape = if (clip) {
            val radius = 32.dp * motion.cornerFraction
            val bottom = if (pageClip == HomeSwitchClip.TopBar) 0.dp else radius
            RoundedCornerShape(topStart = radius, topEnd = radius, bottomEnd = bottom, bottomStart = bottom)
        } else RectangleShape
    }
}

@Composable
internal fun HomeSwitchPane(
    motion: HomeSwitchMotion,
    secondary: Boolean,
    modifier: Modifier = Modifier,
    pageClip: HomeSwitchClip = HomeSwitchClip.None,
    retainContent: Boolean = false,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    val visible = motion.retains(secondary)
    // Keep expensive timetable composition ready after the first idle interval. Hidden pages
    // do not draw, sample glass, tick their minute clocks or publish accessibility content.
    var warmed by remember { mutableStateOf(false) }
    LaunchedEffect(retainContent, motion.moving) {
        if (retainContent && !motion.moving && !warmed) {
            delay(200)
            warmed = true
        }
    }
    if (!visible && !(retainContent && warmed)) return
    val inputModifier = if (motion.moving && visible) {
        Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }
    } else Modifier
    Box(
        modifier.drawWithContent { if (visible) drawContent() }
            .layout { measurable, constraints ->
                val child = measurable.measure(constraints)
                layout(child.width, child.height) { if (visible) child.placeRelative(0, 0) }
            }
            .homeSwitchLayer(motion, secondary, pageClip).then(inputModifier),
        contentAlignment = contentAlignment
    ) {
        val parentFrozen = LocalGlassCoordinatesFrozen.current
        val parentKey = LocalGlassSampleRecordKey.current
        val hiddenKey = remember { Any() }
        val frozen = remember(visible, parentFrozen) { { !visible || parentFrozen() } }
        val sampleKey = remember(visible, parentKey) { { if (visible) parentKey() else hiddenKey } }
        CompositionLocalProvider(
            LocalHomePaneVisible provides (LocalHomePaneVisible.current && visible),
            LocalGlassCoordinatesFrozen provides frozen,
            LocalGlassSampleRecordKey provides sampleKey,
            LocalHomeBackgroundFrozen provides (LocalHomeBackgroundFrozen.current || !visible),
            LocalHomeTextContrastFrozen provides (LocalHomeTextContrastFrozen.current || !visible)
        ) { content() }
    }
}

/** A retained day page must not leak neighbouring cards through the outer page's rebound. */
@Composable
internal fun HomeDayPageDrawingScope(pager: PagerState, page: Int, content: @Composable () -> Unit) {
    val homeSwitching = LocalHomeTextContrastFrozen.current
    val visible by remember(pager, page, homeSwitching) {
        derivedStateOf {
            if (homeSwitching) page == pager.settledPage else {
                val position = pager.currentPage + pager.currentPageOffsetFraction
                page > position - 1f && page < position + 1f
            }
        }
    }
    val parentFrozen = LocalGlassCoordinatesFrozen.current
    val parentKey = LocalGlassSampleRecordKey.current
    val hiddenKey = remember(page) { Any() }
    val frozen = remember(visible, parentFrozen) { { !visible || parentFrozen() } }
    val key = remember(visible, parentKey, pager) {
        derivedStateOf {
            if (visible) Pair(parentKey(), pager.currentPage + pager.currentPageOffsetFraction) else hiddenKey
        }
    }
    val sampleKey = remember(key) { { key.value } }
    CompositionLocalProvider(
        LocalGlassCoordinatesFrozen provides frozen,
        LocalGlassSampleRecordKey provides sampleKey,
        LocalHomePaneVisible provides (LocalHomePaneVisible.current && visible),
        LocalHomeBackgroundFrozen provides (LocalHomeBackgroundFrozen.current || !visible),
        LocalHomeTextContrastFrozen provides (homeSwitching || !visible || pager.isScrollInProgress)
    ) {
        Box(Modifier.drawWithContent { if (visible) drawContent() }) { content() }
    }
}
