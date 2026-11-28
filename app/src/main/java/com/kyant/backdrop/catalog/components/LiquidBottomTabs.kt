// Based on Kyant0/AndroidLiquidGlass catalog components, Apache-2.0.
// Modified for SleepDown-Schedule.
package com.kyant.backdrop.catalog.components

import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalSleepDownMotionEnabled

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.lerp as lerpColor
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.utils.DampedDragAnimation
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.GlassEffectFrame
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialRole
import com.xiaomanjun.sleepdownschedule.glass.GlassMaterialSpec
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassCombinedBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassSurfaceDescriptor
import com.xiaomanjun.sleepdownschedule.glass.sleepDownGlassSurface
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    containerHeight: Dp = 64f.dp,
    indicatorHeight: Dp = 56f.dp,
    horizontalPadding: Dp = 4f.dp,
    blurRadius: Dp = 8f.dp,
    containerAlpha: Float = 0.4f,
    lensHeight: Dp = 34f.dp,
    lensAmount: Dp = 40f.dp,
    indicatorWidthOverflow: Dp = 0.dp,
    indicatorHeightOverflow: Dp = 0.dp,
    indicatorLensHeight: Dp? = null,
    indicatorLensAmount: Dp? = null,
    officialHighlightAlpha: Float = 1f,
    officialShadowAlpha: Float = 1f,
    officialInnerShadowAlpha: Float = 1f,
    containerShadowEnabled: Boolean = true,
    indicatorShadowEnabled: Boolean = true,
    indicatorInnerShadowEnabled: Boolean = true,
    pressedContentScale: Float = 1.2f,
    movingAccentContent: Boolean = true,
    chromaticAberrationEnabled: Boolean = false,
    isLightThemeOverride: Boolean? = null,
    lightContainerColor: Color = Color(0xFFFAFAFA),
    lightAccentColor: Color = Color(0xFF0088FF),
    useOfficialGlassParameters: Boolean = false,
    crystalDock: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val appearance = com.xiaomanjun.sleepdownschedule.glass.LocalGlassAppearance.current
    val motionEnabled = LocalSleepDownMotionEnabled.current
    val pressAmount = if (appearance.usesMaterialOverride && appearance.style == com.xiaomanjun.sleepdownschedule.glass.GlassStyle.LIQUID) appearance.current.press else if (appearance.usesMaterialOverride) .25f else 1f
    val isLightTheme = isLightThemeOverride ?: !isSystemInDarkTheme()
    // Theme ownership can change when a dock moves between wallpaper-adaptive Home and the app
    // themed settings page. Keep one Kyant surface alive and crossfade its material after the tab
    // settles; recreating light/dark surfaces at release produces a visible one-frame flash.
    // Keep animated color/blend/progress holders out of composition reads so LiquidBottomTabs
    // updates only draw/layer phases without triggering full tree recompositions per frame.
    val themeBlendState = animateFloatAsState(
        targetValue = if (isLightTheme) 1f else 0f,
        animationSpec = if (motionEnabled) tween(220) else snap(),
        label = "LiquidBottomTabsThemeBlend"
    )
    val animatedContainerAlphaState = animateFloatAsState(
        targetValue = containerAlpha,
        animationSpec = if (motionEnabled) tween(220) else snap(),
        label = "LiquidBottomTabsContainerAlpha"
    )
    val accentColorState = animateColorAsState(
        targetValue = if (isLightTheme || crystalDock) lightAccentColor else Color(0xFF0091FF),
        animationSpec = if (motionEnabled) tween(220) else snap(),
        label = "LiquidBottomTabsAccentColor"
    )

    val tabsBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.ChromeCombined,
        providerId = "liquid-bottom-tabs-accent-content"
    )
    val containerMaterial = remember(
        blurRadius,
        lensHeight,
        lensAmount,
        chromaticAberrationEnabled,
        containerShadowEnabled
    ) {
        GlassMaterialSpec(
            role = GlassMaterialRole.Control,
            blur = blurRadius,
            lensHeight = lensHeight,
            lensAmount = lensAmount,
            surfaceAlpha = 1f,
            borderAlpha = 0f,
            highlightAlpha = 1f,
            shadowAlpha = if (containerShadowEnabled) 1f else 0f,
            innerShadowAlpha = 0f,
            chromaticAberration = chromaticAberrationEnabled,
            depthEffect = false
        )
    }
    val movingAccentMaterial = remember(blurRadius, crystalDock) {
        GlassMaterialSpec.simpleBlur(if (crystalDock) 0.dp else blurRadius).copy(
            highlightAlpha = 0f,
            shadowAlpha = 0f,
            innerShadowAlpha = 0f,
            useVibrancy = false
        )
    }
    val selectedLensHeight = indicatorLensHeight ?: if (useOfficialGlassParameters) 10f.dp else 22f.dp
    val selectedLensAmount = indicatorLensAmount ?: if (useOfficialGlassParameters) 14f.dp else 31f.dp
    val indicatorMaterial = remember(
        selectedLensHeight,
        selectedLensAmount,
        useOfficialGlassParameters,
        officialHighlightAlpha,
        officialShadowAlpha,
        officialInnerShadowAlpha,
        indicatorShadowEnabled,
        indicatorInnerShadowEnabled
    ) {
        GlassMaterialSpec(
            role = GlassMaterialRole.Control,
            blur = 0.dp,
            lensHeight = selectedLensHeight,
            lensAmount = selectedLensAmount,
            surfaceAlpha = if (useOfficialGlassParameters) 0.1f else 0.07f,
            borderAlpha = 0f,
            highlightAlpha = if (useOfficialGlassParameters) officialHighlightAlpha else 0.45f,
            shadowAlpha = if (indicatorShadowEnabled) {
                if (useOfficialGlassParameters) officialShadowAlpha else 1f
            } else {
                0f
            },
            innerShadowAlpha = if (indicatorInnerShadowEnabled) {
                if (useOfficialGlassParameters) officialInnerShadowAlpha else 1f
            } else {
                0f
            },
            chromaticAberration = if (useOfficialGlassParameters) true else chromaticAberrationEnabled,
            depthEffect = false,
            useVibrancy = false
        )
    }
    val containerDescriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "LiquidBottomTabsContainer",
        domain = GlassBackdropDomain.ChromeCombined,
        materialRole = GlassMaterialRole.Control,
        sceneKey = "liquid-bottom-tabs-container"
    )
    val movingAccentDescriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "LiquidBottomTabsMovingAccent",
        domain = GlassBackdropDomain.ChromeCombined,
        materialRole = GlassMaterialRole.Control,
        sceneKey = "liquid-bottom-tabs-moving-accent"
    )
    val indicatorDescriptor = rememberGlassSurfaceDescriptor(
        debugLabel = "LiquidBottomTabsIndicator",
        domain = GlassBackdropDomain.ChromeCombined,
        materialRole = GlassMaterialRole.Control,
        sceneKey = "liquid-bottom-tabs-indicator"
    )

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - horizontalPadding.toPx() * 2f) / tabsCount
        }
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, constraints.maxWidth) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val latestCount = androidx.compose.runtime.rememberUpdatedState(tabsCount)
        val latestTabWidth = androidx.compose.runtime.rememberUpdatedState(tabWidth)
        val latestLtr = androidx.compose.runtime.rememberUpdatedState(isLtr)
        val latestSelection = androidx.compose.runtime.rememberUpdatedState(selectedTabIndex)
        val latestOnSelected = androidx.compose.runtime.rememberUpdatedState(onTabSelected)
        val latestHaptics = androidx.compose.runtime.rememberUpdatedState(LocalHapticFeedback.current)
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember {
            mutableIntStateOf(selectedTabIndex().fastCoerceIn(0, tabsCount - 1))
        }
        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                // A single visible entry has no travel, but velocity normalization
                // still needs a nonzero range. Drag targets remain clamped below.
                valueRange = 0f..(tabsCount - 1).coerceAtLeast(1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val animateRelease = this.motionEnabled
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, latestCount.value - 1)
                    if (currentIndex == targetIndex) animateToValue(targetIndex.toFloat())
                    else currentIndex = targetIndex
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            if (animateRelease) spring(1f, 300f, 0.5f) else snap()
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    val prior = targetValue.fastRoundToInt()
                    val next = (targetValue + dragAmount.x / latestTabWidth.value.coerceAtLeast(1f) *
                        if (latestLtr.value) 1f else -1f).fastCoerceIn(0f, (latestCount.value - 1).toFloat())
                    if (next.fastRoundToInt() != prior) {
                        latestHaptics.value.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    updateValue(
                        next
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }
        androidx.compose.runtime.SideEffect {
            dampedDragAnimation.motionEnabled = motionEnabled
            dampedDragAnimation.positionAnimation = null
            dampedDragAnimation.valueRange = 0f..(tabsCount - 1).coerceAtLeast(1).toFloat()
            dampedDragAnimation.pressedScale = if (crystalDock) 78f / 56f else 1f + (78f / 56f - 1f) * pressAmount
            dampedDragAnimation.responseFactor = if (appearance.usesMaterialOverride) appearance.current.response else 1f
        }
        LaunchedEffect(selectedTabIndex(), tabsCount, motionEnabled) {
            val index = selectedTabIndex().fastCoerceIn(0, tabsCount - 1)
            if (currentIndex != index) {
                currentIndex = index
            } else if (!motionEnabled || abs(dampedDragAnimation.targetValue - index.toFloat()) > 0.01f) {
                dampedDragAnimation.animateToValue(index.toFloat())
            }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    if (latestSelection.value() != index) latestOnSelected.value(index.coerceIn(0, latestCount.value - 1))
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, offset ->
                    Offset(
                        if (latestLtr.value) (dampedDragAnimation.value + 0.5f) * latestTabWidth.value + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * latestTabWidth.value + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        Row(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                }
                .sleepDownGlassSurface(
                    backdrop = backdrop,
                    descriptor = containerDescriptor,
                    material = containerMaterial,
                    shape = { Capsule() },
                    effectFrame = GlassEffectFrame(blur = null),
                    effectsOverride = {
                        vibrancy()
                        blur(blurRadius.toPx())
                        lens(
                            lensHeight.toPx(),
                            lensAmount.toPx(),
                            chromaticAberration = chromaticAberrationEnabled
                        )
                    },
                    highlightOverride = { Highlight.Default },
                    additionalLayerBlock = {
                        val progress = dampedDragAnimation.pressProgress
                        val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width * pressAmount, progress)
                        scaleX = scale
                        scaleY = scale
                    },
                    shadowOverride = if (containerShadowEnabled) ({ Shadow.Default }) else null,
                    onDrawSurface = {
                        val themeBlend = themeBlendState.value
                        val surfaceAlpha = animatedContainerAlphaState.value
                        drawRect(Color(0xFF121212).copy(alpha = surfaceAlpha), alpha = 1f - themeBlend)
                        drawRect(lightContainerColor.copy(alpha = surfaceAlpha), alpha = themeBlend)
                    }
                )
                .then(interactiveHighlight.modifier)
                .height(containerHeight)
                .fillMaxWidth()
                .padding(horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )

        if (movingAccentContent) {
            CompositionLocalProvider(
                LocalLiquidBottomTabReplay provides true,
                LocalLiquidBottomTabScale provides {
                    lerp(1f, pressedContentScale, dampedDragAnimation.pressProgress)
                }
            ) {
                Box(
                    Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .graphicsLayer {
                            translationX = panelOffset
                        }
                        .glassBackdropProducer(tabsBackdrop)
                        .height(containerHeight)
                        .fillMaxWidth()
                ) {
                    Box(Modifier.fillMaxSize()
                        .padding(if (crystalDock) 2.5.dp else 0.dp)
                        .sleepDownGlassSurface(
                            backdrop = backdrop,
                            descriptor = movingAccentDescriptor,
                            material = movingAccentMaterial,
                            shape = { Capsule() },
                            effectFrame = GlassEffectFrame(blur = null),
                            effectsOverride = {
                                if (!crystalDock) blur(blurRadius.toPx())
                            },
                            onDrawSurface = {
                                val themeBlend = themeBlendState.value
                                val surfaceAlpha = animatedContainerAlphaState.value
                                drawRect(Color(0xFF121212).copy(alpha = surfaceAlpha), alpha = 1f - themeBlend)
                                drawRect(lightContainerColor.copy(alpha = surfaceAlpha), alpha = themeBlend)
                            }
                        ))
                    Row(
                        Modifier.fillMaxSize()
                            .padding(horizontal = horizontalPadding)
                            .then(if (crystalDock) Modifier else Modifier.graphicsLayer {
                                colorFilter = ColorFilter.tint(accentColorState.value)
                            }),
                        verticalAlignment = Alignment.CenterVertically,
                        content = content
                    )
                }
            }
        }

        Box(
            Modifier
                .padding(horizontal = horizontalPadding)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .sleepDownGlassSurface(
                    // Replay the selected icon/text for every style. Only the container is blurred.
                    backdrop = if (movingAccentContent) rememberGlassCombinedBackdrop(backdrop, tabsBackdrop) else backdrop,
                    descriptor = indicatorDescriptor,
                    material = indicatorMaterial,
                    shape = { Capsule() },
                    effectFrame = GlassEffectFrame(blur = null),
                    effectsOverride = {
                        val progress = dampedDragAnimation.pressProgress
                        if (progress > .004f && appearance.style == com.xiaomanjun.sleepdownschedule.glass.GlassStyle.LIQUID) lens(
                            selectedLensHeight.toPx() * progress,
                            selectedLensAmount.toPx() * progress,
                            depthEffect = crystalDock,
                            chromaticAberration = if (useOfficialGlassParameters) true else chromaticAberrationEnabled,
                            dispersionStrength = if (crystalDock) progress else 1f
                        )
                    },
                    highlightOverride = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Default.copy(alpha = progress * if (crystalDock) 0f else if (useOfficialGlassParameters) officialHighlightAlpha else 0.45f)
                    },
                    shadowOverride = if (indicatorShadowEnabled) {
                        {
                            val progress = dampedDragAnimation.pressProgress
                            Shadow(alpha = progress * if (useOfficialGlassParameters && !crystalDock) officialShadowAlpha else 1f)
                        }
                    } else null,
                    innerShadowOverride = if (indicatorInnerShadowEnabled && !crystalDock) {
                        {
                            val progress = dampedDragAnimation.pressProgress
                            InnerShadow(
                                radius = 8f.dp * progress,
                                alpha = progress * if (useOfficialGlassParameters) officialInnerShadowAlpha else 1f
                            )
                        }
                    } else null,
                    additionalLayerBlock = {
                        val progress = dampedDragAnimation.pressProgress
                        val widthPx = size.width.coerceAtLeast(1f)
                        val heightPx = size.height.coerceAtLeast(1f)
                        val overflowScaleX = 1f + (indicatorWidthOverflow.toPx() / widthPx) * progress
                        val overflowScaleY = 1f + (indicatorHeightOverflow.toPx() / heightPx) * progress
                        scaleX = dampedDragAnimation.scaleX * overflowScaleX
                        scaleY = dampedDragAnimation.scaleY * overflowScaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        val themeBlend = themeBlendState.value
                        val neutralAlpha = if (useOfficialGlassParameters) 0.1f else 0.07f
                        drawRect(
                            Color.White.copy(alpha = neutralAlpha),
                            alpha = (1f - themeBlend) * (1f - progress)
                        )
                        drawRect(
                            Color.Black.copy(alpha = if (crystalDock) .06f else neutralAlpha),
                            alpha = themeBlend * (1f - progress)
                        )
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    },
                    onDrawFront = if (crystalDock) ({
                        val press = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                        if (press > 0f) drawSliderEdge(1.2.dp.toPx(), lerpColor(Color.Gray, Color.White, themeBlendState.value), press)
                    }) else null
                )
                .height(indicatorHeight)
                .width(with(density) { tabWidth.toDp() })
        )
    }
}

private fun DrawScope.drawSliderEdge(strokeWidth: Float, color: Color, alpha: Float) {
    val inset = strokeWidth / 2f
    val inner = Size((size.width - strokeWidth).coerceAtLeast(0f), (size.height - strokeWidth).coerceAtLeast(0f))
    drawRoundRect(
        color = color.copy(alpha = alpha),
        topLeft = Offset(inset, inset),
        size = inner,
        cornerRadius = CornerRadius(inner.minDimension / 2f),
        style = Stroke(strokeWidth)
    )
}
