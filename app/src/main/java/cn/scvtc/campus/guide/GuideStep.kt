package cn.scvtc.campus.guide

/** Usage acknowledgment is separate from the application's privacy/terms acceptance. */
internal enum class GuideStep {
    Welcome, Notice, Readiness, Lessons, Complete;

    fun afterReading(checked: Boolean): GuideStep =
        if (this == Notice && checked) Readiness else this

    fun back(): GuideStep = when (this) {
        Welcome -> Welcome
        Notice -> Welcome
        Readiness -> Notice
        Lessons -> Readiness
        Complete -> Lessons
    }

    companion object {
        fun afterWelcome(alreadyRead: Boolean) = if (alreadyRead) Readiness else Notice
        fun initial(savedPage: Int, alreadyRead: Boolean) = if (savedPage > 0 && alreadyRead) Lessons else Welcome
    }
}
