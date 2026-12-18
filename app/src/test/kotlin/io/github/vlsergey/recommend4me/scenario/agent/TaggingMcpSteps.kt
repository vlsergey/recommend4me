package io.github.vlsergey.recommend4me.scenario.agent

import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import io.github.vlsergey.recommend4me.scenario.tag.workOf
import io.github.vlsergey.recommend4me.source.Stores
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

/** A client of the application's Streamable HTTP endpoint. All identifiers come from what the client reads. */
class TaggingMcpSteps(private val stores: Stores, private val json: JsonMapper, context: WebApplicationContext) {
    private val http = MockMvcBuilders.webAppContextSetup(context).build()
    private lateinit var item: Map<String, Any>
    private lateinit var book: JsonNode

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
        assertTrue(call("book_tops", mapOf("limit" to 1))["books"].isArray)
        item = mapOf("source" to source, "item" to stores.workOf(source, work))
        book = call("book", item)
        assertEquals(source, book["textEdition"]["source"].asString())
        assertEquals(item.getValue("item"), book["textEdition"]["item"].asLong())
        assertEquals("p0", book["parts"].first()["part"].asString())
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
        assertEquals(matches.size, call("match_field", batch)["decisionsWritten"].asInt())
        assertEquals(0, call("match_field", batch)["decisionsWritten"].asInt())
        assertEquals(matches.size, call("statements", item)["rows"].size())
        val field = call("field", item + ("facet" to "tags"))
        assertTrue(field["rows"].any { it["saidBy"]?.asString() == "ai-notes/${AgentNoteSteps.MATCHER}" })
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
    }
}
