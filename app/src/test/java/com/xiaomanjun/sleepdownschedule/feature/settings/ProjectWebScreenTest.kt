package com.xiaomanjun.sleepdownschedule.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProjectWebScreenTest {
    private val initial = "https://github.com/zwwd1/gnomon-timetable"

    @Test
    fun usesTheCurrentHttpsPageAndExtractsItsHost() {
        val current = "https://docs.github.com/en/example?ref=github.com#readme"
        assertEquals(current, resolveExternalProjectUrl(current, initial))
        assertEquals("docs.github.com", extractProjectHost(current))
        assertEquals("github.com", extractProjectHost(initial))
    }

    @Test
    fun fallsBackToInitialUrlWhenCurrentPageIsBlank() {
        assertEquals(initial, resolveExternalProjectUrl("", initial))
        assertEquals(initial, resolveExternalProjectUrl(null, initial))
        assertNull(resolveExternalProjectUrl(" ", ""))
        assertNull(extractProjectHost(""))
    }

    @Test
    fun rejectsUserInfoAndUnsupportedOrMalformedUrlsWithoutFallingBack() {
        val invalid = listOf(
            "https://github.com@evil.example/releases",
            "https://@github.com/",
            "http://github.com/",
            "file:///data/local/index.html",
            "javascript:alert(1)",
            "https:///github.com",
            "https://github.com/invalid path"
        )
        invalid.forEach { url ->
            assertNull(url, extractProjectHost(url))
            assertNull(url, resolveExternalProjectUrl(url, initial))
        }
    }
}
