package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.api.ainotes.model.FactTagRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.NewStatementRejection
import io.github.vlsergey.recommend4me.api.ainotes.model.NewUniverseFact
import io.github.vlsergey.recommend4me.api.ainotes.model.NewWorkDigest
import io.github.vlsergey.recommend4me.api.ainotes.model.NewWorkStatement
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementMatch
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementMatchesRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementRole
import io.github.vlsergey.recommend4me.api.ainotes.model.StatementValuesRequest
import io.github.vlsergey.recommend4me.api.ainotes.model.UniverseFact
import io.github.vlsergey.recommend4me.api.ainotes.model.WorkDigest
import io.github.vlsergey.recommend4me.api.ainotes.model.WorkStatement
import io.github.vlsergey.recommend4me.scenario.character.characterKey
import io.github.vlsergey.recommend4me.scenario.tag.workOf
import io.github.vlsergey.recommend4me.scenario.universe.UniverseSteps
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import org.springframework.http.HttpMethod
import org.springframework.web.context.WebApplicationContext
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.json.JsonMapper

/**
 * What the AI agents note of the works and the universes (docs/tagging.md): what a reader says a work has and the
 * values of its field a matcher finds saying it — answered on the work as the user's are —, the digests of the portions
 * of a work's items, what an agent knows of a universe's canon and the tag made of it; written, read, deleted as the
 * agents do through the plugin's API, over HTTP.
 */
