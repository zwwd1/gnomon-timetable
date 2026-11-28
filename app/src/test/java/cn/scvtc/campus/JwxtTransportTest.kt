package cn.scvtc.campus

import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs the actual HTTP/JSON adapter with synthetic read-only school responses. */
class JwxtTransportTest {
    private val account = "2026000001"
    private val student = """{"code":200,"data":{"rows":[{"xh":"2026000001","xm":"Fixture"}]}}"""
    private fun api(location: String? = null, reply: (Request) -> Pair<Int,String>) = JwxtApi(
        OkHttpClient.Builder().followRedirects(false).addInterceptor { chain ->
            val (code, body) = reply(chain.request())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("fixture").apply { if (location != null) header("Location", location) }
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
    )
    private fun row(id: Int, studentCode: String = account) =
        """{"studentScoreSummaryId":"$id","studentCode":"$studentCode","courseName":"Fixture course $id","studentScoreFinalValue":"90","semesterId":"2026-2027-1"}"""
    private fun page(total: Int, rows: List<String>) =
        """{"code":200,"data":{"total":$total,"rows":[${rows.joinToString(",")}]}}"""

    @Test fun serviceReadsCompletePaginationBeforeReturning() = runBlocking {
        var calls = 0
        val a = api {
            calls++
            200 to if (calls == 1) page(101, (1..100).map { row(it) }) else page(101, listOf(row(101)))
        }
        val value = a.service("grades", account, "2026-2027-1")
        assertEquals(2, calls)
        assertEquals(101, value.records.size)
        assertTrue(value.full)
        assertFalse(value.emptyConfirmed)
    }

    @Test fun confirmedEmptyResultIsDifferentFromIncompletePagination() = runBlocking {
        val value = api { 200 to page(0, emptyList()) }.service("grades", account, "2026-2027-1")
        assertTrue(value.full)
        assertTrue(value.emptyConfirmed)
        assertTrue(value.records.isEmpty())
    }

    @Test fun changingTotalDoesNotReturnPartialRecords() = runBlocking {
        var calls = 0
        val a = api { calls++; 200 to if (calls == 1) page(101, (1..100).map { row(it) }) else page(102, listOf(row(101))) }
        assertTrue(runCatching { a.service("grades", account, "2026-2027-1") }.isFailure)
        assertEquals(2, calls)
    }

    @Test fun repeatedPageIsRejected() = runBlocking {
        var calls = 0
        val a = api { calls++; 200 to if (calls == 1) page(101, (1..100).map { row(it) }) else page(101, listOf(row(100))) }
        assertTrue(runCatching { a.service("grades", account, "2026-2027-1") }.isFailure)
    }

    @Test fun anotherStudentsRecordIsNeverAccepted() = runBlocking {
        val a = api { 200 to page(1, listOf(row(1, "2026000002"))) }
        assertTrue(runCatching { a.service("grades", account, "2026-2027-1") }.isFailure)
    }

    @Test fun oversizedEnvelopeDoesNotTriggerAuthenticationRetry() = runBlocking {
        var recoveries = 0
        val session = JwxtSessionManager(api { 200 to (" ".repeat(3_000_001) + student) }) { recoveries++ }
        assertTrue(runCatching { session.verifiedStudent(account) }.isFailure)
        assertEquals(0, recoveries)
    }

    @Test fun serviceOutageIsNotMistakenForExpiredPassword() = runBlocking {
        var recoveries = 0
        val session = JwxtSessionManager(api { 503 to "<html>temporarily unavailable</html>" }) { recoveries++ }
        val error = runCatching { session.verifiedStudent(account) }.exceptionOrNull()
        assertTrue(error is JwxtServiceUnavailable)
        assertEquals(0, recoveries)
    }

    @Test fun expiredSessionGetsOnlyOneVerifiedRecovery() = runBlocking {
        var calls = 0
        var recoveries = 0
        val session = JwxtSessionManager(api { calls++; if (calls == 1) 510 to """{"code":51000010}""" else 200 to student }) { recoveries++ }
        assertEquals(account, session.verifiedStudent(account).account)
        assertEquals(2, calls)
        assertEquals(1, recoveries)
    }

    @Test fun unrelatedRedirectAndNotModifiedDoNotTriggerLoginRecovery() = runBlocking {
        val cases = listOf(
            304 to null,
            302 to null,
            302 to "https://gateway.example.test/cas/login",
            302 to "http://cas.scvtc.edu.cn/cas/login",
        )
        for ((status, location) in cases) {
            var recoveries = 0
            val session = JwxtSessionManager(api(location) { status to "" }) { recoveries++ }
            assertTrue(runCatching { session.verifiedStudent(account) }.exceptionOrNull() is JwxtServiceUnavailable)
            assertEquals(0, recoveries)
        }
    }

    @Test fun officialLoginRedirectStillRecoversOnce() = runBlocking {
        for (location in listOf("https://cas.scvtc.edu.cn/cas/H5/index.html", "/jwgr/api/api/cas/login")) {
            var calls = 0
            var recoveries = 0
            val session = JwxtSessionManager(api(location) { if (++calls == 1) 302 to "" else 200 to student }) {
                recoveries++
            }
            assertEquals(account, session.verifiedStudent(account).account)
            assertEquals(1, recoveries)
        }
    }

    @Test fun cancellationStopsCallWithoutWaitingForBlockedTransport() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val client = OkHttpClient.Builder().eventListener(object : EventListener() {
            override fun canceled(call: Call) { cancelled.countDown() }
        }).addInterceptor { chain ->
            started.countDown()
            if (!release.await(5, TimeUnit.SECONDS)) throw IOException("fixture timeout")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                .message("fixture").body(student.toResponseBody("application/json".toMediaType())).build()
        }.build()
        try {
            val job = launch(Dispatchers.Default) { JwxtApi(client).student(account) }
            assertTrue(withContext(Dispatchers.IO) { started.await(3, TimeUnit.SECONDS) })
            withTimeout(1000) { job.cancelAndJoin() }
            assertTrue(cancelled.await(1, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            client.dispatcher.executorService.shutdown()
        }
    }
}
