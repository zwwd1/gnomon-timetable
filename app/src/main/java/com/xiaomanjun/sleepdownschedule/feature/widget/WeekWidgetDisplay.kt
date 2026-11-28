package com.xiaomanjun.sleepdownschedule.feature.widget

import android.content.Context
import androidx.core.content.edit

internal enum class WeekWidgetDisplay(val label: String, val visibleRows: Int, val courseText: Boolean) {
    STANDARD("标准", 5, true),
    SIX("4×6", 6, true),
    SEVEN("4×7", 7, true),
    SIX_GRAPHIC("4×6 无字", 6, false),
    SEVEN_GRAPHIC("4×7 无字", 7, false)
}

internal fun readWeekWidgetDisplay(context: Context): WeekWidgetDisplay =
    context.getSharedPreferences("gnomon_widget_display", Context.MODE_PRIVATE)
        .getString("week", null)
        ?.let { value -> WeekWidgetDisplay.entries.firstOrNull { it.name == value } }
        ?: WeekWidgetDisplay.STANDARD

internal fun saveWeekWidgetDisplay(context: Context, display: WeekWidgetDisplay) {
    context.getSharedPreferences("gnomon_widget_display", Context.MODE_PRIVATE).edit { putString("week", display.name) }
}
