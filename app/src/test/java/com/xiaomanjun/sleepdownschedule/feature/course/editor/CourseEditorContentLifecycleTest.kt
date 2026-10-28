package com.xiaomanjun.sleepdownschedule.feature.course.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseEditorContentLifecycleTest {
    @Test fun measuredContentSurvivesClosingUntilDisposal() {
        assertTrue(courseEditorContentMounted(CourseEditorOverlayPhase.Closing, true, false))
        assertFalse(courseEditorContentMounted(CourseEditorOverlayPhase.Disposing, true, false))
    }
    @Test fun readOnlyDetailJoinsOpeningWithoutMountingAnEditor() {
        assertTrue(courseEditorContentMounted(CourseEditorOverlayPhase.Opening, false, true))
        assertFalse(courseEditorContentMounted(CourseEditorOverlayPhase.Opening, false, false))
    }
}
