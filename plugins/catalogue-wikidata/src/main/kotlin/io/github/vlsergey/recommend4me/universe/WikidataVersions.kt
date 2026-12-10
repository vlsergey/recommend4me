package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.universe.WikidataClient.Companion.idOf

/**
 * WHICH CHARACTER AN ENTRY IS A VERSION OF: the same character adapted to another medium (owner, 2026-12-10) — Gwen
 * Stacy of the films of Gwen Stacy of the comics, Peter Maximoff of the X-Men films of Quicksilver. "Based on" (P144)
 * alone says no more than that one was made after the other: Bizarro, Ultraman, Power Girl and Ben Reilly are
 * characters of their own based on Superman, Supergirl and Spider-Man, and the Super-Soldier of Amalgam is Superman and
 * Captain America made one. An entry is a version of the one item it is based on when:
 * - it is based on that one alone — one based on two or more is of none ([basedOn]);
 * - it is a character of a film, a series, an animation or a game ([ADAPTED]) and none of print ([PRINTED]): a comics
 *   character based on another is a character of its own;
 * - its own name, a label of it in a language asked, is a name of that item, a label or an alias: an adaptation keeps
 *   the character's name (Peter Maximoff is an alias of Quicksilver), a character of its own has its own (Clark
 *   Luthor), and one sharing a mantle alone is another character (Michelle Jones, "MJ", of Mary Jane Watson; Amaya
 *   Jiwe, Vixen, of Mari McCabe). When unsure it is of none: the user makes two entries one character on the screen of
 *   the universe.
 */
internal class WikidataVersions(private val client: WikidataClient) {

    /**
     * Of the entries [basedOn] tells what they are based on, the one item each is a version of: entry to item. Their
     * [classes], their [labels] and their [names] — the labels and the aliases —, lowercased, are given; the names of
     * the items outside them are asked in [languages].
     */
    fun of(
        basedOn: Map<String, Set<String>>,
        classes: Map<String, List<String>>,
        labels: Map<String, Set<String>>,
        names: Map<String, Set<String>>,
        languages: List<String>,
    ): Map<String, String> {
        val candidates =
            basedOn
                .filterValues { it.size == 1 }
                .mapValues { it.value.single() }
                .filter { (entry, _) ->
                    val of = classes[entry].orEmpty()
                    of.any(ADAPTED::contains) && of.none(PRINTED::contains)
                }
        val asked = candidates.values.filter { it !in names }.distinct()
        val all = names + namesOf(asked, languages)
        return candidates.filter { (entry, original) ->
            val of = all[original].orEmpty()
            labels[entry].orEmpty().any(of::contains)
        }
    }

    /** The labels and the aliases of the [items] in [languages], lowercased, by item. */
    private fun namesOf(items: List<String>, languages: List<String>): Map<String, Set<String>> {
        if (items.isEmpty()) return emptyMap()
        val langs = languages.joinToString(",") { "\"$it\"" }
        val out = HashMap<String, MutableSet<String>>()
        items.chunked(BATCH).forEach { chunk ->
            client
                .sparql(
                    "SELECT ?c ?text WHERE { VALUES ?c { ${chunk.joinToString(" ") { "wd:$it" }} } " +
                        "{ ?c rdfs:label ?text } UNION { ?c skos:altLabel ?text } FILTER(LANG(?text) IN ($langs)) }"
                )
                .forEach { row ->
                    out.getOrPut(idOf(row["c"])) { HashSet() } += row["text"]?.value.orEmpty().lowercase()
                }
        }
        return out
    }

    private companion object {
        /** The characters of an adaptation: of a film, a series, an animation, a game. */
        val ADAPTED = setOf("Q15773347", "Q15773317", "Q15711870", "Q1569167")

        /** The characters of print: of comics, of literature. */
        val PRINTED = setOf("Q1114461", "Q3658341")

        /** The items one query asks the names of at most: the length of its list, not a meaning. */
        const val BATCH = 500
    }
}
