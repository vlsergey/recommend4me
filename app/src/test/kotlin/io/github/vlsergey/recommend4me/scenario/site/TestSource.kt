package io.github.vlsergey.recommend4me.scenario.site

import io.github.vlsergey.recommend4me.source.CapturedPage
import io.github.vlsergey.recommend4me.source.CatalogueJobs
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.FacetValue
import io.github.vlsergey.recommend4me.source.ItemHead
import io.github.vlsergey.recommend4me.source.NumberDef
import io.github.vlsergey.recommend4me.source.PageDecor
import io.github.vlsergey.recommend4me.source.PageDownload
import io.github.vlsergey.recommend4me.source.Source
import io.github.vlsergey.recommend4me.source.SourceContext
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.source.TextDef
import java.time.Instant

/**
 * The site "test" of `captured-pages.feature`, whose pages of a work ([SitePage]) state its title, tags and annotation:
 * its tags a field it filters by, its likes a number the last digit of the work's id, as is the day of January it was
 * updated on.
 */
class TestSource : Source {
    override val id = "test"
    override val contentType = "books"
    override val homepage = "https://test.example"
    /** The columns of its texts in the item's row. */
    override val migrations = listOf("classpath:db/test-sites")

    override val pageDecor: PageDecor? = null
    override val schema =
        SourceSchema(
            facets = listOf(FacetDef("tag", filter = true, searchWeight = 0.9f, onCard = true)),
            numbers = listOf(NumberDef("likes", sortable = true, filterable = true)),
            texts = listOf(TextDef("annotation", block = "text:annotation")),
        )
    override val pageDownload: PageDownload? = null

    override val catalogueJobs: CatalogueJobs? = null
    override val capturePatterns = listOf(Regex("https://test\\.example/work/.*"))

    override fun itemUrl(siteId: String) = "https://test.example/work/$siteId"

    override fun capture(page: CapturedPage, context: SourceContext): List<Long> {
        val read = SitePage.read(page.html).only("title", "tags", "annotation")
        val site = SitePage.workOf(page.url)
        val (title, annotation) = read["title"] to read["annotation"]
        val tags = read["tags"]
        val updated = Instant.parse("2026-01-0${site.last()}T00:00:00Z")
        val id = context.items.upsert(ItemHead(site, itemUrl(site), title, updatedAt = updated), page.capturedAt).id
        context.items.setFacet(id, "tag", tags.split(',').map { FacetValue(it, it.uppercase()) })
        context.items.setNumbers(id, mapOf("likes" to site.last().digitToInt().toDouble()))
        context.items.setTexts(id, mapOf("annotation" to annotation))
        return listOf(id)
    }
}
