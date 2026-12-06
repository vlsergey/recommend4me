package io.github.vlsergey.recommend4me.scenario.site

import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.contenttype.Books
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.SourceContexts
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * One item of a site written at once by several writers — a page sent, a page downloaded —: whole by one of them, no
 * key broken.
 */
class ItemWriteSteps(private val contexts: SourceContexts) {
    @Then("a work of {string} written at once by {int} writers is whole by each, {int} times over")
    fun writtenAtOnce(source: String, writers: Int, times: Int) {
        val context = contexts.of(source)
        repeat(times) { round ->
            val site = "race$round"
            val pool = Executors.newFixedThreadPool(writers)
            val start = CountDownLatch(1)
            val done =
                (1..writers).map { k ->
                    pool.submit<Unit> {
                        start.await()
                        val head = ItemHead(site, "https://$source.example/work/$site", "Race $k", version = "v$k")
                        val id = context.items.upsert(head, Instant.now()).id
                        context.items.setFacet(id, Books.TAG.key, listOf(FacetValue("tag$k", "Tag $k")))
                        context.items.setTexts(id, mapOf("annotation" to "Written by $k"))
                        context.items.setNumbers(id, mapOf("likes" to k.toDouble()))
                    }
                }
            start.countDown()
            done.forEach { it.get() }
            pool.shutdown()
            val id = assertNotNull(context.items.idOf(site))
            assertTrue(assertNotNull(context.items.find(id)).title.startsWith("Race "))
            assertEquals(1, context.items.facets(id)[Books.TAG.key]?.size, "one writer's tags whole")
        }
    }
}
