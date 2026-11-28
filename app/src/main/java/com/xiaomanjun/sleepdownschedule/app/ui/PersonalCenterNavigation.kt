package com.xiaomanjun.sleepdownschedule.app.ui

import com.xiaomanjun.sleepdownschedule.R

enum class SettingsPage { Root, General, LiquidGlass, Widgets, AiImport, DayAgent, Schedule, AutoRefreshSchedule, Notifications, ScheduleManager, BackupRestore, BackupPreview, About, Changelog, Donate, PrivacyPolicy, Updates, TimetableImport, TimetableExport, ProjectWeb }

internal enum class PersonalCenterEntry(
    val title: String,
    val summary: String,
    val iconRes: Int,
    val page: SettingsPage? = null
) {
    Campus("校园账号与课表同步", "绑定教务账号、刷新频率与同步状态", R.drawable.ic_school_import, SettingsPage.AutoRefreshSchedule),
    Schedule("当前课表设置", "调整周数、作息节次与显示规则", R.drawable.ic_timetable_dock, SettingsPage.Schedule),
    Notifications("通知与实时活动", "上课提醒、课前通知与实况窗", R.drawable.ic_live_dot, SettingsPage.Notifications),
    Grades("成绩与学分", "按学期查看成绩与毕业学分进度", R.drawable.ic_agent_overview),
    General("主题与交互偏好", "深浅色外观、动画与操作习惯", R.drawable.ic_tune, SettingsPage.General),
    Widgets("桌面小组件", "预览样式与调整壁纸对比度", R.drawable.ic_day_view, SettingsPage.Widgets),
    AiImport("AI 服务配置", "设置智能导入与助理共用的模型接口", R.drawable.ic_ai_import, SettingsPage.AiImport),
    DayAgent("AI 助理", "管理日视图助手、天气与每日提醒", R.drawable.ic_agent_settings, SettingsPage.DayAgent),
    Backup("数据管理与备份", "导出导入课表、本地及 WebDAV 备份", R.drawable.ic_material_backup, SettingsPage.BackupRestore),
    About("关于与更新", "检查新版、更新日志与项目地址", R.drawable.ic_history, SettingsPage.About),
    Guide("使用指南", "图文演示：导课表、备份与作息设置", R.drawable.ic_courses);

    fun open(onPageChange: (SettingsPage) -> Unit, onGrades: () -> Unit, onGuide: () -> Unit) {
        when (this) {
            Grades -> onGrades()
            Guide -> onGuide()
            else -> onPageChange(checkNotNull(page))
        }
    }
}

internal data class PersonalCenterGroup(val title: String, val entries: List<PersonalCenterEntry>)

internal fun personalCenterGroups(dock: List<String>): List<PersonalCenterGroup> =
    listOf(
        PersonalCenterGroup("教务与学习", buildList {
            add(PersonalCenterEntry.Schedule)
            add(PersonalCenterEntry.Notifications)
            if ("grades" !in dock) add(PersonalCenterEntry.Grades)
        }),
        PersonalCenterGroup("外观与课表", listOf(PersonalCenterEntry.General, PersonalCenterEntry.Widgets)),
        PersonalCenterGroup("智能助手", listOf(PersonalCenterEntry.AiImport, PersonalCenterEntry.DayAgent)),
        PersonalCenterGroup("数据与关于", listOf(PersonalCenterEntry.Backup, PersonalCenterEntry.About, PersonalCenterEntry.Guide))
    )

internal data class TabletSettingsNavigationState(
    val rootPage: SettingsPage = SettingsPage.General,
    val detailPages: List<SettingsPage> = emptyList()
) {
    val displayedPage: SettingsPage
        get() = detailPages.lastOrNull() ?: rootPage

    fun selectRoot(page: SettingsPage): TabletSettingsNavigationState = when (page) {
        SettingsPage.Root -> TabletSettingsNavigationState()
        SettingsPage.Changelog -> TabletSettingsNavigationState(SettingsPage.About)
        SettingsPage.Updates -> TabletSettingsNavigationState(SettingsPage.About, listOf(page))
        SettingsPage.TimetableImport, SettingsPage.TimetableExport ->
            TabletSettingsNavigationState(SettingsPage.BackupRestore, listOf(page))
        else -> TabletSettingsNavigationState(page)
    }

    fun pushDetail(page: SettingsPage): TabletSettingsNavigationState =
        if (page == displayedPage) this else copy(detailPages = detailPages + page)

    fun popDetail(): TabletSettingsNavigationState =
        if (detailPages.isEmpty()) this else copy(detailPages = detailPages.dropLast(1))
}
