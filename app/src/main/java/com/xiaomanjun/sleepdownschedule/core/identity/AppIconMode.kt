package com.xiaomanjun.sleepdownschedule.core.identity

import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.edit
import com.xiaomanjun.sleepdownschedule.feature.backup.BackupAppIconPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AppIconMode(val label: String) {
    LIGHT("浅色"),
    DARK("深色"),
    FOLLOW_DARK_MODE("跟随")
}

/** 应用图标风格：简约（原默认）与看板娘。 */
enum class AppIconStyle(val label: String) {
    MINIMAL("简约"),
    KANBAN("日历")
}

internal enum class LauncherAlias(val classSuffix: String) {
    MINIMAL_FOLLOW(".LauncherFollow"),
    MINIMAL_LIGHT(".LauncherLight"),
    MINIMAL_DARK(".LauncherDark"),
    KANBAN_FOLLOW(".LauncherKanbanFollow"),
    KANBAN_LIGHT(".LauncherKanbanLight"),
    KANBAN_DARK(".LauncherKanbanDark")
}

private const val LauncherAliasNamespace = "com.xiaomanjun.sleepdownschedule"

private fun styleAlias(style: AppIconStyle): (AppIconMode) -> LauncherAlias = when (style) {
    AppIconStyle.MINIMAL -> { mode ->
        when (mode) {
            AppIconMode.LIGHT -> LauncherAlias.MINIMAL_LIGHT
            AppIconMode.DARK -> LauncherAlias.MINIMAL_DARK
            AppIconMode.FOLLOW_DARK_MODE -> LauncherAlias.MINIMAL_FOLLOW
        }
    }
    AppIconStyle.KANBAN -> { mode ->
        when (mode) {
            AppIconMode.LIGHT -> LauncherAlias.KANBAN_LIGHT
            AppIconMode.DARK -> LauncherAlias.KANBAN_DARK
            AppIconMode.FOLLOW_DARK_MODE -> LauncherAlias.KANBAN_FOLLOW
        }
    }
}

internal fun resolveLauncherAlias(
    mode: AppIconMode,
    style: AppIconStyle,
    followsSystemDarkMode: Boolean,
    darkTheme: Boolean
): LauncherAlias {
    val resolvedMode = when (mode) {
        AppIconMode.LIGHT, AppIconMode.DARK -> mode
        AppIconMode.FOLLOW_DARK_MODE -> when {
            followsSystemDarkMode -> AppIconMode.FOLLOW_DARK_MODE
            darkTheme -> AppIconMode.DARK
            else -> AppIconMode.LIGHT
        }
    }
    // FOLLOW 模式下跟随系统深浅时，仍走对应风格的 FOLLOW alias（图标带 night 变体自动切换）。
    return styleAlias(style)(resolvedMode)
}

internal fun launcherAliasClassName(alias: LauncherAlias): String =
    LauncherAliasNamespace + alias.classSuffix

internal val defaultLauncherAlias = LauncherAlias.KANBAN_FOLLOW

internal enum class LauncherPalette(val label: String, val rgb: String, val alias: LauncherAlias?) {
    FOLLOW("跟随深浅", "#31587F", null),
    COBALT("深海钴蓝", "#31587F", LauncherAlias.KANBAN_FOLLOW),
    OBSIDIAN("曜石墨灰", "#393D47", LauncherAlias.MINIMAL_DARK),
    TWILIGHT("暮光梅紫", "#684D6B", LauncherAlias.KANBAN_DARK),
    AMBER("赤陶琥珀", "#9C6654", LauncherAlias.KANBAN_LIGHT),
    JADE("鼠尾草绿", "#667A69", LauncherAlias.MINIMAL_LIGHT),
    PORCELAIN("浅瓷白", "#DADDE1", LauncherAlias.MINIMAL_FOLLOW)
}

/** DEFAULT is the manifest value, not a pending change. Apply only real changes as one batch. */
internal fun launcherAliasUpdates(
    desired: LauncherAlias,
    stateOf: (LauncherAlias) -> Int,
): Map<LauncherAlias, Int> = buildMap {
    for (alias in LauncherAlias.entries) {
        val current = when (stateOf(alias)) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> alias == defaultLauncherAlias
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            else -> false
        }
        val target = alias == desired
        if (current != target) put(
            alias,
            if (target) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        )
    }
}

/**
 * Direct vector for Compose and widgets; launcher aliases retain their existing identities.
 */
@Suppress("UNUSED_PARAMETER")
fun currentIconResId(
    context: Context,
    darkTheme: Boolean = AppIconManager.currentDarkTheme(context)
): Int = com.xiaomanjun.sleepdownschedule.R.drawable.brand_app_icon

/** Fixed full-color drawable aliases for SystemUI, sharing each explicit light/dark PNG. */
fun currentLiveUpdateIconResId(context: Context): Int {
    val dark = when (AppIconManager.currentMode(context)) {
        AppIconMode.LIGHT -> false
        AppIconMode.DARK -> true
        AppIconMode.FOLLOW_DARK_MODE -> AppIconManager.currentDarkTheme(context)
    }
    return when (AppIconManager.currentStyle(context)) {
        AppIconStyle.MINIMAL -> if (dark) {
            com.xiaomanjun.sleepdownschedule.R.drawable.ic_kejian_minimal
        } else {
            com.xiaomanjun.sleepdownschedule.R.drawable.ic_kejian_minimal
        }
        AppIconStyle.KANBAN -> if (dark) {
            com.xiaomanjun.sleepdownschedule.R.drawable.ic_kejian_calendar
        } else {
            com.xiaomanjun.sleepdownschedule.R.drawable.ic_kejian_calendar
        }
    }
}

