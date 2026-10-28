package cn.scvtc.campus.guide

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

@Composable
internal fun GuideExampleCourse(modifier: Modifier) {
    val course = remember { com.xiaomanjun.sleepdownschedule.model.CourseEntity(
        id = -9001, name = "高等数学", teacher = "示例教师", location = "教学楼 A203",
        weekday = 3, periods = listOf(1), weeks = (1..18).toList(),
        weekParity = com.xiaomanjun.sleepdownschedule.model.WeekParity.ALL, note = null) }
    val periods = remember { listOf(com.xiaomanjun.sleepdownschedule.model.PeriodEntity(1, "08:30", "09:15")) }
    val config = remember { com.xiaomanjun.sleepdownschedule.model.defaultConfig().copy(courseCardGlassEnabled = false) }
    androidx.compose.foundation.layout.Box(modifier) {
        com.xiaomanjun.sleepdownschedule.feature.home.day.CourseCard(course, periods,
            showWeeks = false, cardColor = Color(0xFFD6E9FF), config = config, enableSharedTransition = false)
    }
}
