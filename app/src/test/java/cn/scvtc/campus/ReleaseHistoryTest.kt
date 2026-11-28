package cn.scvtc.campus

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseHistoryTest {
    @Test
    fun publishedPrereleasesKeepTheirVersionAndNotesInHistory() {
        val history = ReleaseHistory.parse(
            """
            [
              {"tag_name":"v1.2.24","draft":true,"body":"Unpublished"},
              {"tag_name":"V1.2.23-rc1","prerelease":true,"published_at":"2026-11-28T04:00:00Z","body":" RC notes "},
              {"tag_name":"v1.2.23-beta2","prerelease":true},
              {"tag_name":"v1.2.22","body":"Stable notes"}
            ]
            """.trimIndent(),
            github = true
        )
        assertEquals(listOf("1.2.23-rc1", "1.2.23-beta2", "1.2.22"), history.map { it.version })
        assertEquals(ReleaseHistoryEntry("1.2.23-rc1", "2026-11-28", "RC notes"), history.first())
    }
}
