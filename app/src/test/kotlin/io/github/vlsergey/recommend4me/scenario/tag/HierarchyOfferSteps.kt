package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.model.HierarchyOffer
import io.github.vlsergey.recommend4me.api.model.HierarchyOfferKind
import io.github.vlsergey.recommend4me.api.model.TagAboveRequest
import io.github.vlsergey.recommend4me.api.model.TagEntryRequest
import io.github.vlsergey.recommend4me.api.model.TagNameRequest
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.api.model.TooGeneralRequest
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagCataloguesController
import io.github.vlsergey.recommend4me.tag.TagRenaming
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.tag.Tags
import io.github.vlsergey.recommend4me.tag.TagsController
import io.github.vlsergey.recommend4me.task.inBackground
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The offers of the tags' graph the catalogues' entries make, worked out with the names of the tags after the quiet —
 * here at once: a tag offered above another its entry is a kind of, till the user says so, directly or through a tag
 * between, never over its head; a new tag of the nearest entry two are kinds of offered above both and made, or a tag
 * of its name there already bound to it; an entry said too general offering nothing, nothing offered above what a tag
 * above holds already; a link over the head of a tag between offered to be taken away.
 */
class HierarchyOfferSteps(
    private val stores: Stores,
    private val tags: TagsController,
    private val catalogues: TagCataloguesController,
    private val tagService: Tags,
    private val renaming: TagRenaming,
) {
    /** The tag the user made above others last. */
    private var made: String? = null

    /** The offer the user answers next. */
    private var offer: HierarchyOffer? = null

    private fun tagOf(source: String, name: String) =
        TagRepository.key(stores.typeOf(source).tags.bindingsOf(source, listOf(name)).getValue(name))

    private fun tagsOf(source: String, names: String) = names.split(", ").map { tagOf(source, it) }

    /** The offers of the page of the tags, worked out with the names of the tags as after the quiet. */
    private fun offers(): List<HierarchyOffer> {
        inBackground { tagService.scope()?.let { renaming.rename(it, it.facet) } }
        return catalogues.listHierarchyOffers().body!!.offers
    }

    private fun newAbove() =
        offers().filter { it.kind == HierarchyOfferKind.NEW_PARENT || it.kind == HierarchyOfferKind.BIND_PARENT }

    /** The card of the tag offers [other] above it by the catalogue, by the path of the entries' names. */
    @Then(
        "the tag of the site's {string} of {string} is offered under its {string} by the catalogue, by the path " +
            "{string}"
    )
    fun offeredUnder(name: String, source: String, other: String, path: String) {
        offers()
        val offered = tags.getTag(tagOf(source, name)).body!!.catalogueOffers.single()
        assertEquals(
            Triple(tagOf(source, other), TagRelation.PARENT, path.split(", ")),
            Triple(offered.tag.key, offered.relation, offered.path),
        )
    }

    @Then("the tag of the site's {string} of {string} is offered under its {string} by the catalogue")
    fun offeredParent(name: String, source: String, other: String) {
        offers()
        assertEquals(
            listOf(tagOf(source, other) to TagRelation.PARENT),
            tags.getTag(tagOf(source, name)).body!!.catalogueOffers.map { it.tag.key to it.relation },
        )
    }

    @Then("the tag of the site's {string} of {string} is offered above its {string} by the catalogue")
    fun offeredChild(name: String, source: String, other: String) =
        assertEquals(
            listOf(tagOf(source, other) to TagRelation.CHILD),
            tags.getTag(tagOf(source, name)).body!!.catalogueOffers.map { it.tag.key to it.relation },
        )

    @Then("the tag of the site's {string} of {string} is offered nothing by the catalogue")
    fun offeredNothing(name: String, source: String) {
        offers()
        assertEquals(emptyList(), tags.getTag(tagOf(source, name)).body!!.catalogueOffers)
    }

    @Then("the offer of the tags' graph is one: its tag {string} of {string} under its {string}, by the path {string}")
    fun oneLink(name: String, source: String, other: String, path: String) {
        val link = offers().single()
        assertEquals(
            HierarchyOfferKind.LINK to listOf(tagOf(source, name), tagOf(source, other)),
            link.kind to link.tags.map { it.key },
        )
        assertEquals(path.split(", "), link.path)
    }

    /** [links]: "<tag> under <tag>" by "; ", of the site's tags. */
    @Then("the offers of the tags' graph of {string} to link are {string}")
    fun links(source: String, links: String) =
        assertEquals(
            links.split("; ").map { l -> l.split(" under ").map { tagOf(source, it) } }.toSet(),
            offers().filter { it.kind == HierarchyOfferKind.LINK }.map { it.tags.map { t -> t.key } }.toSet(),
        )

    @Then("the offer of the tags' graph is a new tag of the entry {string} above its tags {string} of {string}")
    fun newTag(entry: String, names: String, source: String) {
        val above = offers().single()
        assertEquals(
            Triple(HierarchyOfferKind.NEW_PARENT, entry, tagsOf(source, names).toSet()),
            Triple(above.kind, above.entry, above.tags.map { it.key }.toSet()),
        )
        offer = above
    }

    @Then("the offer of the tags' graph is the tag made to bind above its tags {string} of {string}")
    fun bindMade(names: String, source: String) {
        val bind = offers().single()
        assertEquals(
            Triple(HierarchyOfferKind.BIND_PARENT, made, tagsOf(source, names).toSet()),
            Triple(bind.kind, bind.existing?.key, bind.tags.map { it.key }.toSet()),
        )
        offer = bind
    }

    /** Said too general: still listed, as rejected — the screen hides it unless asked. */
    @Then("the offers of the tags' graph are {word}")
    fun rejected(state: String) = assertEquals(listOf(state == "rejected"), offers().map { it.rejected })

    @Then("the tags' graph offers nothing") fun nothing() = assertEquals(emptyList(), offers())

    @When("the user says the entry {string} of {string} is too general")
    fun tooGeneral(entry: String, of: String) {
        catalogues.judgeTagEntryTooGeneral(TooGeneralRequest(of, entry, true))
    }

    @When("the user takes back that the entry {string} of {string} is too general")
    fun notTooGeneral(entry: String, of: String) {
        catalogues.judgeTagEntryTooGeneral(TooGeneralRequest(of, entry, false))
    }

    /** The offer taken: a new tag made above the tags, or the tag there bound above them. */
    @When("the user takes the offer of the tags' graph")
    fun taken() {
        val o = assertNotNull(offer)
        val tag =
            catalogues.createTagAbove(TagAboveRequest(o.catalogue!!, o.entry!!, o.tags.map { it.key }, o.existing?.key))
        made = tag.body!!.key
    }

    @When("the user makes a tag of the entry {string} of {string} above its tags {string} of {string}")
    fun makes(entry: String, of: String, names: String, source: String) {
        made = catalogues.createTagAbove(TagAboveRequest(of, entry, tagsOf(source, names))).body!!.key
    }

    @Then("the tag made is named {string}, above its tags {string} of {string}, bound to the entry {string}")
    fun madeAbove(shown: String, names: String, source: String, entry: String) {
        val tag = tags.getTag(made!!).body!!
        assertEquals(
            Triple(shown, tagsOf(source, names).toSet(), listOf(entry)),
            Triple(tag.name, tag.children.map { it.key }.toSet(), tag.catalogueEntries.map { it.entry }),
        )
    }

    /** As it was: the tag made above none, of no entry. */
    @When("the user takes the tag made off its tags {string} of {string} and its entry {string}")
    fun undone(names: String, source: String, entry: String) {
        tagsOf(source, names).forEach { tags.relateTags(TagRelationRequest(made!!, it, TagRelation.NONE)) }
        val bound = tags.getTag(made!!).body!!.catalogueEntries.single { it.entry == entry }
        catalogues.bindTagEntry(TagEntryRequest(made!!, bound.catalogue, entry, false))
    }

    @When("the user names the tag made {string}")
    fun names(shown: String) {
        tags.nameTag(TagNameRequest(made!!, shown))
    }

    @Then(
        "the tags' graph offers to unlink its tag {string} of {string} from its {string} over the head of the tag made"
    )
    fun unlink(name: String, source: String, other: String) {
        val over = offers().single { it.kind == HierarchyOfferKind.UNLINK }
        assertEquals(listOf(tagOf(source, name), made, tagOf(source, other)), over.tags.map { it.key })
    }

    /** [entries]: the entries of the new tags offered above others, by ", "; "none" of none. */
    @Then("the new tags offered above are of the entries {string}")
    fun newOfEntries(entries: String) =
        assertEquals(if (entries == "none") emptyList() else entries.split(", "), newAbove().map { it.entry })

    @Then("the new tag offered above is of the entry {string} above its tags {string} of {string}")
    fun newOfEntry(entry: String, names: String, source: String) =
        assertEquals(
            listOf(entry to tagsOf(source, names).toSet()),
            newAbove().map { it.entry to it.tags.map { t -> t.key }.toSet() },
        )
}
