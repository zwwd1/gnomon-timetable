package com.xiaomanjun.sleepdownschedule.app.state

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shares storage preparation between the Application, launch UI, and ViewModels. */
internal class ScheduleStartup(private val initialize: suspend () -> Unit) {
    private val mutex = Mutex()
    private var ready = false

    suspend fun prepare() = mutex.withLock {
        if (!ready) {
            initialize()
            ready = true
        }
    }
}

internal enum class FirstUseRoute { Guide, ExistingSchedule, ExternalImport, PreviouslyOffered }

internal fun firstUseRoute(
    previouslyOffered: Boolean,
    hasExternalImport: Boolean,
    hasSchoolAccount: Boolean,
    hasCourses: Boolean,
    scheduleCount: Int,
): FirstUseRoute = when {
    hasExternalImport -> FirstUseRoute.ExternalImport
    previouslyOffered -> FirstUseRoute.PreviouslyOffered
    hasSchoolAccount || hasCourses || scheduleCount > 1 -> FirstUseRoute.ExistingSchedule
    else -> FirstUseRoute.Guide
}
