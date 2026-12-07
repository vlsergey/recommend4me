package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.github.vlsergey.recommend4me.api.model.HierarchyOffer
import io.github.vlsergey.recommend4me.api.model.HierarchyOfferKind
import io.github.vlsergey.recommend4me.tag.TagCataloguesController
import io.github.vlsergey.recommend4me.tag.TagRenaming
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.task.inBackground
import kotlin.test.assertEquals

/**
 * The page of the tags' graph: the offers the catalogues' entries make, worked out with the names of the tags after the
 * quiet — here at once —, a row an offer; and the entries of the catalogues the user finds to bind a tag to.
 */
class TagGraphSteps(
    private val catalogues: TagCataloguesController,
    private val tagService: Tags,
    private val renaming: TagRenaming,
) {
    /** The offers of the page of the tags, worked out with the names of the tags as after the quiet. */
    fun offers(): List<HierarchyOffer> {
        inBackground { tagService.scope()?.let { renaming.rename(it, it.facet) } }
        return catalogues.listHierarchyOffers().body!!.offers
    }

    /**
     * Every offer of the tags' graph, a row each, of the columns the table has: the "offer" — "link", "unlink",
     * "merge", "tag above" (a new one, or the "tag there" of the entry's name bound), ", too general" of one the user
     * rejected —, its "tags" by their names — "A under B" of a link, "A under B over the head of C" of an unlink,
     * "above A, B" of a tag above —, its "entry", its "path" of the entries' labels.
     */
    @Then("the tags' graph offers:")
    fun offer(rows: DataTable) {
        val columns = rows.row(0)
        val shown = offers().map { o -> rowOf(o).let { r -> columns.map { r[it] ?: error("no column $it") } } }
        val expected = rows.asLists().drop(1).map { r -> r.map { it.orEmpty() } }
        assertEquals(expected.map { it.toString() }.sorted(), shown.map { it.toString() }.sorted())
    }

    @Then("the tags' graph offers nothing") fun nothing() = assertEquals(emptyList(), offers())

    private fun rowOf(o: HierarchyOffer): Map<String, String> {
        val names = o.tags.map { it.name }
        val tags =
            when (o.kind) {
                HierarchyOfferKind.LINK -> "${names[0]} under ${names[1]}"
                HierarchyOfferKind.UNLINK -> "${names[0]} under ${names[1]} over the head of ${names[2]}"
                HierarchyOfferKind.MERGE -> "${names[1]} into ${names[0]}"
                HierarchyOfferKind.NEW_PARENT,
                HierarchyOfferKind.BIND_PARENT -> "above ${names.sorted().joinToString(", ")}"
            }
        val kind = KINDS.getValue(o.kind) + if (o.rejected) ", too general" else ""
        return mapOf(
            "offer" to kind,
            "tags" to tags,
            "entry" to o.entry.orEmpty(),
            "path" to o.path.joinToString(", "),
            "tag there" to (o.existing?.name ?: "none"),
        )
    }

    /**
     * The entries the catalogues find by [query], a row each: "<entry> of <catalogue>", and the names of the tags bound
     * to it, "none" of none.
     */
    @Then("the entries of the catalogues found by {string} are:")
    fun found(query: String, rows: DataTable) =
        assertEquals(
            rows.asLists().map { it.map { c -> c.orEmpty() } },
            catalogues.findTagEntries(query).body!!.map { e ->
                listOf("${e.entry} of ${e.catalogue}", e.tags.joinToString(", ") { it.name }.ifEmpty { "none" })
            },
        )

    private companion object {
        val KINDS =
            mapOf(
                HierarchyOfferKind.LINK to "link",
                HierarchyOfferKind.UNLINK to "unlink",
                HierarchyOfferKind.MERGE to "merge",
                HierarchyOfferKind.NEW_PARENT to "tag above",
                HierarchyOfferKind.BIND_PARENT to "tag above",
            )
    }
}
