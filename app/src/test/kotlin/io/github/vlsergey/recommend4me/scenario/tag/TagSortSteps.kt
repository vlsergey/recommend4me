package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.api.model.TagGroupRequest
import io.github.vlsergey.recommend4me.api.model.TagPage
import io.github.vlsergey.recommend4me.api.model.TagUniverseRequest
import io.github.vlsergey.recommend4me.item.ItemsController
import io.github.vlsergey.recommend4me.item.SearchController
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.scenario.universe.UniverseSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.suggestion.SuggestionsController
import io.github.vlsergey.recommend4me.tag.TagSortsController
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.json.JsonMapper

/**
 * The groups of the tags and the universes they are of (docs/tagging.md): the groups listed in their order, a tag put
 * in a group and made of a universe or general on the screens of the tags, the list of the tags filtered by them, and a
 * tag's group and universe where the tags are shown — its screen, a work's field, its "…", the search of a tag to add.
 */
class TagSortSteps(
    private val tags: TagsController,
    private val sorts: TagSortsController,
    private val stores: Stores,
    private val universes: UniverseSteps,
    private val items: ItemsController,
    private val suggestions: SuggestionsController,
    private val search: SearchController,
    private val json: JsonMapper,
    context: WebApplicationContext,
) {
    /** The application asked over HTTP, as the interface asks it. */
    private val screen: MockMvc = MockMvcBuilders.webAppContextSetup(context).build()

    /** The groups of the tags in the order listed, a row a group: its key and whether it is a spoiler ("yes"). */
    @Then("the groups of the tags are, in order:")
    fun groups(rows: DataTable) {
        val listed = sorts.listTagGroups().body!!.map { listOf(it.key.value, if (it.spoiler) "yes" else "no") }
        assertEquals(rows.asLists().drop(1), listed)
    }

    /**
     * The user sorts the site's tags of [source] on the screens of the tags, a row a tag: its "group" (none: as it is),
     * its "universe" (a universe as the scenarios name it; "general": of none; none: as it is).
     */
    @When("the user sorts the tags of {string}:")
    fun sorts(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val tag = stores.tagOf(source, row.getValue("tag")!!)
            row["group"]
                ?.takeIf { it.isNotEmpty() }
                ?.let {
                    sorts.groupTags(TagGroupRequest(listOf(tag), TagGroupKey.forValue(it)))
                }
            row["universe"]
                ?.takeIf { it.isNotEmpty() }
                ?.let {
                    val universe = if (it == GENERAL) null else universes.valueOf(it)
                    sorts.placeTagsInUniverse(TagUniverseRequest(listOf(tag), universe))
                }
        }

    /**
     * The tags of [source] as the screen of the tags lists them by a group and a universe, a row a filter: the "group",
     * the "universe" (none: any), the "tag" and whether it is "listed".
     */
    @Then("the screen of the tags lists by groups and universes of {string}:")
    fun listed(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            // Asked over HTTP as the interface asks, the group by its value of the API
            val asked = get("/api/tags").param("offset", "0").param("limit", "$PAGE")
            row["group"]?.takeIf { it.isNotEmpty() }?.let { asked.param("group", it) }
            row["universe"]?.takeIf { it.isNotEmpty() }?.let { asked.param("universe", universes.valueOf(it)) }
            val answer = screen.perform(asked).andReturn().response
            assertEquals(200, answer.status, answer.contentAsString)
            val page = json.readValue(answer.contentAsString, TagPage::class.java).tags
            val tag = stores.tagOf(source, row.getValue("tag")!!)
            assertEquals(row["listed"] == "yes", page.any { it.key == tag }, "$row: ${page.map { it.key }}")
        }

    /**
     * Of each site's tag of [source], its group and its universe ("general" of none) where it is shown: its screen, the
     * field of the work [work], its "…" when offered there, and the search of a tag to add by its name.
     */
    @Then("the tags of {string} are shown of their groups and universes on the work {string}:")
    fun shown(source: String, work: String, rows: DataTable) {
        val id = stores.workOf(source, work)
        val field = items.getItem(source, id).body!!.allFacets.first { it.facet == TAGS }.propertyValues
        val more = suggestions.getCandidates(source, id, TAGS, null, null).body!!
        rows.asMaps().forEach { row ->
            val name = row.getValue("tag")!!
            val key = stores.tagOf(source, name)
            val group = row.getValue("group")
            val universe = row.getValue("universe")!!.let { if (it == GENERAL) null else universes.valueOf(it) }
            val info = tags.getTag(key).body!!
            assertEquals(group to universe, info.group.value to info.universe?.value, "the screen of $name")
            val found = search.listFacetValues(source, TAGS, name, FOUND).body!!.first { it.key == key }
            assertEquals(group to universe, found.group?.value to found.tagUniverse?.value, "$name found to add")
            field
                .find { it.key == key }
                ?.let {
                    assertEquals(group to universe, it.group?.value to it.tagUniverse, "$name on the work")
                }
            more
                .find { it.key == key }
                ?.let {
                    assertEquals(group to universe, it.group?.value to it.tagUniverse, "$name offered by …")
                }
        }
    }

    /**
     * The user makes the site's tag [tag] of [source] of the universe [universe] on the screens of the tags, the answer
     * telling that [under] general tags under it went with it.
     */
    @When("the user makes the tag {string} of {string} of the universe {string}: {int} tags under it go with it")
    fun place(tag: String, source: String, universe: String, under: Int) {
        val request = TagUniverseRequest(listOf(stores.tagOf(source, tag)), universes.valueOf(universe))
        val placed = sorts.placeTagsInUniverse(request).body!!
        assertEquals(listOf(request.universe), placed.tags.map { it.universe?.value })
        assertEquals(under, placed.under)
    }

    /**
     * Making the site's tag [tag] of [source] of the universe [universe] is refused, the words of the refusal [code].
     */
    @Then("making the tag {string} of {string} of the universe {string} is refused: {word}")
    fun placeRefused(tag: String, source: String, universe: String, code: String) {
        val request = TagUniverseRequest(listOf(stores.tagOf(source, tag)), universes.valueOf(universe))
        val refused = assertFailsWith<Refused> { sorts.placeTagsInUniverse(request) }
        assertEquals(code, refused.refusal.code)
        assertNotNull(refused.message)
    }

    companion object {
        /** The site of the scenarios of the tags of universes: its models of its own works. */
        const val SITE = "tagverse"

        private const val TAGS = "tags"
        private const val GENERAL = "general"
        private const val PAGE = 1000
        private const val FOUND = 10
    }
}
