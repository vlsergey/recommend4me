package io.github.vlsergey.recommend4me.source.ao3

import java.time.Instant
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.jsoup.Jsoup

class Ao3TimeZonesTest {
    @Test
    fun `the Eastern time of an archived comment is on the next day in UTC`() {
        val html = javaClass.getResource("/source-ao3/pages/comment-282123784-date.html")!!.readText()
        val posted = Jsoup.parse(html).selectFirst("span.posted.datetime")!!
        assertEquals(Instant.parse("2020-02-19T00:20:00Z"), Ao3TimeZones.read(posted))
    }

    @Test
    fun `the same comment read in different archive preferences has one instant`() {
        // Comment 1278250446 in comments.html was captured in UTC. Compare its local times, not edited pages.
        val posted = Instant.parse("2026-08-03T22:41:00Z")
        assertEquals(posted, instant("2026-08-03T18:41", "Eastern Time (US & Canada)", "EDT"))
        assertEquals(posted, instant("2026-08-04T00:41", "Belgrade", "CEST"))
        assertEquals(posted, instant("2026-08-04T04:11", "Chennai", "IST"))
        assertEquals(posted, instant("2026-08-04T04:26", "Asia/Kathmandu", "+0545"))
        assertEquals(posted, instant("2026-08-04T04:26", "", "+0545"))
    }

    @Test
    fun `the zone name distinguishes regions sharing the same abbreviation`() {
        assertEquals(
            Instant.parse("2026-01-01T18:00:00Z"),
            instant("2026-01-01T12:00", "Central Time (US & Canada)", "CST"),
        )
        assertEquals(Instant.parse("2026-01-01T04:00:00Z"), instant("2026-01-01T12:00", "Beijing", "CST"))
        assertNull(instant("2026-01-01T12:00", "", "CST"))
    }

    @Test
    fun `the two occurrences of the same clock time are an hour apart`() {
        val eastern = "Eastern Time (US & Canada)"
        val repeated = "2026-11-01T01:30"
        assertEquals(Instant.parse("2026-11-01T05:30:00Z"), instant(repeated, eastern, "EDT"))
        assertEquals(Instant.parse("2026-11-01T06:30:00Z"), instant(repeated, eastern, "EST"))
        assertEquals(Instant.parse("2026-11-01T06:30:00Z"), instant(repeated, eastern, "-05"))
        assertNull(instant(repeated, eastern, ""))
        assertNull(instant("2026-03-08T02:30", eastern, "EST"))
    }

    private fun instant(clock: String, title: String, abbreviation: String) =
        Ao3TimeZones.instant(LocalDateTime.parse(clock), title, abbreviation)
}
