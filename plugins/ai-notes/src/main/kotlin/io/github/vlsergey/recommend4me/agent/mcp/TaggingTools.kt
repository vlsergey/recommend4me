package io.github.vlsergey.recommend4me.agent.mcp

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.universe.UniverseFacets

/** Tool definitions also validate calls. All source and item keys are those of the catalogue. */
class TaggingTools(read: ReadingTools, write: MatchingTools, digests: DigestTools) {
    private val tools =
        listOf(
                Tool(
                    "book_tops",
                    "Current six rankings of books, interleaved. Follow each ranking's next offset.",
                    obj(
                        "",
                        "limit" to integer(1, TOP_LIMIT),
                        "offsets" to obj("", *RANKS.map { it to offset }.toTypedArray()),
                    ),
                    read::tops,
                ),
                Tool(
                    "noted_works",
                    "Works with saved statements or digests, once per normalized work with all current editions. " +
                        "Use next as after. Counts include unfinished work.",
                    obj("", "after" to integer(0, Long.MAX_VALUE), "limit" to integer(1, WORK_LIMIT)),
                    write::notedWorks,
                ),
                Tool(
                    "book",
                    "Editions, synopsis, cycle order and chapters. Use the textEdition item for reading and quotes.",
                    obj("source item", *item),
                    read::book,
                ),
                Tool(
                    "read_part",
                    "Read a chapter. Use next as start until the last slice. Offsets count Unicode code points.",
                    obj("source item part", *item, "part" to text, "start" to offset, "length" to integer(1, MAX_TEXT)),
                    read::part,
                ),
                Tool(
                    "digests",
                    "Read portion summaries across editions in chapter order per edition. Resume with next as start.",
                    obj("source item", *item, "start" to offset),
                    digests::list,
                ),
                Tool(
                    "save_digests",
                    "Save summaries for the edition read. Use inclusive chapter IDs. Identical retries reuse IDs.",
                    obj(
                        "source item agent digests",
                        *item,
                        "agent" to digestKey,
                        "digests" to array(digest, MAX_DIGESTS),
                    ),
                    digests::save,
                    true,
                ),
                Tool(
                    "field",
                    "Site evidence, answers and offers. Omitted saidBy on an answer means the owner. " +
                        "Only impliedByAnswer confirms inheritance from an accepted tag.",
                    obj(
                        "source item facet",
                        *item,
                        "facet" to field,
                        "offersOnly" to boolean,
                        "start" to offset,
                        "limit" to integer(1, FIELD_LIMIT),
                    ),
                    read::field,
                ),
                Tool(
                    "lookup",
                    "Look up names in the selected field. Skip ignored keys. For characters, universes lists " +
                        "where the character is kept. Original characters need no universe.",
                    obj(
                        "source facet queries",
                        "source" to text,
                        "facet" to field,
                        "queries" to array(text, MAX_NAMES),
                        "limit" to integer(1, SEARCH_LIMIT),
                    ),
                    read::lookup,
                ),
                Tool(
                    "statements",
                    "Saved evidence and matches. Page with start.",
                    obj(
                        "source item",
                        *item,
                        "facet" to field,
                        "start" to offset,
                        "limit" to integer(1, STATEMENT_LIMIT),
                    ),
                    write::statements,
                ),
                Tool(
                    "save_statements",
                    "Verify quotes, save evidence and reuse identical facts. Returns ids in input order.",
                    obj("source item agent facts", *item, "agent" to text, "facts" to array(fact, MAX_FACTS)),
                    write::save,
                    true,
                ),
                Tool(
                    "match_field",
                    "Replace matches of one field and log decisions. [] clears values. For kind, choose one of " +
                        UniverseFacets.KIND_FACET.values!!.joinToString { it.key } +
                        ".",
                    obj(
                        "source item agent facet matches",
                        *item,
                        "agent" to text,
                        "facet" to field,
                        "matches" to array(match, MAX_MATCHES),
                    ),
                    write::match,
                    true,
                ),
                Tool(
                    "complete_field",
                    "Complete a fully read field. An empty universe list requires a confirmed independent kind. " +
                        "Returns decisionId only for this agent's mark.",
                    obj(
                        "source item agent facet readAll",
                        *item,
                        "agent" to text,
                        "facet" to choice(COMPLETE),
                        "readAll" to boolean,
                    ),
                    write::complete,
                    true,
                ),
            )
            .associateBy { it.name }

    fun list() = tools.values.map { it.description }

    fun find(name: String?): Tool? = tools[name]
}

