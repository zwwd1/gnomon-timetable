package cn.scvtc.campus.guide

/** Trim the empty lead-in/outro. Native course morphs still run at one millisecond per millisecond. */
internal fun guideSceneLeadMillis(page: Int, variant: Int): Int =
    if (page == 1 && variant == 2) 1650 else 220

internal fun guideSceneDurationMillis(page: Int, variant: Int, warm: Boolean): Int {
    if (page == 1 && variant == 1) return 3000
    val sourceEnd = when (page) {
        0 -> if (variant == 1) 3000 else 2800
        1 -> if (variant == 0) 3300 else if (warm) 5200 else 4300
        2 -> when (variant) { 0 -> 4400; 1 -> if (warm) 5000 else 4300; else -> 3400 }
        3 -> when (variant) { 0 -> 4100; 1 -> 3200; else -> 3300 }
        4 -> 3300
        else -> when (variant) { 0 -> 3300; 1 -> 3000; else -> 3400 }
    }
    return sourceEnd - guideSceneLeadMillis(page, variant)
}

internal fun guideSceneSourceTime(page: Int, variant: Int, elapsed: Float): Float =
    elapsed + if (page == 1 && variant == 1) 3000f else guideSceneLeadMillis(page, variant).toFloat()

/** Reduced motion shows the result or selected value, not a half-completed gesture. */
internal fun guideReducedSceneElapsed(page: Int, variant: Int, warm: Boolean): Float {
    val source = when (page) {
        1 -> when (variant) { 0 -> 1700f; 1 -> 4700f; else -> if (warm) 4650f else 3700f }
        2 -> when (variant) { 0 -> 2500f; 1 -> 2400f; else -> 2850f }
        3 -> if (variant == 0) 3400f else 2100f
        else -> 1900f
    }
    return source - if (page == 1 && variant == 1) 3000f else guideSceneLeadMillis(page, variant).toFloat()
}

internal val GuidePeriodStarts = listOf("08:30","09:25","10:30","11:25","14:00","14:55","15:50","16:45","19:20","20:15")
internal val GuidePeriodEnds = listOf("09:15","10:10","11:15","12:10","14:45","15:40","16:35","17:30","20:05","21:00")

