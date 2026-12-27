package io.github.vlsergey.recommend4me.agent.mcp

import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.work.BookOrder
import io.github.vlsergey.recommend4me.work.PluginWorkPages
import io.github.vlsergey.recommend4me.work.WorkEdition

/** A reader sees the editions and chapters separately from the matcher's dictionary and the model's offers. */
class ReadingTools(private val pages: PluginWorkPages) {
    fun tops(args: Arguments): Any {
        val offsets = args.offsets()
        val limit = args.int("limit", DEFAULT_TOP)
        val rankings =
            RANKS.filter { offsets == null || offsets.containsKey(it) }
                .associateWith { rank ->
                    val offset = (offsets?.get(rank) as? Number)?.toInt() ?: 0
                    pages.books(rank.startsWith("RATED_"), BookOrder.valueOf(rank.substringAfter('_')), offset, limit)
                }
        val seen = mutableSetOf<String>()
        val books = buildList {
            repeat(limit) { i ->
                rankings.forEach { (rank, page) ->
                    val book = page.books.getOrNull(i)
                    if (book != null && seen.add(book.work)) {
                        add(book.item.ref() + mapOf("work" to book.work, "title" to book.title, "ranking" to rank))
                    }
                }
            }
        }
        val next = rankings.mapNotNull { (key, p) -> p.nextOffset?.let { key to it } }.toMap()
        return mapOf("books" to books, "offsets" to next)
    }

    fun book(args: Arguments): Any {
        val key = args.item()
        val first = pages.edition(key)
        val editions =
            (listOf(key) + first.sites).distinct().associateWith {
                if (it == key) first else pages.edition(it)
            }
        val best = editions.maxBy { it.value.coverage() }
        return mapOf(
            "editions" to
                editions.map { (k, e) ->
                    k.ref() +
                        mapOf(
                            "title" to e.title,
                            "available" to e.coverage(),
                            "total" to e.parts.size,
                            "synopsis" to e.synopsis,
                        )
                },
            "series" to first.series.map { it.item.ref() + mapOf("title" to it.title, "positions" to it.positions) },
            "textEdition" to best.key.ref().takeIf { best.value.coverage() > 0 },
            "parts" to best.value.parts.map { mapOf("part" to it.id, "title" to it.title, "hasText" to it.available) },
        )
    }

    fun part(args: Arguments): Any {
        val part = args.text("part")
        val text = pages.chapter(args.item(), part)
        val start = args.int("start", 0)
        val count = text.codePointCount(0, text.length)
        require(start <= count) { "Offset beyond chapter" }
        val size = minOf(count - start, args.int("length", DEFAULT_LENGTH))
        val from = text.offsetByCodePoints(0, start)
        val chunk = text.substring(from, text.offsetByCodePoints(from, size))
        return mapOf(
            "part" to part,
            "start" to start,
            "text" to chunk,
            "next" to (start + size).takeIf { it < count },
            "bytesUTF8" to text.toByteArray().size,
        )
    }

    fun field(args: Arguments): Any {
        val f = pages.field(args.item(), args.text("facet"))
        val values = f.values.filter { !args.flag("offersOnly") || (it.corrected == null && !it.implied) }
        return mapOf("complete" to f.complete, "completeSaidBy" to f.saidBy, "said" to f.words) +
            slice(values, args, args.int("limit", FIELD_SIZE)) { v ->
                mapOf(
                        "key" to v.key,
                        "name" to v.name,
                        "group" to v.group,
                        "fromSite" to v.fromSite,
                        "corrected" to v.corrected,
                        "saidBy" to v.saidBy,
                        "implied" to v.implied,
                        "impliedByAnswer" to v.impliedByAnswer,
                        "chance" to v.chance,
                    )
                    .filterValues { it != null && it != false }
            }
    }

    fun lookup(args: Arguments): Any =
        args.strings("queries").distinct().associateWith { query ->
            pages.lookup(args.text("source"), args.text("facet"), query, args.int("limit", DEFAULT_LIMIT)).map {
                mapOf(
                    "key" to it.key,
                    "name" to it.name,
                    "group" to it.group,
                    "universes" to it.universes,
                    "parents" to it.parents,
                    "ignored" to it.ignored,
                )
            }
        }

    private fun ItemKey.ref() = mapOf("source" to source, "item" to id)

    private fun WorkEdition.coverage() = parts.count { it.available }

    private companion object {
        const val DEFAULT_TOP = 10
        const val DEFAULT_LENGTH = 16000
        const val FIELD_SIZE = 60
        const val DEFAULT_LIMIT = 8
    }
}

internal val RANKS = listOf("RATED", "UNRATED").flatMap { view -> BookOrder.entries.map { "${view}_$it" } }

internal fun <T> slice(values: List<T>, args: Arguments, limit: Int, shown: (T) -> Any): Map<String, Any?> {
    val start = args.int("start", 0).coerceAtMost(values.size)
    val end = minOf(values.size, start + limit)
    return mapOf("rows" to values.subList(start, end).map(shown), "next" to end.takeIf { it < values.size })
}
