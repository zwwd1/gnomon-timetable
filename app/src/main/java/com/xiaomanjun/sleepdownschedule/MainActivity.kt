package com.xiaomanjun.sleepdownschedule

import com.xiaomanjun.sleepdownschedule.app.ui.*
import com.xiaomanjun.sleepdownschedule.app.state.*
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalSleepDownMotionEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalSystemAnimationsEnabled
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.rememberSystemAnimationsEnabled
import com.xiaomanjun.sleepdownschedule.glass.ui.appUsesDarkTheme

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.scvtc.campus.LocalCrashReports
import cn.scvtc.campus.OfficialLoginMemory
import cn.scvtc.campus.SchoolUsageGuide
import cn.scvtc.campus.ScvtcLegacyMigration
import cn.scvtc.campus.ScvtcLoginActivity
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager
import com.xiaomanjun.sleepdownschedule.feature.update.GiteeAppUpdater

private const val FirstUsePreferences = "scvtc-first-use"
private const val LoginOfferedKey = "login-offered"

private sealed interface ScheduleLaunchScreen {
    data object Preparing : ScheduleLaunchScreen
    data class Guide(val config: ScheduleConfigEntity) : ScheduleLaunchScreen
    data class Schedule(val showLegacyWarning: Boolean = false) : ScheduleLaunchScreen
    data object StorageUnavailable : ScheduleLaunchScreen
}

class MainActivity : ComponentActivity() {
    private val pendingExternalIcsUri = MutableStateFlow<Uri?>(null)
    private val pendingExternalIcsUriFlow = pendingExternalIcsUri.asStateFlow()
    private val launchScreen = MutableStateFlow<ScheduleLaunchScreen>(ScheduleLaunchScreen.Preparing)
    private var launchJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        acceptExternalIcsIntent(intent)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val screen by launchScreen.collectAsStateWithLifecycle()
            when (val current = screen) {
                ScheduleLaunchScreen.Preparing -> CourseScheduleTheme(enableUpdates = false) {
                    LaunchStatus(failed = false, onRetry = ::prepareLaunch)
                }
                ScheduleLaunchScreen.StorageUnavailable -> CourseScheduleTheme(enableUpdates = false) {
                    LaunchStatus(failed = true, onRetry = ::prepareLaunch)
                }
                is ScheduleLaunchScreen.Guide -> CourseScheduleTheme(config = current.config, enableUpdates = false) {
                    Surface(Modifier.fillMaxSize()) {}
                    SchoolUsageGuide(
                        config = current.config,
                        onDismiss = { completeFirstUse(connect = false) },
                        onConnect = { completeFirstUse(connect = true) },
                    )
                }
                is ScheduleLaunchScreen.Schedule -> {
                    val app = application as CourseScheduleApp
                    val viewModel: ScheduleViewModel = viewModel(factory = ScheduleViewModelFactory(app, app.repository))
                    val config by viewModel.themeConfig.collectAsStateWithLifecycle()
                    val externalIcsUri by pendingExternalIcsUriFlow.collectAsStateWithLifecycle()
                    CourseScheduleTheme(config = config) {
                        LaunchedEffect(current.showLegacyWarning) {
                            if (current.showLegacyWarning) android.widget.Toast.makeText(
                                this@MainActivity, "旧课表暂未迁移，原文件仍保留", android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                        CourseScheduleAppUi(
                            viewModel = viewModel,
                            externalIcsUri = externalIcsUri,
                            onExternalIcsConsumed = { consumed -> pendingExternalIcsUri.compareAndSet(consumed, null) }
                        )
                    }
                }
            }
        }
        prepareLaunch()
    }

