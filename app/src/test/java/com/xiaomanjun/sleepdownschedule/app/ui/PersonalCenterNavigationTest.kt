package com.xiaomanjun.sleepdownschedule.app.ui

import cn.scvtc.campus.DefaultDockDestinations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalCenterNavigationTest {
    @Test
    fun gradesEntryReturnsToLearningGroupWhenRemovedFromDock() {
        val withGrades = personalCenterGroups(DefaultDockDestinations)
        val withoutGrades = personalCenterGroups(DefaultDockDestinations - "grades")
        assertFalse(withGrades.flatMap { it.entries }.contains(PersonalCenterEntry.Grades))
        assertEquals(withGrades.first().entries + PersonalCenterEntry.Grades, withoutGrades.first().entries)
        assertEquals(withGrades.drop(1), withoutGrades.drop(1))

        var gradesOpened = false
        withoutGrades.first().entries.single { it == PersonalCenterEntry.Grades }.open(
            onPageChange = { error("成绩入口应切换到成绩页面") },
            onGrades = { gradesOpened = true },
            onGuide = { error("成绩入口不应打开使用指南") }
        )
        assertTrue(gradesOpened)
    }

    @Test
    fun sharedEntriesOpenSamePagesOnPhoneAndTablet() {
        val entries = listOf(PersonalCenterEntry.Campus) + personalCenterGroups(DefaultDockDestinations)
            .flatMap { it.entries }.filterNot { it == PersonalCenterEntry.Guide }
        val phone = mutableListOf<SettingsPage>()
        var tablet = TabletSettingsNavigationState().pushDetail(SettingsPage.LiquidGlass)
        for (entry in entries) {
            entry.open({ phone += it }, { error("成绩已在底栏") }, { error("这里仅验证设置页") })
            entry.open({ tablet = tablet.selectRoot(it) }, { error("成绩已在底栏") }, { error("这里仅验证设置页") })
            assertEquals(phone.last(), tablet.displayedPage)
            assertEquals(phone.last(), tablet.rootPage)
            assertTrue(tablet.detailPages.isEmpty())
        }
        assertEquals(
            listOf(
                SettingsPage.AutoRefreshSchedule, SettingsPage.Schedule, SettingsPage.Notifications,
                SettingsPage.General, SettingsPage.Widgets, SettingsPage.AiImport, SettingsPage.DayAgent,
                SettingsPage.BackupRestore, SettingsPage.About
            ),
            phone
        )
    }

    @Test
    fun tabletKeepsParentSelectedAndReturnsFromNestedSettings() {
        val about = TabletSettingsNavigationState().selectRoot(SettingsPage.About)
        val updates = about.pushDetail(SettingsPage.Updates)
        assertEquals(SettingsPage.About, updates.rootPage)
        assertEquals(SettingsPage.Updates, updates.displayedPage)
        assertEquals(about, updates.popDetail())

        val backup = updates.selectRoot(SettingsPage.BackupRestore)
        val preview = backup.pushDetail(SettingsPage.BackupPreview)
        assertEquals(SettingsPage.BackupRestore, preview.rootPage)
        assertEquals(SettingsPage.BackupPreview, preview.displayedPage)
        assertEquals(backup, preview.popDetail())
    }

    @Test
    fun adaptiveActionLayoutsWrapOnCompactWidthAndLargeFontOnly() {
        assertTrue(com.xiaomanjun.sleepdownschedule.core.ui.designsystem.shouldStackPreferenceTail(true, 240f, 1.0f))
        assertFalse(com.xiaomanjun.sleepdownschedule.core.ui.designsystem.shouldStackPreferenceTail(false, 240f, 1.0f))
        assertFalse(com.xiaomanjun.sleepdownschedule.core.ui.designsystem.shouldStackPreferenceTail(true, 360f, 1.0f))
        assertTrue(com.xiaomanjun.sleepdownschedule.core.ui.designsystem.shouldStackPreferenceTail(true, 360f, 1.5f))
        assertFalse(com.xiaomanjun.sleepdownschedule.core.ui.designsystem.shouldStackPreferenceTail(true, 800f, 1.25f))

        assertTrue(com.xiaomanjun.sleepdownschedule.feature.settings.shouldStackCampusCardActions(210f, 1.0f))
        assertFalse(com.xiaomanjun.sleepdownschedule.feature.settings.shouldStackCampusCardActions(300f, 1.0f))
        assertTrue(com.xiaomanjun.sleepdownschedule.feature.settings.shouldStackCampusCardActions(300f, 1.5f))
        assertFalse(com.xiaomanjun.sleepdownschedule.feature.settings.shouldStackCampusCardActions(760f, 1.25f))
    }
}