class Tool(
    val name: String,
    meaning: String,
    private val schema: Schema,
    private val run: (Arguments) -> Any,
    writes: Boolean = false,
) {
    val description =
        mapOf(
            "name" to name,
            "description" to meaning,
            "inputSchema" to schema.spec,
            "annotations" to mapOf("readOnlyHint" to !writes, "openWorldHint" to false),
        )

    fun call(args: Map<*, *>): Any {
        schema.check(args, name)
        return run(Arguments(args))
    }
}

class Arguments(private val args: Map<*, *>) {
    fun text(name: String) = args[name] as String

    fun optional(name: String) = args[name] as String?

    fun number(name: String) = (args[name] as Number).toLong()

    fun int(name: String, fallback: Int) = (args[name] as? Number)?.toInt() ?: fallback

    fun flag(name: String) = args[name] == true

    fun item() = ItemKey(text("source"), number("item"))

    fun strings(name: String) = (args[name] as List<*>).map { it as String }

    fun entries(name: String) = (args[name] as? List<*>).orEmpty().map { Arguments(it as Map<*, *>) }

    fun offsets() = args["offsets"] as? Map<*, *>

    fun cursor() = (args["after"] as? Number)?.toLong() ?: 0L
}

class Schema(val spec: Map<String, Any>, val check: (Any?, String) -> Unit)

private fun obj(names: String, vararg fields: Pair<String, Schema>): Schema {
    val required = names.split(' ').filter(String::isNotEmpty)
    val properties = fields.toMap()
    return Schema(
        mapOf(
            "type" to "object",
            "required" to required,
            "additionalProperties" to false,
            "properties" to properties.mapValues { it.value.spec },
        )
    ) { value, path ->
        require(value is Map<*, *> && value.keys.containsAll(required)) { "$path requires $required" }
        value.forEach { (k, v) ->
            val schema = requireNotNull(properties[k]) { "Unknown argument $path.$k" }
            schema.check(v, "$path.$k")
        }
    }
}

private fun integer(min: Int, max: Long) =
    Schema(mapOf("type" to "integer", "minimum" to min, "maximum" to max)) { value, path ->
        require((value is Int || value is Long) && (value as Number).toLong() in min..max) { "Invalid number at $path" }
    }

private fun choice(options: List<String>) =
    Schema(mapOf("type" to "string", "enum" to options)) { value, path ->
        require(value in options) { "$path must be one of $options" }
    }

private fun array(element: Schema, max: Int, min: Int = 1) =
    Schema(mapOf("type" to "array", "items" to element.spec, "minItems" to min, "maxItems" to max)) { value, path ->
        require(value is List<*> && value.size in min..max) { "$path requires $min to $max entries" }
        value.forEachIndexed { i, entry -> element.check(entry, "$path[$i]") }
    }

private const val TOP_LIMIT = 50L
private const val WORK_LIMIT = 200L
private const val FIELD_LIMIT = 2000L
private const val STATEMENT_LIMIT = 500L
private const val MAX_TEXT = 50000L
private const val MAX_NAMES = 20
private const val SEARCH_LIMIT = 25L
private const val MAX_FACTS = 200
private const val MAX_DIGESTS = 50
private const val DIGEST_KEY_LENGTH = 200
private const val DIGEST_LENGTH = 100_000
private const val MAX_MATCHES = 500
private val COMPLETE = listOf("universe", "characters", "secondary-characters", "pairings")
private val field = choice(COMPLETE + listOf("tags", UniverseFacets.KIND))
private val offset = integer(0, Int.MAX_VALUE.toLong())
private val text =
    Schema(mapOf("type" to "string", "minLength" to 1)) { value, path ->
        require(value is String && value.isNotBlank()) { "$path must be nonblank" }
    }
private val boolean =
    Schema(mapOf("type" to "boolean")) { value, path ->
        require(value is Boolean) { "$path must be boolean" }
    }
private val id = integer(1, Long.MAX_VALUE)
private val item = arrayOf("source" to text, "item" to id)

private fun boundedText(limit: Int) =
    Schema(text.spec + ("maxLength" to limit)) { value, path ->
        text.check(value, path)
        require((value as String).length <= limit) { "$path exceeds $limit characters" }
    }

private val digestKey = boundedText(DIGEST_KEY_LENGTH)
private val digest =
    obj(
        "firstPart lastPart text",
        "firstPart" to digestKey,
        "lastPart" to digestKey,
        "text" to boundedText(DIGEST_LENGTH),
    )
private val fact =
    obj(
        "facet text",
        "facet" to field,
        "text" to text,
        "group" to text,
        "part" to text,
        "quote" to text,
        "place" to text,
        "role" to choice(listOf("central", "active")),
    )
private val rejection = obj("key why", "key" to text, "why" to text)
private val match =
    obj(
        "id values",
        "id" to id,
        "values" to array(text, MAX_MATCHES, 0),
        "rejected" to array(rejection, MAX_MATCHES, 0),
        "proposed" to text,
    )
