package com.xiaomanjun.sleepdownschedule.core.identity

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AppIconModeTest {
    @Test
    fun factoryLauncherAlreadyMatchesDefaultStyleAndRetainsAllAliases() {
        val manifest = File("src/main/AndroidManifest.xml")
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
        val nodes = document.getElementsByTagName("activity-alias")
        val aliases = (0 until nodes.length).map { nodes.item(it) as org.w3c.dom.Element }
            .filter { it.getAttribute("android:name").startsWith(".Launcher") }
        val enabled = aliases.filter { it.getAttribute("android:enabled") == "true" }.single()
        val expected = resolveLauncherAlias(AppIconMode.FOLLOW_DARK_MODE, AppIconStyle.KANBAN, true, false)
        assertEquals(expected.classSuffix, enabled.getAttribute("android:name"))
        assertEquals(expected, defaultLauncherAlias)
        assertEquals(LauncherAlias.entries.map { it.classSuffix }.toSet(), aliases.map { it.getAttribute("android:name") }.toSet())
    }

    @Test
    fun firstInstallationNeedsNoComponentWrites() {
        assertEquals(emptyMap<LauncherAlias, Int>(), launcherAliasUpdates(defaultLauncherAlias) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        })
    }

    @Test
    fun changingFromFactoryIconOnlyTouchesTheTwoAffectedAliases() {
        assertEquals(
            mapOf(
                defaultLauncherAlias to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                LauncherAlias.MINIMAL_DARK to PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            ),
            launcherAliasUpdates(LauncherAlias.MINIMAL_DARK) { PackageManager.COMPONENT_ENABLED_STATE_DEFAULT },
        )
    }

    @Test
    fun returningToFactoryIconRepairsPersistedOverridesInTheSameBatch() {
        val overrides = mapOf(
            defaultLauncherAlias to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            LauncherAlias.MINIMAL_DARK to PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        )
        assertEquals(
            mapOf(
                defaultLauncherAlias to PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                LauncherAlias.MINIMAL_DARK to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            ),
            launcherAliasUpdates(defaultLauncherAlias) {
                overrides[it] ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            },
        )
    }
    @Test
    fun launcherAliasClassNameUsesNamespaceInsteadOfVariantApplicationId() {
        assertEquals(
            "com.xiaomanjun.sleepdownschedule.LauncherFollow",
            launcherAliasClassName(LauncherAlias.MINIMAL_FOLLOW)
        )
        assertEquals(
            "com.xiaomanjun.sleepdownschedule.LauncherKanbanFollow",
            launcherAliasClassName(LauncherAlias.KANBAN_FOLLOW)
        )
    }

    @Test
    fun explicitModesIgnoreThemeState() {
        assertEquals(
            LauncherAlias.MINIMAL_LIGHT,
            resolveLauncherAlias(
                AppIconMode.LIGHT,
                AppIconStyle.MINIMAL,
                followsSystemDarkMode = true,
                darkTheme = true
            )
        )
        assertEquals(
            LauncherAlias.MINIMAL_DARK,
            resolveLauncherAlias(
                AppIconMode.DARK,
                AppIconStyle.MINIMAL,
                followsSystemDarkMode = true,
                darkTheme = false
            )
        )
        assertEquals(
            LauncherAlias.KANBAN_LIGHT,
            resolveLauncherAlias(
                AppIconMode.LIGHT,
                AppIconStyle.KANBAN,
                followsSystemDarkMode = true,
                darkTheme = true
            )
        )
        assertEquals(
            LauncherAlias.KANBAN_DARK,
            resolveLauncherAlias(
                AppIconMode.DARK,
                AppIconStyle.KANBAN,
                followsSystemDarkMode = true,
                darkTheme = false
            )
        )
    }

    @Test
    fun followModeUsesDynamicAliasWhenAppFollowsSystem() {
        assertEquals(
            LauncherAlias.MINIMAL_FOLLOW,
            resolveLauncherAlias(
                AppIconMode.FOLLOW_DARK_MODE,
                AppIconStyle.MINIMAL,
                followsSystemDarkMode = true,
                darkTheme = false
            )
        )
        assertEquals(
            LauncherAlias.KANBAN_FOLLOW,
            resolveLauncherAlias(
                AppIconMode.FOLLOW_DARK_MODE,
                AppIconStyle.KANBAN,
                followsSystemDarkMode = true,
                darkTheme = false
            )
        )
    }

    @Test
    fun followModeUsesAppThemeWhenDarkModeIsManual() {
        assertEquals(
            LauncherAlias.MINIMAL_LIGHT,
            resolveLauncherAlias(
                AppIconMode.FOLLOW_DARK_MODE,
                AppIconStyle.MINIMAL,
                followsSystemDarkMode = false,
                darkTheme = false
            )
        )
        assertEquals(
            LauncherAlias.MINIMAL_DARK,
            resolveLauncherAlias(
                AppIconMode.FOLLOW_DARK_MODE,
                AppIconStyle.MINIMAL,
                followsSystemDarkMode = false,
                darkTheme = true
            )
        )
        assertEquals(
            LauncherAlias.KANBAN_LIGHT,
            resolveLauncherAlias(
                AppIconMode.FOLLOW_DARK_MODE,
                AppIconStyle.KANBAN,
                followsSystemDarkMode = false,
                darkTheme = false
            )
        )
        assertEquals(
            LauncherAlias.KANBAN_DARK,
            resolveLauncherAlias(
                AppIconMode.FOLLOW_DARK_MODE,
                AppIconStyle.KANBAN,
                followsSystemDarkMode = false,
                darkTheme = true
            )
        )
    }
}
