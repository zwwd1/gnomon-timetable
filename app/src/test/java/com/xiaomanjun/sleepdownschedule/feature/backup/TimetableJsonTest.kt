package com.xiaomanjun.sleepdownschedule.feature.backup

import com.xiaomanjun.sleepdownschedule.model.*
import com.xiaomanjun.sleepdownschedule.domain.schedule.*
import org.junit.Assert.*
import org.junit.Test

internal fun fileTestArchive(): BackupArchive {
    val config = defaultConfig().copy(morningPeriodCount = 2, noonPeriodCount = 0, afternoonPeriodCount = 0,
        eveningPeriodCount = 0, termStartDate = "2026-09-07", autoCurrentWeek = true,
        scheduleAdjustmentsJson = encodeScheduleAdjustments(listOf(ScheduleAdjustment("2026-09-08"))))
    val snapshot = BackupRoomSnapshot(schedules = listOf(ScheduleProfileEntity(1, "测试课表", true)),
        configs = listOf(config), periods = listOf(PeriodEntity(1, "08:00", "08:45"), PeriodEntity(2, "", "")),
        courses = listOf(CourseEntity(1, "课程", "教师", "教室", 1, listOf(1), listOf(1, 2), WeekParity.ALL, null)),
        periodSchemes = listOf(PeriodSchemeEntity(1, 1, "常用", isActive = true), PeriodSchemeEntity(2, 1, "备用")),
        periodSchemeTimes = listOf(PeriodSchemeTimeEntity(1, 1, "08:00", "08:45"), PeriodSchemeTimeEntity(1, 2, "", ""),
            PeriodSchemeTimeEntity(2, 1, "09:00", "09:45"), PeriodSchemeTimeEntity(2, 2, "10:00", "10:45")))
    return BackupExportMapper.toArchive(BackupSourceMetadata("2026-10-15T00:00:00Z", "1.2.13", 26,
        "cn.scvtc.campus.preview", 39, "Android"), snapshot, BackupPreferences(1))
}

class TimetableJsonTest {
    @Test fun unsetSchemeClocksRoundTripInFullBackupAndTimetableJson() {
        val original = fileTestArchive()
        val schedule = original.data.schedules.single().let { value ->
            value.copy(periodSchemes = value.periodSchemes.map {
                it.copy(morningStartTime = "", noonStartTime = "", afternoonStartTime = "", eveningStartTime = "")
            })
        }
        val archive = original.copy(data = original.data.copy(schedules = listOf(schedule)))
        assertEquals(schedule, BackupCodec.decode(BackupCodec.encode(archive)).data.schedules.single())
        val document = TimetableJsonDocument(metadata = archive.metadata, schedule = schedule)
        assertEquals(schedule, TimetableJsonCodec.decode(TimetableJsonCodec.encode(document)).data.schedules.single())
        val invalid = schedule.copy(periodSchemes = schedule.periodSchemes.map { scheme ->
            scheme.copy(times = scheme.times.map { it.copy(endTime = "") })
        })
        assertTrue(runCatching { TimetableJsonCodec.encode(document.copy(schedule = invalid)) }.isFailure)
    }
    @Test fun jsonRoundTripRetainsTwoSchemesUnknownClockAndAdjustments() {
        val original = fileTestArchive()
        val document = TimetableJsonDocument(metadata = original.metadata, schedule = original.data.schedules.single())
        val text = TimetableJsonCodec.encode(document)
        val restored = TimetableJsonCodec.decode(text)
        assertEquals(original.data.schedules, restored.data.schedules)
        assertFalse(text.contains("password", true))
        assertEquals("", restored.data.schedules.single().periods.last().startTime)
    }
    @Test fun corruptVersionAndMissingPeriodReferenceFailBeforeImportPlan() {
        val original = fileTestArchive()
        val document = TimetableJsonDocument(metadata = original.metadata, schedule = original.data.schedules.single())
        assertTrue(runCatching { TimetableJsonCodec.encode(document.copy(version = 99)) }.isFailure)
        assertTrue(runCatching { TimetableJsonCodec.encode(document.copy(schedule = document.schedule.copy(periods = emptyList()))) }.isFailure)
    }
    @Test fun backupKeepsPresentationAndRejectsInvalidDockWithoutLoadingCredentials() {
        val original = fileTestArchive()
        val preferences = original.preferences.copy(presentation = BackupPresentationPreferences(false,
            listOf("courses", "grades", "settings"), com.xiaomanjun.sleepdownschedule.glass.GlassAppearance().encode()))
        assertEquals(preferences, BackupCodec.decode(BackupCodec.encode(original.copy(preferences = preferences))).preferences)
        assertTrue(runCatching { BackupCodec.encode(original.copy(preferences = preferences.copy(
            presentation = preferences.presentation!!.copy(dock = listOf("unknown"))))) }.isFailure)
    }

    @Test fun decodeStripsUtf8BomAndKeepsValidSchedule() {
        val original = fileTestArchive()
        val schedule = original.data.schedules.single()
        val encoded = TimetableJsonCodec.encode(TimetableJsonDocument(metadata = original.metadata, schedule = schedule))
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + encoded.toByteArray(Charsets.UTF_8)
        val decoded = TimetableJsonCodec.decode(TimetableJsonCodec.decodeUtf8(bomBytes))
        assertEquals(schedule, decoded.data.schedules.single())
    }

    @Test fun decodeUtf8RejectsInvalidByteSequence() {
        val error = runCatching {
            TimetableJsonCodec.decodeUtf8(byteArrayOf(0x7B, 0x80.toByte(), 0xFF.toByte(), 0x7D))
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message?.contains("UTF-8") == true)
    }
}
