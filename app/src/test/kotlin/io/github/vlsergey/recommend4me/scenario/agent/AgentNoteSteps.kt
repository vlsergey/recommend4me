package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.agent.DigestsController
import io.github.vlsergey.recommend4me.agent.StatementsController
import io.github.vlsergey.recommend4me.agent.UniverseFactsController
import io.github.vlsergey.recommend4me.api.model.FactTagRequest
import io.github.vlsergey.recommend4me.api.model.NewUniverseFact
import io.github.vlsergey.recommend4me.api.model.NewWorkDigest
import io.github.vlsergey.recommend4me.api.model.NewWorkStatement
import io.github.vlsergey.recommend4me.api.model.StatementRole
import io.github.vlsergey.recommend4me.api.model.StatementValuesRequest
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.api.model.WorkStatement
import io.github.vlsergey.recommend4me.refusal.Refusal
import io.github.vlsergey.recommend4me.refusal.assertNotFound
import io.github.vlsergey.recommend4me.scenario.tag.tagOf
import io.github.vlsergey.recommend4me.scenario.tag.workOf
import io.github.vlsergey.recommend4me.scenario.universe.UniverseSteps
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals

/**
 * What the AI agents note of the works and the universes (docs/tagging.md): what a reader says a work has and the
 * values of its field a matcher finds saying it — answered on the work as the user's are —, the digests of the portions
 * of a work's items, what an agent knows of a universe's canon and the tag made of it; written, read, deleted as the
 * agents do through the API.
 */
