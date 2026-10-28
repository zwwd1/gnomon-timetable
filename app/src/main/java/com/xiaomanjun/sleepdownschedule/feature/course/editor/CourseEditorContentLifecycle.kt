package com.xiaomanjun.sleepdownschedule.feature.course.editor

/** Keep already measured content until the shell's closing handoff finishes. */
internal fun courseEditorContentMounted(
    phase: CourseEditorOverlayPhase,
    measuredForm: Boolean,
    readOnlyDetail: Boolean
): Boolean = when (phase) {
    CourseEditorOverlayPhase.Preparing,
    CourseEditorOverlayPhase.Opening,
    CourseEditorOverlayPhase.Open,
    CourseEditorOverlayPhase.Closing -> measuredForm || readOnlyDetail
    CourseEditorOverlayPhase.Idle,
    CourseEditorOverlayPhase.Disposing -> false
}
