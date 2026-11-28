package cn.scvtc.campus

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class CampusSyncStatusTest {
    @Test
    fun gradesRefreshDoesNotChangeScheduleProgressOrLastSuccess() {
        val prefs = memoryPreferences()
        val schedule = CampusSyncStatus.schedule
        val academic = CampusSyncStatus.academic
        val account = "student"

        schedule.begin(prefs, account)
        schedule.phase(SyncStage.WRITING, "正在保存课表")
        val writing = schedule.state.value
        academic.begin(prefs, account)
        academic.phase(SyncStage.READING, "正在读取成绩")
        assertTrue(academic.state.value.busy)
        assertEquals(writing, schedule.state.value)

        schedule.success(prefs, 100)
        val savedSchedule = schedule.state.value
        assertEquals(SyncStage.READING, academic.state.value.stage)
        academic.partial(prefs, 200, "仅更新了成绩")
        assertEquals(SyncStage.PARTIAL, academic.state.value.stage)
        assertEquals(savedSchedule, schedule.state.value)

        academic.begin(prefs, account)
        academic.success(prefs, 300)
        assertEquals(300L, academic.state.value.lastSuccess)
        schedule.restore(prefs, account)
        assertEquals(savedSchedule, schedule.state.value)
        assertFalse(schedule.state.value.busy)
    }

    @Test
    fun restoringCacheKeepsTimestampsByAccountAndDomain() {
        val prefs = memoryPreferences()
        val schedule = CampusSyncStatus("课表")
        val academic = CampusSyncStatus("成绩与学分")
        schedule.begin(prefs, "student-a")
        schedule.success(prefs, 100)
        academic.begin(prefs, "student-a")
        academic.success(prefs, 200)

        val restoredSchedule = CampusSyncStatus("课表")
        val restoredAcademic = CampusSyncStatus("成绩与学分")
        restoredSchedule.restore(prefs, "student-a")
        restoredAcademic.restore(prefs, "student-a")
        assertEquals(SyncStage.CACHE, restoredSchedule.state.value.stage)
        assertEquals(100L, restoredSchedule.state.value.lastSuccess)
        assertEquals(200L, restoredAcademic.state.value.lastSuccess)
        assertEquals(schedule.state.value.lastAttempt, restoredSchedule.state.value.lastAttempt)

        restoredSchedule.restore(prefs, "student-b")
        assertEquals(SyncStage.NONE, restoredSchedule.state.value.stage)
        assertEquals(0L, restoredSchedule.state.value.lastSuccess)
        restoredSchedule.restore(prefs, "student-a")
        assertEquals(100L, restoredSchedule.state.value.lastSuccess)
    }

    private fun memoryPreferences(): SharedPreferences {
        val saved = mutableMapOf<String, Long>()
        return proxy(SharedPreferences::class.java) { _, method, args ->
            when (method) {
                "getLong" -> saved[args[0] as String] ?: args[1]
                "edit" -> {
                    val pending = mutableMapOf<String, Long>()
                    proxy(SharedPreferences.Editor::class.java) { editor, editMethod, editArgs ->
                        when (editMethod) {
                            "putLong" -> {
                                pending[editArgs[0] as String] = editArgs[1] as Long
                                editor
                            }
                            "apply" -> saved.putAll(pending)
                            else -> error(editMethod)
                        }
                    }
                }
                else -> error(method)
            }
        }
    }

    private fun <T : Any> proxy(type: Class<T>, call: (Any, String, Array<out Any?>) -> Any?): T =
        type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
            call(proxy, method.name, args.orEmpty())
        })!!
}