class AgentNoteSteps(
    private val stores: Stores,
    private val statements: StatementsController,
    private val digests: DigestsController,
    private val facts: UniverseFactsController,
    private val universes: UniverseSteps,
) {
    /**
     * A reader's statements of the work, a row a statement: its "field", the "group" of one of the tags, the "role" of
     * a character, its "text", the "quote" it rests on, the "part" quoted.
     */
    @When("a reader says of the work {string} of {string}:")
    fun says(work: String, source: String, rows: DataTable) {
        val said =
            rows.asMaps().map { row ->
                fun cell(name: String) = row[name]?.takeIf { it.isNotEmpty() }
                NewWorkStatement(
                    facet = row.getValue("field")!!,
                    text = row.getValue("text")!!,
                    reader = READER,
                    group = cell("group")?.let(TagGroupKey::forValue),
                    role = cell("role")?.let(StatementRole::forValue),
                    quote = cell("quote"),
                    part = cell("part"),
                    place = cell("part")?.let { "Chapter $it" },
                    url = cell("part")?.let { "https://$source.example/work/$work#:~:text=$it" },
                )
            }
        val written = statements.addWorkStatements(source, stores.workOf(source, work), said).body!!
        assertEquals(said.map { it.text }, written.map { it.text }, "the statements written, in the order sent")
    }

    /**
     * The matcher finds the statement [text] of the work said by the [values] of its field — a site's tag of the tags,
     * a value as it is of any other field —, or by none, proposing the one named in the row "proposed".
     */
    @When("the matcher finds the statement {string} of the work {string} of {string} said by:")
    fun matches(text: String, work: String, source: String, rows: DataTable) {
        val id = stores.workOf(source, work)
        val statement = statementOf(source, id, text)
        val cells = rows.asLists().map { it[0]!! to it.getOrNull(1) }
        val proposed = cells.firstOrNull { it.first == PROPOSED }?.second
        val values = cells.filter { it.first != PROPOSED }.map { (value, _) -> keyOf(source, statement.facet, value) }
        statements.matchWorkStatement(source, id, statement.id, StatementValuesRequest(values, proposed))
    }

    /** The statement [text] of the work gone. */
    @When("the statement {string} of the work {string} of {string} is deleted")
    fun deletes(text: String, work: String, source: String) {
        val id = stores.workOf(source, work)
        statements.deleteWorkStatement(source, id, statementOf(source, id, text).id)
        assertNotFound(Refusal.NO_SUCH_NOTE) { statements.deleteWorkStatement(source, id, Long.MAX_VALUE) }
    }

    /**
     * The statements of the work as the agents read them, in their order, a row a statement: its "field", "group",
     * "role", "text", the "item" quoted (none of the whole work), the names of the "values" found saying it, the
     * "proposed" one.
     */
    @Then("the statements of the work {string} of {string} are:")
    fun statements(work: String, source: String, rows: DataTable) {
        val listed = statements.listWorkStatements(source, stores.workOf(source, work)).body!!
        val shown = listed.map { s ->
            mapOf(
                "field" to s.facet,
                "group" to s.group?.value.orEmpty(),
                "role" to s.role?.value.orEmpty(),
                "text" to s.text,
                "item" to s.item?.let { itemName(s) }.orEmpty(),
                "values" to s.propertyValues.joinToString(", ") { it.name },
                "proposed" to s.proposed.orEmpty(),
            )
        }
        val columns = rows.asLists().first().map { it.orEmpty() }
        val expected: List<Map<String, String>> = rows.asMaps().map { r -> columns.associateWith { r[it].orEmpty() } }
        assertEquals(expected, shown.map { s -> columns.associateWith { s.getValue(it) } })
    }

    private fun itemName(s: WorkStatement): String =
        stores.source(s.source!!)!!.items.find(s.item!!)?.let { "${it.siteId} of ${s.source}" }.orEmpty()

    private fun statementOf(source: String, id: Long, text: String): WorkStatement =
        statements.listWorkStatements(source, id).body!!.first { it.text == text }

    /** The key of the [value] of the [facet]: of the tags a site's tag of [source], of any other field as it is. */
    private fun keyOf(source: String, facet: String, value: String): String =
        if (facet == TAGS) stores.tagOf(source, value) else value

    /** A reader's digests of portions of the work's item, a row a digest: its "first" and "last" part, its "text". */
    @When("a reader digests the work {string} of {string}:")
    fun digests(work: String, source: String, rows: DataTable) {
        val written =
            rows.asMaps().map {
                NewWorkDigest(it.getValue("first")!!, it.getValue("last")!!, it.getValue("text")!!, READER)
            }
        val answered = digests.addWorkDigests(source, stores.workOf(source, work), written).body!!
        assertEquals(written.map { it.text }, answered.map { it.text }, "the digests written, in the order sent")
    }

    /** The digest [text] of the work gone. */
    @When("the digest {string} of the work {string} of {string} is deleted")
    fun deletesDigest(text: String, work: String, source: String) {
        val id = stores.workOf(source, work)
        val digest = digests.listWorkDigests(source, id).body!!.first { it.text == text }
        digests.deleteWorkDigest(source, id, digest.id)
        assertNotFound(Refusal.NO_SUCH_NOTE) { digests.deleteWorkDigest(source, id, digest.id) }
    }

    /**
     * The digests of the work, a row a digest: the "item" ("<work> of <site>"), its "first" and "last" part, "text".
     */
    @Then("the digests of the work {string} of {string} are:")
    fun digestsAre(work: String, source: String, rows: DataTable) {
        val listed = digests.listWorkDigests(source, stores.workOf(source, work)).body!!
        val shown = listed.map { d ->
            val item = stores.source(d.source)!!.items.find(d.item)!!.siteId
            listOf("$item of ${d.source}", d.firstPart, d.lastPart, d.text)
        }
        assertEquals(rows.asLists().drop(1), shown)
    }

    /** What an agent knows of the [universe], a row a fact: its "group", "name", "ordinal", "when". */
    @When("an agent knows of the universe {string}:")
    fun knows(universe: String, rows: DataTable) {
        val written =
            rows.asMaps().map {
                NewUniverseFact(
                    TagGroupKey.forValue(it.getValue("group")!!),
                    it.getValue("name")!!,
                    READER,
                    ordinal = it["ordinal"]?.toIntOrNull(),
                    whenSaid = it["when"]?.takeIf { w -> w.isNotEmpty() },
                    source = "https://canon.example/${it.getValue("name")}",
                )
            }
        val answered = facts.addUniverseFacts(universes.valueOf(universe), written).body!!
        assertEquals(written.map { it.name }, answered.map { it.name }, "the facts written, in the order sent")
    }

    /** The tag made of the fact [name] of the [universe]: the site's tag [tag] of [source]; none of "nothing". */
    @When("the fact {string} of the universe {string} is made the tag {string} of {string}")
    fun binds(name: String, universe: String, tag: String, source: String) {
        val fact = factOf(universe, name)
        facts.bindUniverseFact(fact, FactTagRequest(if (tag == NOTHING) null else stores.tagOf(source, tag)))
    }

    /** The fact [name] of the [universe] gone. */
    @When("the fact {string} of the universe {string} is deleted")
    fun deletesFact(name: String, universe: String) {
        val fact = factOf(universe, name)
        facts.deleteUniverseFact(fact)
        assertNotFound(Refusal.NO_SUCH_NOTE) { facts.deleteUniverseFact(fact) }
    }

    private fun factOf(universe: String, name: String): Long =
        facts.listUniverseFacts(universes.valueOf(universe)).body!!.first { it.name == name }.id

    /**
     * The facts of the [universe] in their order, a row a fact: its "group", "name", "ordinal", the "tag" made of it.
     */
    @Then("the facts of the universe {string} are:")
    fun factsAre(universe: String, rows: DataTable) {
        val listed = facts.listUniverseFacts(universes.valueOf(universe)).body!!
        val shown = listed.map {
            listOf(it.group.value, it.name, it.ordinal?.toString().orEmpty(), it.tag?.name.orEmpty())
        }
        assertEquals(rows.asLists().drop(1).map { r -> r.map { it.orEmpty() } }, shown)
    }

    companion object {
        /** The site of the scenarios of the agents' notes: its models and its pairs of works of its own works alone. */
        const val SITE = "notesite"

        /** Its content type, a kind of books of its own, shared with the scenarios of the tags of universes. */
        const val TYPE = "agentbooks"

        private const val READER = "a reader of the tests"
        private const val TAGS = "tags"
        private const val PROPOSED = "proposed"
        private const val NOTHING = "nothing"
    }
}