object AppIconManager {
    private const val PreferencesName = "app_icon_preferences"
    private const val ModeKey = "mode"
    private const val StyleKey = "style"
    private const val FollowsSystemDarkModeKey = "follows_system_dark_mode"
    private const val DarkThemeKey = "dark_theme"
    private const val PaletteKey = "palette"
    private val _paletteRevision = MutableStateFlow(0)
    internal val paletteRevision = _paletteRevision.asStateFlow()
    internal var onIconChanged: (() -> Unit)? = null

    fun currentDarkTheme(context: Context): Boolean = if (
        preferences(context).getBoolean(FollowsSystemDarkModeKey, true)
    ) {
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    } else preferences(context).getBoolean(DarkThemeKey, false)

    fun currentMode(context: Context): AppIconMode {
        val stored = preferences(context).getString(
            ModeKey,
            AppIconMode.FOLLOW_DARK_MODE.name
        )
        return runCatching { AppIconMode.valueOf(stored.orEmpty()) }
            .getOrDefault(AppIconMode.FOLLOW_DARK_MODE)
    }

    fun currentStyle(context: Context): AppIconStyle {
        val stored = preferences(context).getString(
            StyleKey,
            AppIconStyle.KANBAN.name
        )
        return runCatching { AppIconStyle.valueOf(stored.orEmpty()) }
            .getOrDefault(AppIconStyle.KANBAN)
    }

    fun backupPreferences(context: Context): BackupAppIconPreferences {
        val storage = preferences(context)
        return BackupAppIconPreferences(
            mode = currentMode(context).name,
            style = currentStyle(context).name,
            followsSystemDarkMode = storage.getBoolean(FollowsSystemDarkModeKey, true),
            darkTheme = storage.getBoolean(DarkThemeKey, false)
        )
    }

    fun applyBackupPreferences(context: Context, backup: BackupAppIconPreferences) {
        val mode = runCatching { AppIconMode.valueOf(backup.mode) }
            .getOrElse { throw IllegalArgumentException("未知 app icon mode: ${backup.mode}") }
        val style = runCatching { AppIconStyle.valueOf(backup.style) }
            .getOrDefault(AppIconStyle.KANBAN)
        val committed = preferences(context).edit()
            .putString(ModeKey, mode.name)
            .putString(StyleKey, style.name)
            .putBoolean(FollowsSystemDarkModeKey, backup.followsSystemDarkMode)
            .putBoolean(DarkThemeKey, backup.darkTheme)
            .remove(PaletteKey)
            .commit()
        check(committed) { "无法提交 app icon preferences" }
        _paletteRevision.update { it + 1 }
        applyStoredMode(context)
    }

    fun setMode(context: Context, mode: AppIconMode) {
        preferences(context).edit {
            putString(ModeKey, mode.name)
            remove(PaletteKey)
        }
        _paletteRevision.update { it + 1 }
        applyStoredMode(context)
    }

    fun setStyle(context: Context, style: AppIconStyle) {
        preferences(context).edit {
            putString(StyleKey, style.name)
            remove(PaletteKey)
        }
        _paletteRevision.update { it + 1 }
        applyStoredMode(context)
    }

    internal fun palette(context: Context): LauncherPalette =
        LauncherPalette.entries.firstOrNull { it.name == preferences(context).getString(PaletteKey, null) }
            ?: LauncherPalette.FOLLOW

    internal fun setPalette(context: Context, palette: LauncherPalette) {
        preferences(context).edit { putString(PaletteKey, palette.name) }
        _paletteRevision.update { it + 1 }
        // The process lifecycle publishes the alias after leaving the visible task.
    }

    fun syncAppearance(
        context: Context,
        followsSystemDarkMode: Boolean,
        darkTheme: Boolean
    ) {
        preferences(context).edit {
            putBoolean(FollowsSystemDarkModeKey, followsSystemDarkMode)
            putBoolean(DarkThemeKey, darkTheme)
        }
    }

    fun applyStoredMode(context: Context) {
        val preferences = preferences(context)
        val desired = palette(context).alias ?: resolveLauncherAlias(
            mode = currentMode(context),
            style = currentStyle(context),
            followsSystemDarkMode = preferences.getBoolean(FollowsSystemDarkModeKey, true),
            darkTheme = preferences.getBoolean(DarkThemeKey, false)
        )
        val packageManager = context.packageManager
        fun component(alias: LauncherAlias) = ComponentName(context.packageName, launcherAliasClassName(alias))
        try {
            val updates = launcherAliasUpdates(desired) { packageManager.getComponentEnabledSetting(component(it)) }
            if (updates.isEmpty()) return
            packageManager.setComponentEnabledSettings(updates.map { (alias, state) ->
                PackageManager.ComponentEnabledSetting(component(alias), state, PackageManager.DONT_KILL_APP)
            })
        } catch (error: SecurityException) {
            Log.w("SleepDownAppIcon", "Device rejected launcher icon update", error)
            return
        } catch (error: IllegalArgumentException) {
            Log.w("SleepDownAppIcon", "Launcher components could not be updated", error)
            return
        }
        refreshAppNotificationIcons(context)
        onIconChanged?.invoke()
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PreferencesName, Context.MODE_PRIVATE)
}
