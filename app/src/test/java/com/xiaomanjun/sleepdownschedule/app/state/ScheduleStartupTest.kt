package com.xiaomanjun.sleepdownschedule.app.state

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ScheduleStartupTest {
    @Test
    fun concurrentCallersOnlyPrepareStorageOnce() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val startup = ScheduleStartup {
            calls++
            entered.complete(Unit)
            release.await()
        }
        val app = async { startup.prepare() }
        entered.await()
        val activity = async { startup.prepare() }
        yield()
        assertTrue(!activity.isCompleted)
        release.complete(Unit)
        app.await()
        activity.await()
        startup.prepare()
        assertEquals(1, calls)
    }

    @Test
    fun storageFailureDoesNotPoisonRetry() = runBlocking {
        var calls = 0
        val startup = ScheduleStartup {
            if (++calls == 1) throw IOException("fixture")
        }
        assertTrue(runCatching { startup.prepare() }.exceptionOrNull() is IOException)
        startup.prepare()
        assertEquals(2, calls)
    }

    @Test
    fun recreationCanRetryAfterCancelledPreparation() = runBlocking {
        var calls = 0
        val entered = CompletableDeferred<Unit>()
        val startup = ScheduleStartup {
            if (++calls == 1) {
                entered.complete(Unit)
                CompletableDeferred<Unit>().await()
            }
        }
        val originalActivity = launch { startup.prepare() }
        entered.await()
        originalActivity.cancelAndJoin()
        startup.prepare()
        assertEquals(2, calls)
    }

    @Test
    fun firstUsePreservesImportAndExistingSchedules() {
        assertEquals(FirstUseRoute.Guide, firstUseRoute(false, false, false, false, 1))
        assertEquals(FirstUseRoute.Guide, firstUseRoute(false, false, false, false, 0))
        assertEquals(FirstUseRoute.PreviouslyOffered, firstUseRoute(true, false, false, false, 1))
        assertEquals(FirstUseRoute.ExternalImport, firstUseRoute(false, true, false, false, 1))
        assertEquals(FirstUseRoute.ExistingSchedule, firstUseRoute(false, false, true, false, 1))
        assertEquals(FirstUseRoute.ExistingSchedule, firstUseRoute(false, false, false, true, 1))
        assertEquals(FirstUseRoute.ExistingSchedule, firstUseRoute(false, false, false, false, 2))
    }
}
