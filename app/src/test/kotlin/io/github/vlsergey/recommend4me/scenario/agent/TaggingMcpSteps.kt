package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.scenario.tag.workOf
import io.github.vlsergey.recommend4me.scenario.universe.UniverseSteps
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagsController
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

/** A client of the application's Streamable HTTP endpoint. All identifiers come from what the client reads. */
class TaggingMcpSteps(
    private val stores: Stores,
    private val json: JsonMapper,
    context: WebApplicationContext,
    private val universes: UniverseSteps,
    private val tags: TagsController,
) {
    private val http = MockMvcBuilders.webAppContextSetup(context).build()
    private lateinit var item: Map<String, Any>
    private lateinit var book: JsonNode

    @Then("the MCP matcher looking up {string} of {string} finds:")
    fun characters(facet: String, source: String, expected: DataTable) {
        val rows = expected.asMaps()
        val args = mapOf("source" to source, "facet" to facet, "queries" to rows.map { it.getValue("name") })
        val found = call("lookup", args)
        for (row in rows) {
            val name = row.getValue("name")
            val hit = found[name].single { it["name"].asString() == name }
            val kept = row["universes"].orEmpty().split(',').filter { it.isNotBlank() }.map(universes::valueOf)
            assertEquals(kept.toSet(), hit["universes"].mapNotNull { it.asString() }.toSet(), name)
            assertEquals(row["ignored"] == "yes", hit["ignored"].asBoolean(), name)
        }
    }

    @Then("the MCP matcher finds at most {int} tags per spelling on {string}:")
    fun tagLookup(limit: Int, source: String, expected: DataTable) {
        val rows = expected.asMaps()
        val queries = rows.map { it.getValue("spelling") }
        val args = mapOf("source" to source, "facet" to "tags", "queries" to queries, "limit" to limit)
        val found = call("lookup", args)
        for (row in rows) {
            val word = row.getValue("spelling")
            val page = tags.listTags(word, null, null, null, null, null, 0, limit).body!!.tags
            val hits = found[word].toList()
            assertEquals(row["names"].orEmpty(), hits.joinToString(",") { it["name"].asString() }, word)
            assertEquals(page.map { it.key }, hits.map { it["key"].asString() }, word)
            page.zip(hits).forEach { (tag, hit) ->
                assertEquals(tag.parents.map { it.key }, hit["parents"].toList().map { it.asString() })
                assertEquals(tag.universes.map { it.value }, hit["universes"].toList().map { it.asString() })
                assertEquals(tag.group.value, hit["group"].asString())
                assertEquals(tag.ignored, hit["ignored"].asBoolean())
            }
        }
    }

    @When("a local MCP reader opens the work {string} of {string}")
    fun open(work: String, source: String) {
        val init = request("initialize", mapOf("protocolVersion" to VERSION))
        assertEquals(VERSION, init["protocolVersion"].asString())
        request("notifications/initialized", emptyMap(), ACCEPTED)
        request("tools/list", emptyMap(), FORBIDDEN, "https://other.example")
        discover()
        assertTrue(request("ping", emptyMap()).isObject)
        val tools = request("tools/list", emptyMap())["tools"]
        assertTrue(tools.any { it["name"].asString() == "match_field" })
        for (name in listOf("digests", "save_digests", "noted_works")) {
            val tool = tools.single { it["name"].asString() == name }
            assertEquals(name != "save_digests", tool["annotations"]["readOnlyHint"].asBoolean())
        }
        assertTrue(call("book_tops", mapOf("limit" to 1))["books"].isArray)
        item = mapOf("source" to source, "item" to stores.workOf(source, work))
        book = call("book", item)
        assertEquals(source, book["textEdition"]["source"].asString())
        assertEquals(item.getValue("item"), book["textEdition"]["item"].asLong())
        assertEquals("p0", book["parts"].first()["part"].asString())
    }

    @Then("the MCP reader opening {string} of {string} reads the text of {string} and sees the editions:")
    fun editions(opened: String, source: String, fullest: String, expected: DataTable) {
        val result = call("book", mapOf("source" to source, "item" to stores.workOf(source, opened)))
        assertEquals(stores.workOf(source, fullest), result["textEdition"]["item"].asLong())
        assertEquals(book["parts"], result["parts"])
        val editions = result["editions"]
        val rows = expected.asMaps()
        assertEquals(rows.size, editions.size())
        rows.forEachIndexed { index, row ->
            val entry = editions[index]
            assertEquals(stores.workOf(source, row["work"]!!), entry["item"].asLong())
            assertEquals(row["title"], entry["title"].asString())
            assertEquals(row["synopsis"], entry["synopsis"].single().asString())
            assertEquals(row["chapters"]!!.toInt(), entry["available"].asInt())
            assertEquals(entry["total"], entry["available"])
        }
    }

    @Then("the MCP reader sees the series in the order given by {string}:")
    fun series(source: String, expected: DataTable) {
        val rows = expected.asMaps()
        val series = book["series"]
        assertEquals(rows.size, series.size())
        rows.forEachIndexed { index, row ->
            val entry = series[index]
            assertEquals(source, entry["source"].asString())
            assertEquals(stores.workOf(source, row["work"]!!), entry["item"].asLong())
            assertEquals(row.getValue("title"), entry["title"].asString())
            assertEquals(index + 1, entry["positions"][source].asInt())
        }
    }

    private fun discover() {
        val meta =
            mapOf(
                "io.modelcontextprotocol/protocolVersion" to MODERN,
                "io.modelcontextprotocol/clientInfo" to mapOf("name" to "reader", "version" to "1"),
                "io.modelcontextprotocol/clientCapabilities" to emptyMap<String, String>(),
            )
        val method = "server/discover"
        val params = mapOf("_meta" to meta)
        val body = mapOf("jsonrpc" to "2.0", "id" to 1, "method" to method, "params" to params)
        fun discoverAs(header: String) =
            http
                .perform(
                    post("/api/plugins/ai-notes/mcp")
                        .header("Mcp-Method", header)
                        .header("MCP-Protocol-Version", MODERN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(body))
                )
                .andReturn()
                .response
        val result = json.readTree(discoverAs(method).contentAsByteArray)["result"]
        assertEquals("complete", result["resultType"].asString())
        assertTrue(result["supportedVersions"].any { it.asString() == MODERN })
        assertEquals(BAD_REQUEST, discoverAs("ping").status)
    }

    @Then("the MCP reader reads the first chapter as {string} and a false quotation saves nothing")
    fun read(text: String) {
        val chapter = item + ("part" to "p0")
        val first = call("read_part", chapter + ("length" to 1))
        val rest = call("read_part", chapter + ("start" to first["next"].asInt()))
        assertEquals(text, first["text"].asString() + rest["text"].asString())
        val facts = listOf(fact(text), fact("No such quote"))
        call("save_statements", item + mapOf("agent" to READER, "facts" to facts), true)
        assertTrue(call("statements", item)["rows"].isEmpty)
    }

    @Then("an unknown chapter or a reversed range leaves the MCP digests empty")
    fun invalidDigests() {
        val first = mapOf("firstPart" to "p0", "lastPart" to "p1", "text" to "Crossing the bay")
        val reversed = first + mapOf("firstPart" to "p1", "lastPart" to "p0")
        val unknown = first + ("lastPart" to "missing")
        val tooLong = first + ("text" to "x".repeat(MAX_DIGEST_LENGTH + 1))
        for (invalid in listOf(reversed, unknown, tooLong)) {
            val batch = item + mapOf("agent" to READER, "digests" to listOf(first, invalid))
            call("save_digests", batch, true)
            assertTrue(call("digests", item)["rows"].isEmpty)
        }
    }

    @When("the MCP reader submits these digests twice:") fun saveDigests(table: DataTable) = submitDigests(item, table)

    @When("the MCP reader submits these digests twice for {string}:")
    fun saveEditionDigests(work: String, table: DataTable) {
        val source = item.getValue("source") as String
        submitDigests(item + ("item" to stores.workOf(source, work)), table)
    }

    private fun submitDigests(edition: Map<String, Any>, table: DataTable) {
        val entries =
            table.asMaps().map {
                mapOf(
                    "firstPart" to it.getValue("first"),
                    "lastPart" to it.getValue("last"),
                    "text" to it.getValue("text"),
                )
            }
        val args = edition + mapOf("agent" to READER, "digests" to entries)
        val saved = call("save_digests", args)
        assertEquals(entries.distinct().size, saved["created"].asInt())
        val ids = saved["ids"].toList()
        assertEquals(entries.size, ids.size)
        val rows = call("digests", edition)["rows"].filter { it["item"].asLong() == edition["item"] }
        entries.zip(ids).forEach { (input, id) ->
            val row = rows.single { it["id"] == id }
            input.forEach { (key, value) -> assertEquals(value, row[key].asString()) }
        }
        val again = call("save_digests", args)
        assertEquals(0, again["created"].asInt())
        assertEquals(saved["ids"], again["ids"])
    }

    @Then("the MCP reader sees these digests in chapter order:")
    fun digests(table: DataTable) {
        val rows = call("digests", item)["rows"]
        val expected = table.asMaps()
        assertEquals(expected.size, rows.size())
        expected.forEachIndexed { i, row ->
            val source = item.getValue("source") as String
            assertEquals(source, rows[i]["source"].asString())
            assertEquals(stores.workOf(source, row["work"]!!), rows[i]["item"].asLong())
            assertEquals(row.getValue("first"), rows[i]["firstPart"].asString())
            assertEquals(row.getValue("last"), rows[i]["lastPart"].asString())
            assertEquals(row.getValue("text"), rows[i]["text"].asString())
            assertEquals(READER, rows[i]["reader"].asString())
        }
        assertEquals(rows.last(), call("digests", item + ("start" to expected.lastIndex))["rows"].single())
    }

    @Then("the MCP reader pages through {int} different summaries of the first chapter")
    fun digestPages(count: Int) {
        val parts = (1..count).map { mapOf("firstPart" to "p0", "lastPart" to "p0", "text" to "Section $it") }
        val args = item + mapOf("agent" to READER, "digests" to parts)
        val ids = call("save_digests", args)["ids"].toList()
        assertEquals(count, ids.distinct().size)
        val first = call("digests", item)
        val last = call("digests", item + ("start" to first["next"].asInt()))
        assertTrue(last["next"] == null || last["next"].isNull)
        assertEquals(ids, (first["rows"].toList() + last["rows"].toList()).map { it["id"] })
    }

    private fun fact(quote: String) = mapOf("facet" to "tags", "text" to quote, "part" to "p0", "quote" to quote)

    @When("the MCP reader submits {string} and {string} and the matcher answers their tags twice")
    fun match(first: String, second: String) {
        val facts = item + mapOf("agent" to READER, "facts" to listOf(fact(first), fact(second)))
        val ids = call("save_statements", facts)["ids"]
        assertEquals(ids, call("save_statements", facts)["ids"])
        val queries = listOf(first, second)
        val found = call("lookup", mapOf("source" to item.getValue("source"), "facet" to "tags", "queries" to queries))
        val matches = queries.mapIndexed { i, name ->
            val key = found[name].first { it["name"].asString().equals(name, true) }["key"].asString()
            mapOf("id" to ids[i].asLong(), "values" to listOf(key))
        }
        val batch = item + mapOf("agent" to AgentNoteSteps.MATCHER, "facet" to "tags", "matches" to matches)
        call("match_field", batch + ("facet" to "characters"), true)
        assertEquals(matches.size, call("match_field", batch)["decisionsWritten"].asInt())
        val subset = batch + ("matches" to listOf(matches.last()))
        assertEquals(0, call("match_field", subset)["decisionsWritten"].asInt())
        assertEquals(0, call("match_field", batch)["decisionsWritten"].asInt())
        assertEquals(matches.size, call("statements", item)["rows"].size())
        val field = call("field", item + ("facet" to "tags"))
        assertTrue(field["rows"].any { it["saidBy"]?.asString() == "ai-notes/${AgentNoteSteps.MATCHER}" })
    }

    @Then("the MCP client sees {string} implied by {word}")
    fun inheritance(name: String, source: String) {
        val rows = call("field", item + ("facet" to "tags"))["rows"]
        val parent = rows.single { it["name"].asString().equals(name, true) }
        assertTrue(parent["implied"].asBoolean())
        assertEquals(source == "answer", parent["impliedByAnswer"]?.asBoolean() == true)
    }

    @Then("the MCP client can page through tag answers and statements or verify them in one request each")
    fun readPages() {
        val tags = item + ("facet" to "tags")
        for ((name, maximum) in mapOf("field" to FIELD_LIMIT, "statements" to STATEMENT_LIMIT)) {
            val rows = call(name, tags)["rows"].toList()
            assertTrue(rows.size >= 2)
            val first = call(name, tags + ("limit" to 1))
            assertEquals(rows.first(), first["rows"].single())
            assertEquals(1, first["next"].asInt())
            val rest = call(name, tags + mapOf("start" to first["next"].asInt(), "limit" to maximum))
            assertEquals(rows.drop(1), rest["rows"].toList())
            assertTrue(rest["next"] == null || rest["next"].isNull)
            assertEquals(rows, call(name, tags + ("limit" to maximum))["rows"].toList())
            for (invalid in listOf(0, maximum + 1)) call(name, tags + ("limit" to invalid), true)
        }
        val offers = tags + ("offersOnly" to true)
        val expected = call("field", offers)["rows"].take(1)
        assertEquals(expected, call("field", offers + ("limit" to 1))["rows"].toList())
    }

    @When("the MCP matcher identifies fan fiction from {string} and the selected kind is {string}")
    fun matchKind(quote: String, selected: String) {
        val field = item + ("facet" to "kind")
        val args = field + ("agent" to AgentNoteSteps.MATCHER)
        val names = mapOf("source" to item.getValue("source"), "facet" to "kind", "queries" to listOf("фанф"))
        val kind = call("lookup", names)["фанф"].single()["key"].asString()
        assertEquals("fanfiction", kind)
        val clue = fact(quote) + ("facet" to "kind")
        val facts = listOf(clue, clue + ("text" to "A second clue"))
        val ids = call("save_statements", item + mapOf("agent" to READER, "facts" to facts))["ids"]
        val first = mapOf("id" to ids.first().asLong(), "values" to listOf(kind))
        val second = mapOf("id" to ids.last().asLong(), "values" to listOf("original"))
        val invalid = second + ("values" to listOf("invented"))
        call("match_field", args + ("matches" to listOf(invalid)), true)
        call("match_field", args + ("matches" to listOf(first, second)), true)
        assertTrue(call("statements", field)["rows"].all { it["values"].isEmpty })
        call("match_field", args + ("matches" to listOf(first)))
        call("match_field", args + ("matches" to listOf(second)), true)
        val no = mapOf("key" to kind, "why" to "Contradicts the first clue")
        val opposite = second + mapOf("values" to emptyList<String>(), "rejected" to listOf(no))
        call("match_field", args + ("matches" to listOf(opposite)), true)
        call("complete_field", args + ("readAll" to true), true)
        val rows = call("field", field)["rows"]
        val chosen = rows.single { it["corrected"]?.asString() in setOf("ADDED", "CONFIRMED") }
        assertEquals(selected, chosen["key"].asString())
    }

    @Then("the MCP matcher {word} complete the empty list of universes")
    fun emptyUniverse(outcome: String) {
        val field = item + ("facet" to "universe")
        val args = field + mapOf("agent" to AgentNoteSteps.MATCHER, "readAll" to true)
        val allowed = outcome == "can"
        val answer = call("complete_field", args, failed = !allowed)
        val saved = call("field", field)
        assertEquals(allowed, saved["complete"].asBoolean())
        assertTrue(saved["rows"].none { it["corrected"]?.asString() in setOf("ADDED", "CONFIRMED") })
        if (allowed) {
            assertEquals("ai-notes/${AgentNoteSteps.MATCHER}", saved["completeSaidBy"].asString())
            assertTrue(answer["decisionId"].asLong() > 0)
            assertEquals(answer, call("complete_field", args))
        }
    }

    @When("the MCP reader marks all pairings named after reading the entire work")
    fun complete() {
        val args = item + mapOf("facet" to "pairings", "agent" to AgentNoteSteps.MATCHER)
        call("complete_field", args + ("readAll" to false), true)
        val full = args + ("readAll" to true)
        val answer = call("complete_field", full)
        assertTrue(answer["complete"].asBoolean())
        assertTrue(answer["decisionId"].asLong() > 0)
        assertEquals(answer, call("complete_field", full))
        assertTrue(!call("complete_field", full + ("agent" to READER)).has("decisionId"))
        assertTrue(!call("complete_field", full + ("facet" to "characters")).has("decisionId"))
    }

    @Then("the MCP client finds the following notes for {string} of {string} across pages:")
    fun notedWorks(works: String, source: String, expected: DataTable) {
        val names = works.split(',').associateBy { stores.workOf(source, it) }
        call("noted_works", mapOf("limit" to 0), true)
        call("noted_works", mapOf("after" to -1), true)
        val actual = mutableListOf<List<String>>()
        for (row in notedPages()) {
            val editions =
                row["editions"]
                    .filter { it["source"].asString() == source }
                    .mapNotNull { names[it["item"].asLong()] }
                    .sorted()
            if (editions.isNotEmpty()) {
                actual.add(
                    listOf(
                        editions.joinToString(","),
                        row["statements"].asInt().toString(),
                        row["digests"].asInt().toString(),
                    )
                )
            }
        }
        assertEquals(expected.cells().drop(1).sortedBy { it.first() }, actual.sortedBy { it.first() })
    }

    private fun notedPages(): List<JsonNode> {
        val rows = mutableListOf<JsonNode>()
        var cursor = 0L
        while (true) {
            val page = call("noted_works", mapOf("limit" to 1, "after" to cursor))
            val entries = page["rows"].toList()
            assertTrue(entries.size <= 1)
            rows.addAll(entries)
            if (!page.has("next")) return rows
            val next = page["next"].asLong()
            assertTrue(next > cursor)
            assertEquals(next, entries.single()["work"].asLong())
            cursor = next
        }
    }

    private fun call(name: String, args: Map<String, Any>, failed: Boolean = false): JsonNode {
        val result = request("tools/call", mapOf("name" to name, "arguments" to args))
        assertEquals(failed, result["isError"].asBoolean(), result.toString())
        return if (failed) result else json.readTree(result["content"].first()["text"].asString())
    }

    private fun request(
        method: String,
        params: Map<String, Any>,
        status: Int = OK,
        origin: String = "http://localhost",
    ): JsonNode {
        val body = mutableMapOf<String, Any>("jsonrpc" to "2.0", "method" to method, "params" to params)
        if (status != ACCEPTED) body["id"] = "client-1"
        val query =
            post("/api/plugins/ai-notes/mcp")
                .header("Origin", origin)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body))
        val reply = http.perform(query).andReturn().response
        assertEquals(status, reply.status, reply.contentAsString)
        if (status != OK) return json.createObjectNode()
        val response = json.readTree(reply.contentAsByteArray)
        assertEquals("client-1", response["id"].asString())
        return response["result"]
    }

    private companion object {
        const val OK = 200
        const val ACCEPTED = 202
        const val BAD_REQUEST = 400
        const val MODERN = "2026-07-28"
        const val FORBIDDEN = 403
        const val VERSION = "2025-11-25"
        const val READER = "reader-of-tests"
        const val MAX_DIGEST_LENGTH = 100_000
        const val FIELD_LIMIT = 2000
        const val STATEMENT_LIMIT = 500
    }
}
