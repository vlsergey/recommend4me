package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.SimilarTag
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The tags alike a tag, as its screen lists them: a row a tag of the application — its relation to the tag, a tag under
 * another through a third marked so —, and a row of each site's tag bound to the tag itself; the rows of some relations
 * hidden on the server, searched for by a text, a page at a time.
 */
class TagAlikeSteps(private val stores: Stores, private val tags: TagsController) {
    /**
     * Every row of the tags alike the tag, the likest to [query] first, of the [hidden] relations hidden: every page of
     * them, however many tags the application of the tests holds — a tag of no vector yet, alike none, comes last, past
     * the first page in CI.
     */
    private fun alike(tag: String, query: String?, hidden: List<TagRelation>?): List<SimilarTag> {
        val read = ArrayList<SimilarTag>()
        do {
            val page = tags.listSimilarTags(tag, query, read.size, LISTED, null, hidden).body!!
            read += page.tags
        } while (page.tags.isNotEmpty() && read.size < page.total)
        return read
    }

    /**
     * Among the tags alike the tag of the site's tag [name], a row each: the "tag" — a site's tag of [source], the row
     * of its tag; "site's <tag>", the row of that site's tag of the tag itself; "site's tags", every such row — and
     * "as" what it is to the tag (none, merged, child, parent, different, descendant, ancestor; "not listed"), or of
     * "site's tags" their site's tags; the list "searched" for a text, of the relations "hidden".
     */
    @Then("the tags alike the tag {string} of {string} show:")
    fun show(name: String, source: String, rows: DataTable) {
        val tag = stores.tagOf(source, name)
        rows.asMaps().forEach { row ->
            val ref = row.getValue("tag")!!
            val hidden =
                row["hidden"]?.takeIf { it.isNotEmpty() }?.split(", ")?.map { TagRelation.valueOf(it.uppercase()) }
            val searched = row["searched"]?.takeIf { it.isNotEmpty() }
            val siteRows = alike(tag, searched, hidden).filter { it.site != null }
            val told =
                when {
                    ref == SITES -> siteRows.map { it.site!!.tag }.sorted().joinToString(", ")
                    ref.startsWith(SITE) ->
                        siteRows.singleOrNull { it.site!!.tag == ref.removePrefix(SITE) }?.relation.shown()
                    else -> {
                        val key = stores.tagOf(source, ref)
                        alike(tag, searched ?: ref, hidden)
                            .singleOrNull { it.site == null && it.tag.key == key }
                            ?.relation
                            .shown()
                    }
                }
            assertEquals(row.getValue("as"), told, "$row")
        }
    }

    private fun TagRelation?.shown() = this?.name?.lowercase() ?: "not listed"

    /**
     * The tags alike the tag read a row at a time are the same rows; the told apart hidden, they are as many as the
     * rest; searched for [query], as many, the likest first.
     */
    @Then(
        "the tags alike the tag {string} of {string} are the same a row at a time, told apart hidden, searched for " +
            "{string}"
    )
    fun paged(name: String, source: String, query: String) {
        val tag = stores.tagOf(source, name)
        val all = tags.listSimilarTags(tag, null, 0, EVERY, null, null).body!!
        val paged = (0 until all.total).flatMap { tags.listSimilarTags(tag, null, it, 1, null, null).body!!.tags }
        assertEquals(all.tags.map { it.tag.key to it.site?.tag }, paged.map { it.tag.key to it.site?.tag })
        val apart = tags.listSimilarTags(tag, null, 0, EVERY, null, listOf(TagRelation.DIFFERENT)).body!!
        assertTrue(apart.tags.none { it.relation == TagRelation.DIFFERENT }, "${apart.tags.map { it.relation }}")
        assertEquals(all.total - all.tags.count { it.relation == TagRelation.DIFFERENT }, apart.total)
        val found = tags.listSimilarTags(tag, query, 0, EVERY, null, null).body!!
        assertEquals(all.total, found.total)
        assertTrue(found.tags.zipWithNext().all { (a, b) -> a.similarity >= b.similarity }, "the likest first")
    }

    private companion object {
        /** The tags alike listed at once. */
        const val LISTED = 500

        /** Every row alike a tag: of every tag of the one application of the tests. */
        const val EVERY = 1000

        const val SITES = "site's tags"
        const val SITE = "site's "
    }
}
