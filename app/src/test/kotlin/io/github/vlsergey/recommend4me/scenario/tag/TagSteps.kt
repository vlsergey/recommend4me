package io.github.vlsergey.recommend4me.scenario.tag

import io.cucumber.datatable.DataTable
import io.cucumber.java.After
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.SitePlugins
import io.github.vlsergey.recommend4me.api.model.TagAboveRequest
import io.github.vlsergey.recommend4me.api.model.TagBindingRequest
import io.github.vlsergey.recommend4me.api.model.TagEntryRequest
import io.github.vlsergey.recommend4me.api.model.TagIgnoredRequest
import io.github.vlsergey.recommend4me.api.model.TagKeptOutRequest
import io.github.vlsergey.recommend4me.api.model.TagNameRequest
import io.github.vlsergey.recommend4me.api.model.TagRelation
import io.github.vlsergey.recommend4me.api.model.TagRelationRequest
import io.github.vlsergey.recommend4me.api.model.TooGeneralRequest
import io.github.vlsergey.recommend4me.refusal.Refused
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagCataloguesController
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * What the user says on the screens of the tags: a tag put under another or above it, told apart, merged, named,
 * ignored, keeping its works out, bound to an entry of a catalogue; a site's tag taken out of its tag or bound to
 * another; tags put under a new one of an entry; an entry said too general. Whatever the scenario said is taken back
 * after it — the tags and the catalogue's entries are of the one application of the tests.
 */
