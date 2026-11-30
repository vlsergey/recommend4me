package io.github.vlsergey.recommend4me.source.f95zone

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import tools.jackson.databind.json.JsonMapper

class F95ClientTest {

    private val json = JsonMapper.builder().build()

    @Test
    fun `feed items are read`() {
        val page =
            F95Client.parseFeed(
                json.readTree(
                    """{"status":"ok","msg":{"data":[{"thread_id":29654,"title":"Consectetur","creator":"Adipiscing",
                "version":"v0.1.1 Remake","views":827678,"likes":364,"prefixes":[13,7],"tags":[75,107],"rating":2.94,
                "cover":"https:\/\/preview.f95zone.to\/2019\/08\/380899_sc6300.jpg","screens":["a","b"],
                "date":"12 hrs","watched":false,"ignored":false,"new":false,"ts":1790975580}],
                "pagination":{"page":1,"total":306},"count":27500}}"""
                )
            )
        assertEquals(306, page.totalPages)
        val item = page.items.single()
        assertEquals(29654L, item.threadId)
        assertEquals(listOf(13, 7), item.prefixIds)
        assertEquals(listOf("a", "b"), item.screenshotUrls)
        assertEquals("https://preview.f95zone.to/2019/08/380899_sc6300.jpg", item.coverUrl)
        assertEquals(Instant.ofEpochSecond(1790975580), item.updatedAt)
    }

    @Test
    fun `tag and prefix names are read from the page script`() {
        val html =
            """<script>
            var latestUpdates = {"prefixes":{"games":[{"id":1,"name":"Engine","prefixes":[{"id":7,"name":"Ren&#039;Py","class":"pre-renpy"}]},
            {"id":4,"name":"Status","prefixes":[{"id":18,"name":"Completed","class":"label--blue"}]}],
            "comics":[{"id":3,"name":"Other","prefixes":[{"id":43,"name":"Manga"}]}]},
            "tags":{"30":"incest","107":"3dcg"},"options":{"note":"a } in a string"}};
            </script>"""
        val dictionary = F95Client.parseDictionary(html, json)!!
        assertEquals(mapOf(30 to "incest", 107 to "3dcg"), dictionary.tags)
        assertEquals(
            listOf(SitePrefix(7, "Ren'Py", "Engine"), SitePrefix(18, "Completed", "Status")),
            dictionary.prefixes,
        )
        assertNull(F95Client.parseDictionary("<pre>Sorry, you have to be logged in</pre>", json))
    }
}