class AgentNoteSteps(
    private val stores: Stores,
    private val universes: UniverseSteps,
    private val made: AgentTagSteps,
    json: JsonMapper,
    context: WebApplicationContext,
) {
    private val ask = AgentsAsk(json, context)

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
                    group = cell("group"),
                    role = cell("role")?.let(StatementRole::forValue),
                    quote = cell("quote"),
                    part = cell("part"),
                    place = cell("part")?.let { "Chapter $it" },
                    url = cell("part")?.let { "https://$source.example/work/$work#:~:text=$it" },
                )
            }
        val written = ask.answer(HttpMethod.POST, statementsOf(source, stores.workOf(source, work)), STATEMENTS, said)
        assertEquals(said.map { it.text }, written.map { it.text }, "the statements written, in the order sent")
    }

    /**
     * The matcher finds the statement [text] of the work said by the [values] of its field — a site's tag of the tags,
     * a value as it is of any other field —, or by none, proposing the one named in the row "proposed"; a row "rules
     * out" a value it rules out and why: the values answered on the work as the matcher's ([MATCHER]), the work having
     * the first and not those ruled out.
     */
    @When("the matcher finds the statement {string} of the work {string} of {string} said by:")
    fun matches(text: String, work: String, source: String, rows: DataTable) {
        val id = stores.workOf(source, work)
        val statement = statementOf(source, id, text)
        ask.answer(HttpMethod.PUT, valuesOf(source, id, statement), STATEMENT, matched(source, statement, rows))
    }

    /**
     * The matcher's finding of the statement [text] of the work, as [matches] takes it, refused of the refusal [code].
     */
    @Then("the matcher's finding the statement {string} of the work {string} of {string} is refused: {word}")
    fun matchRefused(text: String, work: String, source: String, code: String, rows: DataTable) {
        val id = stores.workOf(source, work)
        val statement = statementOf(source, id, text)
        ask.assertRefused(HttpMethod.PUT, valuesOf(source, id, statement), matched(source, statement, rows), code)
    }

    /**
     * The matcher's finding of the statement [text] of the work, as [matches] takes it, refused as of a value that is
     * not there (404), of the refusal [code].
     */
    @Then("the matcher's finding the statement {string} of the work {string} of {string} is refused as of none: {word}")
    fun matchOfNone(text: String, work: String, source: String, code: String, rows: DataTable) {
        val id = stores.workOf(source, work)
        val statement = statementOf(source, id, text)
        val asked = matched(source, statement, rows)
        ask.assertRefusedAs(HttpMethod.PUT, valuesOf(source, id, statement), asked, NOT_THERE, code)
    }

    private fun matched(source: String, statement: WorkStatement, rows: DataTable): StatementValuesRequest {
        val cells = rows.asLists()
        val proposed = cells.firstOrNull { it[0] == PROPOSED }?.get(1)
        val rejected =
            cells
                .filter { it[0] == RULES_OUT }
                .map { NewStatementRejection(keyOf(source, statement.facet, it[1]!!), it[2]!!) }
        val values =
            cells.filter { it[0] != PROPOSED && it[0] != RULES_OUT }.map { keyOf(source, statement.facet, it[0]!!) }
        return StatementValuesRequest(
            propertyValues = values,
            matcher = MATCHER,
            proposed = proposed,
            rejected = rejected,
        )
    }

    private fun valuesOf(source: String, id: Long, statement: WorkStatement) =
        "${statementsOf(source, id)}/${statement.id}/values"

    /** Each row replaces one statement's matches. The response follows the request, even across groups. */
    @When("the matcher answers one field of the work {string} of {string} in one batch:")
    fun matchesTogether(work: String, source: String, rows: DataTable) {
        val id = stores.workOf(source, work)
        val request = batch(source, id, rows)
        val result = ask.answer(HttpMethod.PUT, "${statementsOf(source, id)}/values", STATEMENTS, request)
        assertEquals(request.matches.map { it.id }, result.map { it.id })
        request.matches.zip(result).forEach { (sent, kept) ->
            assertEquals(sent.propertyValues.toSet(), kept.propertyValues.map { it.key }.toSet())
            assertEquals(
                sent.rejected.orEmpty().associate { it.key to it.why },
                kept.rejected.associate { it.key to it.why },
            )
            assertEquals(sent.proposed, kept.proposed)
        }
    }

    @Then("the matcher's batch for the work {string} of {string} is refused with {int} {word}:")
    fun batchRefused(work: String, source: String, status: Int, code: String, rows: DataTable) {
        val id = stores.workOf(source, work)
        val path = "${statementsOf(source, id)}/values"
        ask.assertRefusedAs(HttpMethod.PUT, path, batch(source, id, rows), status, code)
    }

    private fun batch(source: String, id: Long, rows: DataTable): StatementMatchesRequest {
        val statements = listedStatements(source, id).associateBy { it.text }
        val matches =
            rows.asMaps().map { row ->
                val text = row.getValue("text")!!
                if (text == "missing statement") return@map StatementMatch(Long.MAX_VALUE, emptyList())
                val statement = statements.getValue(text)
                fun key(value: String) = keyOf(source, statement.facet, value)
                val values = row["values"].orEmpty().split(", ").filter { it.isNotBlank() }.map(::key)
                val rejected =
                    row[RULES_OUT]
                        ?.takeIf { it.isNotEmpty() }
                        ?.let {
                            listOf(NewStatementRejection(key(it), row.getValue("why")!!))
                        }
                StatementMatch(statement.id, values, rejected, row[PROPOSED]?.takeIf { it.isNotEmpty() })
            }
        return StatementMatchesRequest(MATCHER, matches)
    }

    /** The statement [text] of the work gone. */
    @When("the statement {string} of the work {string} of {string} is deleted")
    fun deletes(text: String, work: String, source: String) {
        val id = stores.workOf(source, work)
        ask.answer(HttpMethod.DELETE, "${statementsOf(source, id)}/${statementOf(source, id, text).id}", STATEMENTS)
        ask.assertNotFound(HttpMethod.DELETE, "${statementsOf(source, id)}/${Long.MAX_VALUE}")
    }

    /**
     * The statements of the work as the agents read them, in their order, a row a statement: its "field", "group",
     * "role", "text", the "item" quoted (none of the whole work), the names of the "values" found saying it, the
     * "proposed" one, those it "rules out" by their names, each with why ("<name>: <why>").
     */
    @Then("the statements of the work {string} of {string} are:")
    fun statements(work: String, source: String, rows: DataTable) {
        val listed = listedStatements(source, stores.workOf(source, work))
        val shown = listed.map { s ->
            mapOf(
                "field" to s.facet,
                "group" to s.group.orEmpty(),
                "role" to s.role?.value.orEmpty(),
                "text" to s.text,
                "item" to s.item?.let { itemName(s) }.orEmpty(),
                "values" to s.propertyValues.joinToString(", ") { it.name },
                "proposed" to s.proposed.orEmpty(),
                RULES_OUT to s.rejected.joinToString(", ") { "${it.name}: ${it.why}" },
            )
        }
        val columns = rows.asLists().first().map { it.orEmpty() }
        val expected: List<Map<String, String>> = rows.asMaps().map { r -> columns.associateWith { r[it].orEmpty() } }
        assertEquals(expected, shown.map { s -> columns.associateWith { s.getValue(it) } })
    }

    private fun itemName(s: WorkStatement): String =
        stores.source(s.source!!)!!.items.find(s.item!!)?.let { "${it.siteId} of ${s.source}" }.orEmpty()

    private fun statementOf(source: String, id: Long, text: String): WorkStatement =
        listedStatements(source, id).first { it.text == text }

    private fun listedStatements(source: String, id: Long): List<WorkStatement> =
        ask.answer(HttpMethod.GET, statementsOf(source, id), STATEMENTS)

    private fun statementsOf(source: String, id: Long) = "/items/$source/$id/statements"

    private fun digestsOf(source: String, id: Long) = "/items/$source/$id/digests"

    /**
     * The key of the [value] of the [facet]: of the tags one an agent made or a site's tag of [source], of the
     * universes as [UniverseSteps] names them, of any other field as it is.
     */
    private fun keyOf(source: String, facet: String, value: String): String =
        when (facet) {
            TAGS -> made.keyOf(source, value)
            UNIVERSE -> universes.valueOrNull(value) ?: value
            // A character and a pairing by their numbers; one of no character as it is, for the plugin to refuse
            else -> runCatching { stores.characterKey(facet, value) }.getOrDefault(value)
        }

    /** A reader's digests of portions of the work's item, a row a digest: its "first" and "last" part, its "text". */
    @When("a reader digests the work {string} of {string}:")
    fun digests(work: String, source: String, rows: DataTable) {
        val written =
            rows.asMaps().map {
                NewWorkDigest(it.getValue("first")!!, it.getValue("last")!!, it.getValue("text")!!, READER)
            }
        val answered = ask.answer(HttpMethod.POST, digestsOf(source, stores.workOf(source, work)), DIGESTS, written)
        assertEquals(written.map { it.text }, answered.map { it.text }, "the digests written, in the order sent")
    }

    /** The digest [text] of the work gone. */
    @When("the digest {string} of the work {string} of {string} is deleted")
    fun deletesDigest(text: String, work: String, source: String) {
        val id = stores.workOf(source, work)
        val digest = ask.answer(HttpMethod.GET, digestsOf(source, id), DIGESTS).first { it.text == text }
        ask.answer(HttpMethod.DELETE, "${digestsOf(source, id)}/${digest.id}", DIGESTS)
        ask.assertNotFound(HttpMethod.DELETE, "${digestsOf(source, id)}/${digest.id}")
    }

    /**
     * The digests of the work, a row a digest: the "item" ("<work> of <site>"), its "first" and "last" part, "text".
     */
    @Then("the digests of the work {string} of {string} are:")
    fun digestsAre(work: String, source: String, rows: DataTable) {
        val listed = ask.answer(HttpMethod.GET, digestsOf(source, stores.workOf(source, work)), DIGESTS)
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
                    it.getValue("group")!!,
                    it.getValue("name")!!,
                    READER,
                    ordinal = it["ordinal"]?.toIntOrNull(),
                    whenSaid = it["when"]?.takeIf { w -> w.isNotEmpty() },
                    source = "https://canon.example/${it.getValue("name")}",
                )
            }
        val answered = ask.answer(HttpMethod.POST, FACTS, LISTED_FACTS, written, of(universe))
        assertEquals(written.map { it.name }, answered.map { it.name }, "the facts written, in the order sent")
    }

    /** The tag made of the fact [name] of the [universe]: the site's tag [tag] of [source]; none of "nothing". */
    @When("the fact {string} of the universe {string} is made the tag {string} of {string}")
    fun binds(name: String, universe: String, tag: String, source: String) {
        val fact = factOf(universe, name)
        val asked = FactTagRequest(if (tag == NOTHING) null else made.keyOf(source, tag))
        ask.answer(HttpMethod.PUT, "$FACTS/$fact/tag", FACT, asked)
    }

    /** The fact [name] of the [universe] gone. */
    @When("the fact {string} of the universe {string} is deleted")
    fun deletesFact(name: String, universe: String) {
        val fact = factOf(universe, name)
        ask.answer(HttpMethod.DELETE, "$FACTS/$fact", LISTED_FACTS)
        ask.assertNotFound(HttpMethod.DELETE, "$FACTS/$fact")
    }

    private fun factOf(universe: String, name: String): Long = listedFacts(universe).first { it.name == name }.id

    private fun listedFacts(universe: String): List<UniverseFact> =
        ask.answer(HttpMethod.GET, FACTS, LISTED_FACTS, params = of(universe))

    /** The universe named in a scenario as the API asks it: by its value. */
    private fun of(universe: String) = mapOf("universe" to universes.valueOf(universe))

    /**
     * The facts of the [universe] in their order, a row a fact: its "group", "name", "ordinal", the "tag" made of it.
     */
    @Then("the facts of the universe {string} are:")
    fun factsAre(universe: String, rows: DataTable) {
        val shown =
            listedFacts(universe).map {
                listOf(it.group, it.name, it.ordinal?.toString().orEmpty(), it.tag?.name.orEmpty())
            }
        assertEquals(rows.asLists().drop(1).map { r -> r.map { it.orEmpty() } }, shown)
    }

    companion object {
        /** The site of the scenarios of the agents' notes: its models and its pairs of works of its own works alone. */
        const val SITE = "notesite"

        /** Its content type, a kind of books of its own, shared with the scenarios of the tags of universes. */
        const val TYPE = "agentbooks"

        private const val READER = "a reader of the tests"

        /** The matcher of the tests, its answers said by "ai-notes/matcher-of-tests". */
        const val MATCHER = "matcher-of-tests"
        private const val TAGS = "tags"
        private const val UNIVERSE = "universe"
        private const val NOT_THERE = 404
        private const val PROPOSED = "proposed"
        private const val RULES_OUT = "rules out"
        private const val NOTHING = "nothing"
        private const val FACTS = "/universes/facts"

        /** The statements of a work, as the API lists them. */
        val STATEMENTS = object : TypeReference<List<WorkStatement>>() {}
        private val STATEMENT = object : TypeReference<WorkStatement>() {}
        private val DIGESTS = object : TypeReference<List<WorkDigest>>() {}
        private val LISTED_FACTS = object : TypeReference<List<UniverseFact>>() {}
        private val FACT = object : TypeReference<UniverseFact>() {}
    }
}
