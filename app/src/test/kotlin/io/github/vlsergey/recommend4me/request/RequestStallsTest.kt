package io.github.vlsergey.recommend4me.request

import io.github.vlsergey.recommend4me.background.Background
import io.github.vlsergey.recommend4me.background.HeldBackground
import io.github.vlsergey.recommend4me.background.Rounds
import io.github.vlsergey.recommend4me.folder.DataFolder
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse

/**
 * A request served long is seen while it is served: the stack of every thread written to a file of the data folder —
 * the request's own among them, where it waits —, once in a while however many look; none of a request answered.
 */
class RequestStallsTest {
    private val folder = DataFolder(Files.createTempDirectory("stalls").toString())
    private val requests = SlowRequests(Duration.ofSeconds(1))
    private val stalls = RequestStalls(requests, HeldBackground(), folder)

    @Test
    fun `a request still served is written with every thread's stack, once in a while, none once it is answered`() {
        var seen: Path? = null
        var again: Path? = Path.of("not looked")
        requests.doFilter(MockHttpServletRequest("GET", "/api/status"), MockHttpServletResponse()) { _, _ ->
            seen = stalls.look(Duration.ZERO)
            again = stalls.look(Duration.ZERO)
        }
        val text = Files.readString(assertNotNull(seen))
        val head = text.lineSequence().first()
        assertTrue(head.startsWith("GET /api/status on \"${Thread.currentThread().name}\""), head)
        // The request's thread with its whole stack, down to where it looked
        assertTrue("RequestStallsTest" in text && "SlowRequests.doFilterInternal" in text)
        assertNull(again, "one file in a while")
        assertTrue(requests.servedLongerThan(Duration.ZERO).isEmpty(), "answered, the request is no longer looked at")
        assertEquals(listOf(seen!!.fileName), Files.list(seen!!.parent).use { it.map(Path::getFileName).toList() })
    }

    @Test
    fun `the round of the application looks at the requests served, one begun now not written`() {
        val once =
            object : Background by HeldBackground() {
                // The round gone once, at once
                override fun every(name: String, first: Duration, period: Duration, task: () -> Unit): Rounds {
                    task()
                    return Rounds {}
                }
            }
        val other = DataFolder(Files.createTempDirectory("stalls").toString())
        requests.doFilter(MockHttpServletRequest("GET", "/api/status"), MockHttpServletResponse()) { _, _ ->
            RequestStalls(requests, once, other).start()
        }
        assertTrue(Files.notExists(other.root.resolve("stalls")), "a request begun now is no stall")
    }
}
