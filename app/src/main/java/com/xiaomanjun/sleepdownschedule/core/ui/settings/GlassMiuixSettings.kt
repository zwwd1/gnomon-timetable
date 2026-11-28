package com.xiaomanjun.sleepdownschedule.core.ui.settings

import com.xiaomanjun.sleepdownschedule.app.ui.*
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalSleepDownMotionEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownMotion
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalCenteredDialogRenderInRootScaffold
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.centeredDialogSceneProducer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.rememberCenteredDialogSceneBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.*

import androidx.compose.foundation.background
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

internal val LocalGlassMiuixEnabled = compositionLocalOf { false }
internal val LocalGlassSettingsContentTopPadding = compositionLocalOf<Dp?> { null }
internal val LocalSettingsPopupBackdrop = compositionLocalOf<Backdrop?> { null }
// Inline controls are recorded in the page underlay, so they may only sample its sibling background.
internal val LocalSettingsControlBackdrop = compositionLocalOf<Backdrop?> { null }
// A page can temporarily move its chrome away while an in-place editor owns navigation.
internal val LocalSettingsEditorProgress = compositionLocalOf<androidx.compose.runtime.MutableFloatState?> { null }

/** Root-level sibling host for controls that must float outside the scroll/card subtree. */
internal class DetailActivityFloatingOverlayHost {
    private val contentState = mutableStateOf<(@Composable () -> Unit)?>(null)

    var content: (@Composable () -> Unit)?
        get() = contentState.value
        set(value) {
            contentState.value = value
        }
}

internal val LocalDetailActivityFloatingOverlayHost =
    compositionLocalOf<DetailActivityFloatingOverlayHost?> { null }

@Composable
fun GlassMiuixSettingsTheme(
    config: ScheduleConfigEntity,
    content: @Composable () -> Unit
) {
    val darkTheme = appUsesDarkTheme(config)
    val colors = if (darkTheme) {
        darkColorScheme(
            primary = MaterialTheme.colorScheme.primary,
            background = Color.Transparent,
            surface = Color.Transparent,
            surfaceVariant = Color.Transparent
        )
    } else {
        lightColorScheme(
            primary = MaterialTheme.colorScheme.primary,
            background = Color.Transparent,
            surface = Color.Transparent,
            surfaceVariant = Color.Transparent
        )
    }
    val overscrollFactory = rememberHapticMiuixOverscrollFactory()
    MiuixTheme(colors = colors) {
        CompositionLocalProvider(
            LocalGlassMiuixEnabled provides true,
            LocalOverscrollFactory provides overscrollFactory,
            content = content
        )
    }
}

@Composable
fun GlassMiuixRootSettingsScaffold(
    title: String,
    config: ScheduleConfigEntity,
    content: @Composable (PaddingValues) -> Unit
) {
    val pageConfig = settingsVisualConfig(config)
    val pageColor = settingsPageBackground(pageConfig)
    val backgroundBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Background,
        providerId = "settings-root-background"
    )
    val contentBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "settings-root-content"
    ) {
        drawRect(pageColor)
        drawContent()
    }
    val scrollBehavior = rememberSettingsScrollBehavior()
    val dialogSceneBackdrop = rememberCenteredDialogSceneBackdrop("settings-root-dialog-scene")
    GlassMiuixSettingsTheme(pageConfig) {
        CompositionLocalProvider(
            LocalCenteredDialogSceneBackdrop provides dialogSceneBackdrop,
            LocalCenteredDialogRenderInRootScaffold provides false,
            LocalSettingsPopupBackdrop provides dialogSceneBackdrop,
            LocalSettingsControlBackdrop provides backgroundBackdrop
        ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(pageColor)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(pageColor)
                    .glassBackdropProducer(backgroundBackdrop)
            )
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            underlayModifier = Modifier
                .fillMaxSize()
                .centeredDialogSceneProducer(dialogSceneBackdrop),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                SettingsGradientTopBar(
                    config = pageConfig,
                    backdrop = contentBackdrop,
                    enabled = true,
                    scrollBehavior = scrollBehavior
                ) {
                    TopAppBar(
                        title = title,
                        largeTitle = title,
                        color = Color.Transparent,
                        scrollBehavior = scrollBehavior
                    )
                }
            }
        ) { innerPadding ->
            CompositionLocalProvider(
                LocalGlassSettingsContentTopPadding provides innerPadding.calculateTopPadding()
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .glassBackdropProducer(contentBackdrop)
                ) {
                    content(innerPadding)
                }
            }
        }
        }
        }
    }
}

