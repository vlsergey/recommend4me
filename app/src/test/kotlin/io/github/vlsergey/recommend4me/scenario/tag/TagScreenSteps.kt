package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TagInfo
import io.github.vlsergey.recommend4me.api.model.TagNameRule
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRenaming
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.tag.TagsController
import io.github.vlsergey.recommend4me.task.inBackground
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The screen of a tag, a row a fact the user sees on it, and the screen of the tags, a row a filter and a tag it lists
 * or not; a tag's screen kept open while the tag is merged away.
 */
class TagScreenSteps(
    private val stores: Stores,
    private val tags: TagsController,
    private val said: TagSteps,
    private val tagService: Tags,
    private val renaming: TagRenaming,
) {
    /** The key of the tag whose screen the user opened last. */
    var opened: String? = null
        private set

    /**
     * What the screen of the tag of the site's tag [name] shows, a row a fact: its "name", "named by" (the user, its
     * entry, the liked works, the graded works, all its works, the alphabet), its "names", "works", "graded", "liked",
     * its "site's tags" ("<site>:<tag>", by the alphabet) and of each "site's tag <site>:<tag>" its name and counts,
     * the tags "above" and "under" it, its "entries" and the "names of <entry>", its "descriptions" ("<origin>:
     * <text>"), what it "awaits a description of", what it is "offered by the catalogue" — worked out after the quiet,
     * here at once —, whether it is "ignored", whether it "keeps its works out" and the "works it would keep out".
     */
    @Then("the tag {string} of {string} shows:")
    fun shows(name: String, source: String, rows: DataTable) = shown(stores.tagOf(source, name), rows)

    @Then("the tag made shows:") fun madeShows(rows: DataTable) = shown(said.made ?: error("no tag made"), rows)

    private fun shown(key: String, rows: DataTable) {
        val asked = rows.asLists().map { it[0]!! to it[1].orEmpty() }
        if (asked.any { it.first == OFFERED })
            inBackground { tagService.scope()?.let { renaming.rename(it, it.facet) } }
        val facts = facts(tags.getTag(key).body!!)
        asked.forEach { (fact, value) ->
            val told = if (fact == KEPT_OUT) "${tags.keptOutWorks(key).body!!.works}" else facts[fact]
            assertEquals(value, told ?: error("no fact \"$fact\" of a tag's screen: $facts"), fact)
        }
    }

    private fun facts(tag: TagInfo): Map<String, String> =
        mapOf(
            "name" to tag.name,
            "named by" to RULES.getValue(tag.rule),
            "names" to tag.names.joinToString(", "),
            "works" to "${tag.works}",
            "graded" to "${tag.graded}",
            "liked" to "${tag.liked}",
            "site's tags" to tag.variants.map { "${it.source}:${it.tag}" }.sorted().joinToString(", "),
            "above" to tag.parents.map { it.name }.sorted().joinToString(", ").ifEmpty { NONE },
            "under" to tag.children.map { it.name }.sorted().joinToString(", ").ifEmpty { NONE },
            "entries" to tag.catalogueEntries.joinToString(", ") { it.entry }.ifEmpty { NONE },
            "descriptions" to tag.descriptions.joinToString("; ") { "${it.origin}: ${it.text}" }.ifEmpty { NONE },
            "awaits a description of" to tag.awaitedDescriptions.orEmpty().joinToString(", ").ifEmpty { NONE },
            OFFERED to
                tag.catalogueOffers
                    .joinToString("; ") {
                        val where = if (it.relation == TagRelation.PARENT) "under" else "above"
                        "$where ${it.tag.name} by ${it.path.joinToString(", ")}"
                    }
                    .ifEmpty { NONE },
            "ignored" to if (tag.ignored) "yes" else "no",
            "keeps its works out" to if (tag.keepsOut) "yes" else "no",
        ) +
            tag.variants.associate {
                val counts = "${it.works} work${if (it.works == 1) "" else "s"}, ${it.graded} graded, ${it.liked} liked"
                "site's tag ${it.source}:${it.tag}" to "${it.name}, $counts"
            } +
            tag.catalogueEntries.associate { e -> "names of ${e.entry}" to e.names.sorted().joinToString(", ") }

    /** The screen of the tag of the site's tag opened, to be looked at again after its tag is merged away. */
    @When("the user opens the screen of the tag {string} of {string}")
    fun opens(name: String, source: String) {
        opened = tags.getTag(stores.tagOf(source, name)).body!!.key
    }

    @Then("the screen of the tag opened says there is no such tag")
    fun gone() = assertNotFound(Refusal.NO_SUCH_TAG) { tags.getTag(opened ?: error("no screen opened")) }

    /**
     * What the screen of the tags lists, a row a filter — "every", "searched for <text>", "of <source>, <source>" and
     * "of <source>, not of <source>" of what the tags come from, "ignored", "not ignored" —, a site's tag of [source]
     * (or "the tag <site's tag> left" of one bound to another since) and whether its tag is "listed": "yes", "no",
     * "alone"; "no tag of it" of a site's tag bound to no tag yet.
     */
    @Then("the screen of the tags lists of {string}:")
    fun lists(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val shown = listed(row.getValue("filter")!!)
            val listed = shown.map { it.key }
            val ref = row.getValue("tag")!!
            if (row["listed"] == NO_TAG) {
                assertNull(stores.boundTag(source, ref), "$row")
                assertTrue(shown.none { t -> t.variants.any { it.source == source && it.tag == ref } }, "$row")
                return@forEach
            }
            val key =
                LEFT.matchEntire(ref)?.let { said.left.getValue("$source:${it.groupValues[1]}") }
                    ?: stores.tagOf(source, ref)
            when (val how = row.getValue("listed")) {
                "yes" -> assertTrue(key in listed, "$row: $listed")
                "no" -> assertTrue(key !in listed, "$row: $listed")
                "alone" -> assertEquals(listOf(key), listed, "$row")
                else -> error("no answer \"$how\" of a tag listed")
            }
        }

    /** The sources the screen of the tags filters by: [sources] among them. */
    @Then("the screen of the tags filters by the sources {string}, among others")
    fun sources(sources: String) {
        val offered = tags.listTags(null, null, null, null, 0, 1).body!!.sources
        assertTrue(offered.containsAll(sources.split(", ")), "$offered")
    }

    private fun listed(filter: String): List<TagInfo> {
        val query = filter.removePrefix("searched for ").takeIf { filter.startsWith("searched for ") }
        val ignored = mapOf("ignored" to true, "not ignored" to false)[filter]
        val (with, without) =
            if (filter.startsWith("of "))
                filter.removePrefix("of ").split(", not of ").let { it[0].split(", ") to it.getOrNull(1)?.split(", ") }
            else null to null
        return tags.listTags(query, with, without, ignored, 0, PAGE).body!!.tags
    }

    private companion object {
        /** Every tag of the one application of the tests. */
        const val PAGE = 1000

        const val NONE = "none"
        const val NO_TAG = "no tag of it"
        const val OFFERED = "offered by the catalogue"
        const val KEPT_OUT = "works it would keep out"

        /** The tag a site's tag left as it was bound to another. */
        val LEFT = Regex("the tag (.+) left")

        val RULES =
            mapOf(
                TagNameRule.EXPLICIT to "the user",
                TagNameRule.CATALOGUE to "its entry",
                TagNameRule.LIKED to "the liked works",
                TagNameRule.GRADED to "the graded works",
                TagNameRule.ALL to "all its works",
                TagNameRule.ALPHABET to "the alphabet",
            )
    }
}