    private fun prepareLaunch() {
        if (launchJob?.isActive == true) return
        launchScreen.value = ScheduleLaunchScreen.Preparing
        launchJob = lifecycleScope.launch {
            val app = application as CourseScheduleApp
            try {
                val resolved = withContext(Dispatchers.IO) { resolveLaunchScreen(app) }
                launchScreen.value = if (
                    resolved is ScheduleLaunchScreen.Guide && pendingExternalIcsUri.value != null
                ) ScheduleLaunchScreen.Schedule() else resolved
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("GnomonStartup", "Could not prepare local schedule", error)
                launchScreen.value = ScheduleLaunchScreen.StorageUnavailable
            }
        }
    }

    private suspend fun resolveLaunchScreen(app: CourseScheduleApp): ScheduleLaunchScreen {
        LocalCrashReports.mark(app, "准备本机课表")
        app.prepareScheduleStorage()
        val prefs = getSharedPreferences(FirstUsePreferences, Context.MODE_PRIVATE)
        if (prefs.getBoolean(LoginOfferedKey, false) || pendingExternalIcsUri.value != null) {
            return ScheduleLaunchScreen.Schedule()
        }
        try {
            ScvtcLegacyMigration.run(app)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("GnomonStartup", "Legacy timetable migration could not be completed", error)
            return ScheduleLaunchScreen.Schedule(showLegacyWarning = true)
        }
        val snapshot = app.repository.snapshot()
        val hasAccount = AutoRefreshScheduleStore.load(app) != null || OfficialLoginMemory(app).savedAccounts().isNotEmpty()
        return when (firstUseRoute(
            previouslyOffered = prefs.getBoolean(LoginOfferedKey, false),
            hasExternalImport = pendingExternalIcsUri.value != null,
            hasSchoolAccount = hasAccount,
            hasCourses = snapshot.allCourses.isNotEmpty(),
            scheduleCount = snapshot.schedules.size,
        )) {
            FirstUseRoute.Guide -> ScheduleLaunchScreen.Guide(snapshot.config)
            FirstUseRoute.ExistingSchedule -> {
                prefs.edit().putBoolean(LoginOfferedKey, true).apply()
                ScheduleLaunchScreen.Schedule()
            }
            FirstUseRoute.ExternalImport, FirstUseRoute.PreviouslyOffered -> ScheduleLaunchScreen.Schedule()
        }
    }

    private fun completeFirstUse(connect: Boolean) {
        if (launchScreen.value !is ScheduleLaunchScreen.Guide) return
        getSharedPreferences(FirstUsePreferences, Context.MODE_PRIVATE).edit().putBoolean(LoginOfferedKey, true).apply()
        launchScreen.value = ScheduleLaunchScreen.Schedule()
        if (connect) startActivity(Intent(this, ScvtcLoginActivity::class.java))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptExternalIcsIntent(intent)
        if (pendingExternalIcsUri.value != null && launchScreen.value is ScheduleLaunchScreen.Guide) {
            launchScreen.value = ScheduleLaunchScreen.Schedule()
        }
    }

    @Suppress("DEPRECATION")
    private fun acceptExternalIcsIntent(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            else -> null
        } ?: return
        pendingExternalIcsUri.value = uri
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (hideFromRecentsEnabled) {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            activityManager.appTasks.forEach { it.setExcludeFromRecents(true) }
        }
    }

    override fun onResume() {
        super.onResume()
        if (hideFromRecentsEnabled) {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            activityManager.appTasks.forEach { it.setExcludeFromRecents(false) }
        }
    }
}

@Composable
private fun LaunchStatus(failed: Boolean, onRetry: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            if (!failed) CircularProgressIndicator()
            Text(
                if (failed) "暂时无法打开本机课表" else "正在准备课表",
                style = MaterialTheme.typography.titleMedium,
            )
            if (failed) {
                Text("课程和设置仍保留在本机。")
                Button(onClick = onRetry) { Text("重试") }
            }
        }
    }
}