@Composable
internal fun GlassMiuixTabletDetailPaneScaffold(
    title: String,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    topBarVisible: Boolean = true,
    isolateContentFromBackdrop: Boolean = false,
    showBackButton: Boolean = false,
    useMiuixCollapsedTitleStyle: Boolean = false,
    onBack: () -> Unit = {},
    horizontalContentInset: Dp = 16.dp,
    topBarActions: @Composable (Backdrop?) -> Unit = {},
    content: @Composable (Backdrop?) -> Unit
) {
    val pageConfig = settingsVisualConfig(config)
    val pageColor = settingsPageBackground(pageConfig)
    val backgroundBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Background,
        providerId = "settings-tablet-background"
    )
    val contentBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "settings-tablet-content"
    ) {
        drawRect(pageColor)
        drawContent()
    }
    val dialogSceneBackdrop = rememberCenteredDialogSceneBackdrop("settings-tablet-dialog-scene")
    val scrollBehavior = rememberSettingsScrollBehavior()
    GlassMiuixSettingsTheme(pageConfig) {
        CompositionLocalProvider(
            LocalCenteredDialogSceneBackdrop provides dialogSceneBackdrop,
            LocalCenteredDialogRenderInRootScaffold provides false,
            LocalSettingsPopupBackdrop provides dialogSceneBackdrop,
            LocalSettingsControlBackdrop provides backgroundBackdrop
        ) {
        Box(
            modifier
                .background(pageColor)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(pageColor)
                    .glassBackdropProducer(backgroundBackdrop)
            )
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                underlayModifier = Modifier
                    .fillMaxSize()
                    .background(pageColor)
                    .centeredDialogSceneProducer(dialogSceneBackdrop),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    if (topBarVisible) {
                        SettingsDetailChrome(
                            title = title,
                            config = pageConfig,
                            backdrop = contentBackdrop,
                            scrollBehavior = scrollBehavior,
                            onBack = onBack,
                            showBackButton = showBackButton,
                            useMiuixCollapsedTitleStyle = useMiuixCollapsedTitleStyle,
                            backButtonStartPadding = horizontalContentInset + 16.dp,
                            actions = { topBarActions(contentBackdrop) }
                        )
                    }
                }
            ) { innerPadding ->
                CompositionLocalProvider(
                    LocalGlassSettingsContentTopPadding provides innerPadding.calculateTopPadding()
                ) {
                    val paneModifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .padding(horizontal = horizontalContentInset)
                    if (isolateContentFromBackdrop) {
                        Box(paneModifier) { content(null) }
                    } else {
                        Box(paneModifier.glassBackdropProducer(contentBackdrop)) {
                            content(backgroundBackdrop)
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun GlassMiuixDetailActivityScaffold(
    title: String,
    config: ScheduleConfigEntity,
    onBack: () -> Unit,
    showTopGradientBlur: Boolean,
    isolateContentFromBackdrop: Boolean,
    compactTopBar: Boolean,
    centerCompactTitle: Boolean,
    compactTitleMatchesSettings: Boolean,
    topBarVisible: Boolean,
    preserveStatusBarSpace: Boolean,
    topBarBackdropOverride: Backdrop?,
    topBarActions: @Composable (Backdrop?) -> Unit,
    content: @Composable (Backdrop?) -> Unit
) {
    val pageConfig = settingsVisualConfig(config)
    val pageColor = settingsPageBackground(pageConfig)
    val backgroundBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Background,
        providerId = "settings-detail-background"
    )
    val contentBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "settings-detail-content"
    ) {
        drawRect(pageColor)
        drawContent()
    }
    val topBarBackdrop = topBarBackdropOverride ?: contentBackdrop
    val scrollBehavior = rememberSettingsScrollBehavior()
    val density = LocalDensity.current
    val rootView = LocalView.current
    val visibleStatusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val stableStatusBarTop = if (preserveStatusBarSpace) {
        val stableTopPx = ViewCompat.getRootWindowInsets(rootView)
            ?.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            )
            ?.top
        stableTopPx?.let { with(density) { it.toDp() } } ?: visibleStatusBarTop
    } else {
        visibleStatusBarTop
    }
    val compactTopBarHeight = stableStatusBarTop +
        SleepDownDesignTokens.SecondaryPage.CompactTopBarHeight
    val editorProgress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val editorUnderlayBlur = remember(density) { platformMotionBlurRenderEffect(with(density) { 10.dp.toPx() }) }
    val dialogSceneBackdrop = rememberCenteredDialogSceneBackdrop("settings-detail-dialog-scene")
    // Reuse a host supplied by the activity transition/home overlay when present. This keeps a
    // destination search dock outside the transition shell and the page/card clipping chain.
    val inheritedFloatingOverlayHost = LocalDetailActivityFloatingOverlayHost.current
    val floatingOverlayHost = remember(inheritedFloatingOverlayHost) {
        inheritedFloatingOverlayHost ?: DetailActivityFloatingOverlayHost()
    }
    GlassMiuixSettingsTheme(pageConfig) {
        CompositionLocalProvider(
            LocalCenteredDialogSceneBackdrop provides dialogSceneBackdrop,
            LocalCenteredDialogRenderInRootScaffold provides false,
            LocalSettingsPopupBackdrop provides dialogSceneBackdrop,
            LocalSettingsControlBackdrop provides backgroundBackdrop,
            LocalSettingsEditorProgress provides editorProgress,
            LocalDetailActivityFloatingOverlayHost provides floatingOverlayHost
        ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(settingsPageBackground(pageConfig))
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(settingsPageBackground(pageConfig))
                    .glassBackdropProducer(backgroundBackdrop)
            )
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                underlayModifier = Modifier
                    .fillMaxSize()
                    .background(settingsPageBackground(pageConfig))
                    .centeredDialogSceneProducer(dialogSceneBackdrop),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .then(if (compactTopBar) Modifier.height(compactTopBarHeight) else Modifier)
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) {
                                    // Preserve scaffold insets while removing the hidden header from hit testing.
                                    if (editorProgress.floatValue < 1f) placeable.placeRelative(0, 0)
                                }
                            }
                            .graphicsLayer {
                                clip = false
                                translationY = 28.dp.toPx() * editorProgress.floatValue
                                scaleX = 1f - 0.04f * editorProgress.floatValue
                                scaleY = scaleX
                                alpha = 1f - editorProgress.floatValue
                                renderEffect = if (editorProgress.floatValue > 0f && editorProgress.floatValue < 1f) editorUnderlayBlur else null
                            }
                    ) {
                        if (topBarVisible) {
                            if (compactTopBar) {
                                SettingsDetailChrome(
                                    title = title,
                                    config = pageConfig,
                                    backdrop = topBarBackdrop,
                                    scrollBehavior = scrollBehavior,
                                    onBack = onBack,
                                    enableBlur = showTopGradientBlur,
                                    centerTitle = centerCompactTitle,
                                    useMiuixCollapsedTitleStyle = compactTitleMatchesSettings,
                                    statusTopOverride = stableStatusBarTop.takeIf { preserveStatusBarSpace },
                                    actions = { topBarActions(topBarBackdrop) }
                                )
                            } else {
                                SettingsGradientTopBar(
                                    config = pageConfig,
                                    backdrop = topBarBackdrop,
                                    enabled = showTopGradientBlur,
                                    scrollBehavior = scrollBehavior
                                ) {
                                    TopAppBar(
                                        title = title,
                                        largeTitle = title,
                                        color = Color.Transparent,
                                        scrollBehavior = scrollBehavior,
                                        navigationIconPadding = 16.dp,
                                        clipContent = false,
                                        actions = { topBarActions(topBarBackdrop) },
                                        navigationIcon = {
                                            TopBackButton(
                                                backdrop = topBarBackdrop,
                                                config = pageConfig,
                                                onClick = onBack,
                                                modifier = Modifier.size(
                                                    SleepDownDesignTokens.SecondaryPage.BackButtonSize
                                                )
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                CompositionLocalProvider(
                    LocalGlassSettingsContentTopPadding provides innerPadding.calculateTopPadding()
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                    if (isolateContentFromBackdrop) {
                        Box(contentModifier) { content(null) }
                    } else {
                        Box(contentModifier.glassBackdropProducer(contentBackdrop)) {
                            // The content producer covers only the region below the top bar, so the
                            // top bar glass samples the real page content. Popup consumers sample
                            // the same backdrop from the root host drawn afterwards, and neither
                            // side can re-enter its own sampling tree.
                            content(backgroundBackdrop)
                        }
                    }
                }
            }
            if (inheritedFloatingOverlayHost == null) {
                floatingOverlayHost.content?.let { overlayContent ->
                    // This is a root-level sibling of the Miuix Scaffold, so a pressed/expanded
                    // search dock cannot be clipped by the body/card layout below it.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { clip = false }
                            .zIndex(2f)
                    ) {
                        overlayContent()
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SettingsDetailChrome(
    title: String,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    scrollBehavior: ScrollBehavior,
    onBack: () -> Unit,
    enableBlur: Boolean = true,
    centerTitle: Boolean = true,
    showBackButton: Boolean = true,
    useMiuixCollapsedTitleStyle: Boolean = false,
    backButtonStartPadding: Dp = SleepDownDesignTokens.SecondaryPage.HorizontalPadding,
    statusTopOverride: Dp? = null,
    actions: @Composable () -> Unit
) {
    SettingsGradientTopBar(config, backdrop, enableBlur, scrollBehavior) {
        DetailTopBar(
            title = title,
            config = config,
            backdrop = backdrop,
            onBack = onBack,
            centerTitle = centerTitle,
            showBackButton = showBackButton,
            useMiuixCollapsedTitleStyle = useMiuixCollapsedTitleStyle,
            backButtonStartPadding = backButtonStartPadding,
            statusTopOverride = statusTopOverride,
            actions = actions
        )
    }
}

@Composable
private fun SettingsGradientTopBar(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    enabled: Boolean,
    scrollBehavior: ScrollBehavior,
    content: @Composable () -> Unit
) {
    val tintColor = if (glassUsesLightStyle(config)) Color.White else Color(0xFF111111)
    val webTransition = LocalLegacyProgressiveBlur.current
    val pageColor = settingsPageBackground(config)
    val blurModifier = if (enabled) {
        Modifier.progressiveBackdropBlur(
            backdrop = backdrop,
            tintColor = tintColor,
            blurRadius = 12.dp,
            tintIntensity = 0.18f,
            direction = ProgressiveBlurDirection.TopToBottom,
            topMaskFadeStart = if (webTransition) 0.35f else 0.68f,
            topMaskFadeEnd = if (webTransition) 1f else 1.14f,
            topTintFadeStart = if (webTransition) 0.28f else 0.58f,
            topTintFadeEnd = if (webTransition) 1f else 1.10f,
            fallbackTintStops = listOf(
                0f to tintColor.copy(alpha = 0.42f),
                0.68f to tintColor.copy(alpha = 0.18f),
                1f to tintColor.copy(alpha = if (webTransition) 0f else 0.04f)
            )
        )
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (webTransition) Modifier else blurModifier)
            .graphicsLayer { clip = false }
    ) {
        if (webTransition && enabled) {
            Box(
                Modifier.matchParentSize()
                    .layout { measurable, constraints ->
                        // Extend only the existing blur consumer, keeping the actual toolbar and
                        // WebView layout fixed. Its alpha reaches zero before the drawing ends.
                        val extendedHeight = constraints.maxHeight + 48.dp.roundToPx()
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = extendedHeight, maxHeight = extendedHeight)
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
                    }
                    .then(blurModifier)
            )
        }
        if (enabled) {
            Box(
                Modifier.matchParentSize().drawWithCache {
                    // 仅保留轻薄渐隐面纱，让底层 12dp progressiveBackdropBlur 透出通透折射层次。
                    val scrim = Brush.verticalGradient(
                        0f to pageColor.copy(alpha = 0.28f),
                        0.70f to pageColor.copy(alpha = 0.16f),
                        0.92f to pageColor.copy(alpha = 0.04f),
                        1f to pageColor.copy(alpha = 0f)
                    )
                    val fadeDistance = 32.dp.toPx()
                    onDrawBehind {
                        val opacity = (-scrollBehavior.state.contentOffset / fadeDistance).coerceIn(0f, 1f)
                        if (opacity > 0f) drawRect(scrim, alpha = opacity)
                    }
                }
            )
        }
        content()
    }
}

@Composable
private fun rememberSettingsScrollBehavior(): ScrollBehavior {
    val base = MiuixScrollBehavior()
    return remember(base) {
        object : ScrollBehavior by base {
            override val nestedScrollConnection: NestedScrollConnection =
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (available.y < 0f) {
                            base.state.heightOffset += available.y
                        }
                        // The page keeps the full delta so content and the large title move together.
                        return Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        base.state.contentOffset += consumed.y
                        if (available.y > 0f) {
                            base.state.heightOffset += available.y
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        return base.nestedScrollConnection.onPostFling(consumed, available)
                    }
                }
        }
    }
}
