package com.xiaomanjun.sleepdownschedule.app.config

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.view.Window
import android.view.WindowManager
import androidx.core.content.edit
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.rgbPattern
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.window.SecureFlagPolicy

internal enum class IconColorMode(val title: String) {
    CATEGORIES("多彩分类"), ACCENT("跟随强调色"), MONET("系统动态取色"), CUSTOM("自定义图标颜色")
}

internal data class DeviceExperienceState(
    val secureScreen: Boolean = false,
    val sharePresence: Boolean = false,
    val accent: String? = null,
    val monet: Boolean = false,
    val iconColorMode: IconColorMode = IconColorMode.CATEGORIES,
    val iconColor: String = "#2C6893",
    val supporterCode: String = ""
)

internal object DeviceExperience {
    private lateinit var preferences: SharedPreferences
    private val activities = mutableSetOf<Activity>()
    private val popupWindows = java.util.WeakHashMap<Window, Unit>()
    private val mutableState = MutableStateFlow(DeviceExperienceState())
    val state = mutableState.asStateFlow()
    private val mutableNetworkAvailable = MutableStateFlow(false)
    val networkAvailable = mutableNetworkAvailable.asStateFlow()
    private var hideRecents = true

    fun initialize(application: Application) {
        preferences = application.getSharedPreferences("gnomon_device_experience", Context.MODE_PRIVATE)
        mutableState.value = read()
        val connectivity = application.getSystemService(ConnectivityManager::class.java)
        if (connectivity != null) {
            fun networkChanged() {
                mutableNetworkAvailable.value = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
                    ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }
            networkChanged()
            connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = networkChanged()
                override fun onLost(network: Network) = networkChanged()
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = networkChanged()
            })
        }
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                activities += activity
                apply(activity)
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = apply(activity)
            override fun onActivityStarted(activity: Activity) = apply(activity)
            override fun onActivityResumed(activity: Activity) = apply(activity)
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) { activities -= activity }
        })
    }

    fun setHideRecents(value: Boolean) {
        if (hideRecents == value) return
        hideRecents = value
        activities.forEach(::apply)
    }

    fun update(change: (DeviceExperienceState) -> DeviceExperienceState) {
        val next = change(mutableState.value)
        preferences.edit {
            putBoolean("secure", next.secureScreen)
            putBoolean("presence", next.sharePresence)
            putString("accent", next.accent)
            putBoolean("monet", next.monet)
            putString("icon_color_mode", next.iconColorMode.name)
            putString("icon_color", next.iconColor)
            putString("supporter", next.supporterCode.trim().take(64))
        }
        mutableState.value = read()
        activities.forEach(::apply)
        popupWindows.keys.forEach(::apply)
    }

    fun protectPopup(window: Window) {
        popupWindows[window] = Unit
        apply(window)
    }

    private fun apply(activity: Activity) {
        val secure = mutableState.value.secureScreen
        apply(activity.window)
        activity.setRecentsScreenshotEnabled(canCaptureRecentTask(hideRecents, secure))
    }

    private fun apply(window: Window) {
        if (mutableState.value.secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun read() = DeviceExperienceState(
        secureScreen = preferences.getBoolean("secure", false),
        sharePresence = preferences.getBoolean("presence", false),
        accent = preferences.getString("accent", null)?.takeIf(rgbPattern::matches),
        monet = preferences.getBoolean("monet", false),
        iconColorMode = IconColorMode.entries.firstOrNull { it.name == preferences.getString("icon_color_mode", null) }
            ?: if (preferences.getBoolean("colorful_icons", true)) IconColorMode.CATEGORIES else IconColorMode.ACCENT,
        iconColor = preferences.getString("icon_color", null)?.takeIf(rgbPattern::matches) ?: "#2C6893",
        supporterCode = preferences.getString("supporter", "").orEmpty()
    )
}

internal fun canCaptureRecentTask(hideRecents: Boolean, secureScreen: Boolean): Boolean = !hideRecents && !secureScreen

@Composable
internal fun secureDialogPolicy(): SecureFlagPolicy =
    if (DeviceExperience.state.collectAsState().value.secureScreen) SecureFlagPolicy.SecureOn
    else SecureFlagPolicy.Inherit