@Composable
fun CourseScheduleTheme(
    config: ScheduleConfigEntity = defaultConfig(),
    enableUpdates: Boolean = true,
    showOptionalUpdatePrompt: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = appUsesDarkTheme(config)
    val view = LocalView.current
    val appearanceStore = androidx.compose.runtime.remember(view.context) { cn.scvtc.campus.AppExperiencePreferences.get(view.context) }
    val savedAppearance by appearanceStore.state.collectAsState()
    val deviceExperience by com.xiaomanjun.sleepdownschedule.app.config.DeviceExperience.state.collectAsState()
    val online by com.xiaomanjun.sleepdownschedule.app.config.DeviceExperience.networkAvailable.collectAsState()
    val publicConfig by com.xiaomanjun.sleepdownschedule.app.config.SleepDownRemoteConfig.publicConfig.collectAsState()
    val previewPresentation by appearanceStore.presentationPreview.collectAsState()
    val appearance = previewPresentation ?: savedAppearance
    val systemAnimationsEnabled = rememberSystemAnimationsEnabled()
    val motionEnabled = systemAnimationsEnabled && !savedAppearance.reduceMotion
    val preview by appearanceStore.glassPreview.collectAsState()
    androidx.compose.runtime.SideEffect { view.isHapticFeedbackEnabled = appearance.haptics }
    LaunchedEffect(config.followSystemDarkMode, darkTheme, view.context) {
        // Changing launcher aliases during the settings-to-home handoff can make ColorOS/Oplus
        // remove the visible task. Record the desired appearance here; CourseScheduleApp applies
        // the alias only after the whole process enters the background.
        if (view.context is MainActivity) {
            AppIconManager.syncAppearance(
                context = view.context.applicationContext,
                followsSystemDarkMode = config.followSystemDarkMode,
                darkTheme = darkTheme
            )
        }
    }
    var lightStatusIconsOverride by remember { mutableStateOf<Boolean?>(null) }
    val setLightStatusIconsOverride: (Boolean?) -> Unit = remember { { lightStatusIconsOverride = it } }
    val lightStatusIcons = lightStatusIconsOverride ?: !darkTheme
    LaunchedEffect(darkTheme, lightStatusIcons, view) {
        val window = (view.context as? ComponentActivity)?.window ?: return@LaunchedEffect
        window.applyAppThemeSurface(darkTheme)
        window.makeSystemBarsTransparent()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val statusMask = if (lightStatusIcons) WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS else 0
            val navMask = if (darkTheme) 0 else WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(
                statusMask or navMask,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                if (!lightStatusIcons) 0 else android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val blue = remember(context, configuration, darkTheme, deviceExperience.monet, deviceExperience.accent, publicConfig.recommendedAccent) {
        if (deviceExperience.monet) {
            if (darkTheme) androidx.compose.material3.dynamicDarkColorScheme(context).primary
            else androidx.compose.material3.dynamicLightColorScheme(context).primary
        } else (deviceExperience.accent ?: publicConfig.recommendedAccent)?.let {
            Color(android.graphics.Color.parseColor(it))
        } ?: Color(0xFF007AFF)
    }
    val onAccent = if (blue.luminance() > .179f) Color.Black else Color.White
    val globalIconColor = when (deviceExperience.iconColorMode) {
        com.xiaomanjun.sleepdownschedule.app.config.IconColorMode.CATEGORIES -> Color.Unspecified
        com.xiaomanjun.sleepdownschedule.app.config.IconColorMode.ACCENT -> blue
        com.xiaomanjun.sleepdownschedule.app.config.IconColorMode.MONET ->
            remember(context, configuration, darkTheme) {
                if (darkTheme) androidx.compose.material3.dynamicDarkColorScheme(context).primary
                else androidx.compose.material3.dynamicLightColorScheme(context).primary
            }
        com.xiaomanjun.sleepdownschedule.app.config.IconColorMode.CUSTOM ->
            remember(deviceExperience.iconColor) { Color(android.graphics.Color.parseColor(deviceExperience.iconColor)) }
    }
    val blueContainer = androidx.compose.ui.graphics.lerp(Color.White, blue, .19f)
    val darkBlueContainer = androidx.compose.ui.graphics.lerp(Color.Black, blue, .40f)
    MaterialTheme(
        shapes = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownContinuousShapes,
        colorScheme = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.animatedThemePalette(if (darkTheme) {
            darkColorScheme(
                primary = blue,
                onPrimary = onAccent,
                primaryContainer = darkBlueContainer,
                onPrimaryContainer = Color(0xFFD6E9FF),
                secondary = blue,
                secondaryContainer = darkBlueContainer,
                tertiary = blue,
                tertiaryContainer = darkBlueContainer,
                background = Color.Black,
                surface = Color(0xFF111111),
                surfaceVariant = Color(0xFF1C1C1E),
                surfaceContainerHigh = Color(0xFF1C1C1E)
            )
        } else {
            lightColorScheme(
                primary = blue,
                onPrimary = onAccent,
                primaryContainer = blueContainer,
                onPrimaryContainer = Color(0xFF003A66),
                secondary = blue,
                secondaryContainer = blueContainer,
                tertiary = blue,
                tertiaryContainer = blueContainer,
                background = Color.White,
                surface = Color.White,
                surfaceVariant = Color(0xFFF2F2F7),
                surfaceContainerHigh = Color.White
            )
        }, motionEnabled)
    ) {
        var usageGuideVisible by rememberSaveable { mutableStateOf(false) }
        val openUsageGuide: () -> Unit = remember { { usageGuideVisible = true } }
        CompositionLocalProvider(com.xiaomanjun.sleepdownschedule.glass.LocalGlassAppearance provides (preview ?: appearance.glass),
            cn.scvtc.campus.LocalAppExperience provides appearance,
            LocalSystemAnimationsEnabled provides systemAnimationsEnabled,
            LocalSleepDownMotionEnabled provides motionEnabled,
            LocalStatusBarLightIconsOverride provides setLightStatusIconsOverride,
            LocalOpenSettingsUsageGuide provides openUsageGuide,
            com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalIconMotion provides publicConfig.switches.iconAnimations,
            com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalGlobalIconColor provides globalIconColor) {
            com.xiaomanjun.sleepdownschedule.core.ui.designsystem.ProvideAppHaptics(appearance.haptics) {
            Surface(modifier = Modifier.fillMaxSize(), content = content)
            if (usageGuideVisible) {
                SchoolUsageGuide(
                    config = config,
                    onDismiss = { usageGuideVisible = false },
                    onConnect = {
                        usageGuideVisible = false
                        view.context.startActivity(Intent(view.context, ScvtcLoginActivity::class.java))
                    }
                )
            }
            if (enableUpdates) {
                val owner = LocalLifecycleOwner.current
                val lifecycleState by owner.lifecycle.currentStateFlow.collectAsState()
                val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
                LaunchedEffect(resumed, usageGuideVisible, online, view.context) {
                    if (resumed && !usageGuideVisible) {
                        GiteeAppUpdater.checkAutomatically(view.context, BuildConfig.VERSION_NAME, online)
                    }
                }
                if (!usageGuideVisible) {
                    GlobalUpdatePromptHost(config, resumed, showOptionalUpdatePrompt)
                }
            }
            }
        }
    }
}

internal val LocalStatusBarLightIconsOverride = staticCompositionLocalOf<((Boolean?) -> Unit)?> { null }
internal val LocalOpenSettingsUsageGuide = staticCompositionLocalOf<() -> Unit> { {} }

@Suppress("DEPRECATION")
private fun android.view.Window.makeSystemBarsTransparent() {
    statusBarColor = android.graphics.Color.TRANSPARENT
    navigationBarColor = android.graphics.Color.TRANSPARENT
}

internal fun android.view.Window.applyAppThemeSurface(darkTheme: Boolean) {
    val backgroundColor = if (darkTheme) {
        android.graphics.Color.BLACK
    } else {
        android.graphics.Color.rgb(0xED, 0xEE, 0xF3)
    }
    setBackgroundDrawable(android.graphics.drawable.ColorDrawable(backgroundColor))
    decorView.setBackgroundColor(backgroundColor)
}
