package io.github.vlsergey.recommend4me.scenario.site

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.CaptureRequest
import io.github.vlsergey.recommend4me.capture.CaptureController
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.source.Stores
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * One work of a site sent at once by several writers — the extension's pages of it, of several tabs —: its screen shows
 * it whole by one of them, no key broken.
 */
class ItemWriteSteps(
    private val captures: CaptureController,
    private val items: ItemsController,
    private val stores: Stores,
) {
    @Then("a work of {string} written at once by {int} writers is whole by each, {int} times over")
    fun writtenAtOnce(source: String, writers: Int, times: Int) {
        repeat(times) { round ->
            val work = "race$round"
            val pool = Executors.newFixedThreadPool(writers)
            val start = CountDownLatch(1)
            val done =
                (1..writers).map { k ->
                    pool.submit<Unit> {
                        start.await()
                        val page =
                            SitePage(linkedMapOf("title" to "Race $k", "tags" to "tag$k", "annotation" to "By $k"))
                        val url = "https://$source.example/work/$work"
                        val sent = captures.capturePage(CaptureRequest(url, page.html()))
                        assertEquals(200, sent.statusCode.value())
                    }
                }
            start.countDown()
            done.forEach { it.get() }
            pool.shutdown()
            val id = assertNotNull(stores.source(source)?.items?.idOf(work), "$source has no work $work")
            val screen = items.getItem(source, id).body!!
            assertTrue(screen.summary.title.startsWith("Race "), screen.summary.title)
            val site = screen.sites.single { it.source == source }
            val tags = site.facets.single { it.key == Books.TAG.key }.names
            assertEquals(1, tags.size, "one writer's tags whole: $tags")
        }
    }
}
