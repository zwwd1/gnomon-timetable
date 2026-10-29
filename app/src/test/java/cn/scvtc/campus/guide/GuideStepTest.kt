package cn.scvtc.campus.guide

import org.junit.Assert.assertEquals
import org.junit.Test

class GuideStepTest {
    @Test fun readingCannotAdvanceUntilExplicitlyChecked() {
        assertEquals(GuideStep.Notice, GuideStep.Notice.afterReading(false))
        assertEquals(GuideStep.Readiness, GuideStep.Notice.afterReading(true))
    }
    @Test fun acknowledgedReaderSkipsRepeatNoticeAndSavedLessonResumes() {
        assertEquals(GuideStep.Notice, GuideStep.afterWelcome(false))
        assertEquals(GuideStep.Readiness, GuideStep.afterWelcome(true))
        assertEquals(GuideStep.Lessons, GuideStep.initial(3, true))
        assertEquals(GuideStep.Welcome, GuideStep.initial(0, true))
    }
    @Test fun unreadNoticeCannotBeBypassedBySavedLesson() {
        assertEquals(GuideStep.Welcome, GuideStep.initial(3, false))
    }
    @Test fun backFromCompletionReturnsToLessons() {
        assertEquals(GuideStep.Lessons, GuideStep.Complete.back())
        assertEquals(GuideStep.Notice, GuideStep.Readiness.back())
    }
}