class TagSteps(
    private val tags: TagsController,
    private val catalogues: TagCataloguesController,
    private val catalogue: SitePlugins.FakeCatalogue,
    private val stores: Stores,
    private val graph: TagGraphSteps,
) {
    /** The tag the user made above others last. */
    var made: String? = null
        private set

    /** The tag each site's tag bound to another left, by "<site>:<site's tag>". */
    val left = HashMap<String, String>()

    /** What takes back what the scenario said, in the order said. */
    private val undo = ArrayList<() -> Unit>()

    /** What a row of the user's words is of: the site, the tag of the row, what it is said of it. */
    private class Said(val source: String, val tag: String, val what: String)

    /** The key of a tag a row names: "the tag made", else a site's tag. */
    private fun keyOf(source: String, ref: String): String =
        if (ref == MADE) made ?: error("no tag made") else stores.tagOf(source, ref)

    /** The tag named [name] — any case: a tag is named as its first variant, its first letter a capital — ignored. */
    @When("the user ignores the tag {string}")
    fun ignores(name: String) {
        val tag =
            tags.listTags(name, null, null, null, null, null, 0, LISTED).body!!.tags.single {
                it.name.equals(name, ignoreCase = true)
            }
        tags.ignoreTag(TagIgnoredRequest(tag.key, true))
        undo += { tags.ignoreTag(TagIgnoredRequest(tag.key, false)) }
    }

    /**
     * The user's words on the screens of the tags, a row a word: the "tag" (a site's tag, "the tag made", of "are put
     * under…" several), what it "says" of it ([SAID]) and of "what" — another tag, a name, "<entry> of <catalogue>";
     * "refused" — the words of the refusal — of a word the application refuses.
     */
    @When("the user says on the screens of the tags of {string}:")
    fun says(source: String, rows: DataTable) =
        rows.asMaps().forEach { row ->
            val said = Said(source, row.getValue("tag")!!, row["what"].orEmpty())
            val act = SAID[row.getValue("says")] ?: error("no word \"${row["says"]}\" of a tag: $row")
            val refused = row["refused"].orEmpty()
            if (refused.isEmpty()) act(this, said)
            else assertEquals(refused, assertFailsWith<Refused> { act(this, said) }.refusal.code, "$row")
        }

    @When("^the user says the entry \"([^\"]*)\" of \"([^\"]*)\" is (too general|not too general)$")
    fun tooGeneral(entry: String, of: String, word: String) {
        val general = word == "too general"
        catalogues.judgeTagEntryTooGeneral(TooGeneralRequest(of, entry, general))
        if (general) undo += { catalogues.judgeTagEntryTooGeneral(TooGeneralRequest(of, entry, false)) }
    }

    /** The one offer of the tags' graph taken: a new tag made above the tags, or the tag there bound above them. */
    @When("the user takes the offer of the tags' graph")
    fun takesOffer() {
        val o = graph.offers().single()
        val tag =
            catalogues.createTagAbove(TagAboveRequest(o.catalogue!!, o.entry!!, o.tags.map { it.key }, o.existing?.key))
        madeAbove(tag.body!!.key, o.catalogue!!, o.entry!!, o.tags.map { it.key })
    }

    private fun madeAbove(key: String, of: String, entry: String, children: List<String>) {
        made = key
        undo += {
            children.forEach { tags.relateTags(TagRelationRequest(key, it, TagRelation.NONE)) }
            val bound = tags.getTag(key).body!!.catalogueEntries.any { it.catalogue == of && it.entry == entry }
            if (bound) catalogues.bindTagEntry(TagEntryRequest(key, of, entry, false))
        }
    }

    private fun relate(said: Said, relation: TagRelation) {
        val tag = keyOf(said.source, said.tag)
        val other = keyOf(said.source, said.what)
        tags.relateTags(TagRelationRequest(tag, other, relation))
        if (relation != TagRelation.NONE && relation != TagRelation.MERGED) undo += { apart(said) }
    }

    /** The two tags apart again — as they are now: one may have been merged into another since. */
    private fun apart(said: Said) {
        val tag = if (said.tag == MADE) made else stores.boundTag(said.source, said.tag)
        val other = if (said.what == MADE) made else stores.boundTag(said.source, said.what)
        if (tag != null && other != null && tag != other)
            tags.relateTags(TagRelationRequest(tag, other, TagRelation.NONE))
    }

    private fun ignore(said: Said, ignored: Boolean) {
        val key = keyOf(said.source, said.tag)
        assertEquals(ignored, tags.ignoreTag(TagIgnoredRequest(key, ignored)).body!!.ignored)
        if (ignored) undo += { tags.ignoreTag(TagIgnoredRequest(key, false)) }
    }

    private fun keepOut(said: Said, out: Boolean) {
        val key = keyOf(said.source, said.tag)
        assertEquals(out, tags.keepOutTag(TagKeptOutRequest(key, out)).body!!.keepsOut)
        if (out) undo += { tags.keepOutTag(TagKeptOutRequest(key, false)) }
    }

    /** Bound to the entry "<entry> of <catalogue>" or unbound from it. */
    private fun bind(said: Said, bound: Boolean) {
        val (entry, of) = said.what.split(" of ")
        val key = keyOf(said.source, said.tag)
        catalogues.bindTagEntry(TagEntryRequest(key, of, entry, bound))
        if (bound)
            undo += {
                val tag = if (said.tag == MADE) made else stores.boundTag(said.source, said.tag)
                val still = tag?.let { t -> tags.getTag(t).body!!.catalogueEntries.any { it.entry == entry } }
                if (still == true) catalogues.bindTagEntry(TagEntryRequest(tag, of, entry, false))
            }
    }

    /** Bound while the catalogue answers nothing of what the entry is a kind of. */
    private fun bindSilent(said: Said) {
        catalogue.silent = true
        try {
            bind(said, true)
        } finally {
            catalogue.silent = false
        }
    }

    /** The site's tag taken out of the tag it is bound to, to a new tag of its own. */
    private fun takeOut(said: Said) {
        val before = stores.tagOf(said.source, said.tag)
        assertNotEquals(before, tags.bindSiteTag(TagBindingRequest(said.source, said.tag)).body!!.key)
    }

    /** The site's tag bound to the tag of another, the one it leaves remembered. */
    private fun rebind(said: Said) {
        left["${said.source}:${said.tag}"] = stores.tagOf(said.source, said.tag)
        tags.bindSiteTag(TagBindingRequest(said.source, said.tag, stores.tagOf(said.source, said.what)))
    }

    /** The site's tags [Said.tag] ("a, b") put under a new tag of the entry "<entry> of <catalogue>". */
    private fun newAbove(said: Said) {
        val (entry, of) = said.what.split(" of ")
        val children = said.tag.split(", ").map { stores.tagOf(said.source, it) }
        val tag = catalogues.createTagAbove(TagAboveRequest(of, entry, children)).body!!
        assertTrue(tag.children.map { it.key }.containsAll(children), "$tag")
        madeAbove(tag.key, of, entry, children)
    }

    @After
    fun takenBack() {
        undo.asReversed().forEach { it() }
        undo.clear()
    }

    private companion object {
        /** The tags found by a name asked for at most: the one of the scenario among them. */
        const val LISTED = 20

        /** The tag the user made above others, as a row names it. */
        const val MADE = "the tag made"

        /** What the user says of a tag, by the words of a row. */
        val SAID: Map<String, TagSteps.(Said) -> Unit> =
            mapOf(
                "is under" to { relate(it, TagRelation.PARENT) },
                "is above" to { relate(it, TagRelation.CHILD) },
                "is different from" to { relate(it, TagRelation.DIFFERENT) },
                "is unrelated to" to { relate(it, TagRelation.NONE) },
                "is above through others" to { relate(it, TagRelation.DESCENDANT) },
                "is merged into" to { relate(Said(it.source, it.what, it.tag), TagRelation.MERGED) },
                "is named" to { tags.nameTag(TagNameRequest(keyOf(it.source, it.tag), it.what)) },
                "is named by its sites" to { tags.nameTag(TagNameRequest(keyOf(it.source, it.tag))) },
                "is ignored" to { ignore(it, true) },
                "is not ignored" to { ignore(it, false) },
                "keeps its works out" to { keepOut(it, true) },
                "lets its works in" to { keepOut(it, false) },
                "is bound to the entry" to { bind(it, true) },
                "is bound, the catalogue silent, to the entry" to { bindSilent(it) },
                "is unbound from the entry" to { bind(it, false) },
                "has its entries read again" to { catalogues.refreshTagEntries(keyOf(it.source, it.tag)) },
                "is taken out to a tag of its own" to { takeOut(it) },
                "is bound to the tag of" to { rebind(it) },
                "are put under a new tag of the entry" to { newAbove(it) },
            )
    }
}
