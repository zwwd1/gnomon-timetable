package com.xiaomanjun.sleepdownschedule

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters

/** Local recording fixture; this component is absent from production variants. */
class BenchmarkGuideReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.xiaomanjun.sleepdownschedule.benchmark.PREPARE_GUIDE" ||
            !BuildConfig.APPLICATION_ID.endsWith(".benchmark")) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = (context.applicationContext as CourseScheduleApp).repository
                repository.ensureDefaults()
                val snapshot = repository.activeSnapshot()
                // Never repurpose a benchmark checkout containing anything other than our fixture.
                if (snapshot.courses.any { it.note != "本机操作录制示例" }) {
                    pending.resultCode = Activity.RESULT_CANCELED
                    return@launch
                }
                val today = LocalDate.now()
                val config = snapshot.config.copy(currentWeek = 1, autoCurrentWeek = false,
                    termStartDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString(),
                    notificationsEnabled = false, wallpaperUri = null,
                    defaultWallpaperStyle = DefaultWallpaperStyle.NONE,
                    followSystemDarkMode = false, darkMode = intent.getBooleanExtra("dark", false))
                repository.saveConfig(config, defaultPeriods(config.id))
                if (snapshot.courses.isEmpty()) repository.addCourse(CourseEntity(
                    name = "高等数学", teacher = "示例教师", location = "教学楼 A203",
                    weekday = today.dayOfWeek.value, periods = listOf(1, 2), weeks = (1..20).toList(),
                    weekParity = WeekParity.ALL, note = "本机操作录制示例", scheduleId = config.id))
                pending.resultCode = Activity.RESULT_OK
            } finally { pending.finish() }
        }
    }
}
