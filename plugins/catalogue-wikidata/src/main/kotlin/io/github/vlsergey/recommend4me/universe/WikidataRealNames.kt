package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.universe.WikidataClient.Companion.idOf

/**
 * ONE CHARACTER IN TWO ITEMS OF WIKIDATA, AND WHICH OF THEM IS ITS REAL NAME (owner, 2026-12-09): a hero and the person
 * behind the mask (Batman, Bruce Wayne), a pseudonym and its bearer (the Half-Blood Prince, Severus Snape), a form and
 * the one taking it (Nightmare Moon, Princess Luna), said "the same as" each other (P460, either way). Of two such
 * items, the real name is told by these, each before the next ([UniverseCharacter.realName], their digits):
 * 1. its label, in a language of its own, is made of its own given names (P735) and family name (P734), as those items
 *    are named in that language — the family name whole, some of the given names left out or not: Bruce Wayne, Peter
 *    Parker (Peter Benjamin) — a hero's name is none of its names;
 * 2. it is no pseudonym, pen name, alter ego or persona in a work of fiction: such an item is the other name;
 * 3. it is a secret identity: the civilian, under the mask;
 * 4. it has a given or a family name at all.
 */
internal class WikidataRealNames(private val client: WikidataClient) {

    /**
     * Of every entry `?c` [entries] binds, the entries said to be the same as it, either way, of the universe or not.
     */
    fun sameAs(entries: String): Map<String, Set<String>> {
        val out = HashMap<String, MutableSet<String>>()
        client
            .sparql("SELECT ?c ?same WHERE { $entries { ?c wdt:P460 ?same . } UNION { ?same wdt:P460 ?c . } }")
            .forEach { row ->
                val same = idOf(row["same"])
                val c = idOf(row["c"])
                if (ITEM.matches(same) && same != c) out.getOrPut(c) { HashSet() } += same
            }
        return out
    }

    /**
     * Of every entry `?c` [entries] binds, its given and family names (P735, P734) — every word of each name's label —
     * by the language of the label, in [languages] and of every language ([EVERY_LANGUAGE]).
     */
    fun personalNames(entries: String, languages: List<String>): Map<String, PersonalNames> {
        val langs = languages.joinToString(",") { "\"$it\"" }
        val names = HashMap<String, HashMap<String, Boolean>>()
        val labels = HashMap<String, HashMap<String, String>>()
        client
            .sparql(
                "SELECT ?c ?prop ?name ?label WHERE { $entries VALUES ?prop { wdt:P735 wdt:P734 } ?c ?prop ?name . " +
                    "OPTIONAL { ?name rdfs:label ?label . FILTER(LANG(?label) IN ($langs)) } }"
            )
            .forEach { row ->
                val name = idOf(row["name"])
                names.getOrPut(idOf(row["c"])) { HashMap() }[name] = row["prop"]?.value.orEmpty().endsWith(FAMILY_NAME)
                row["label"]?.let { l -> labels.getOrPut(name) { HashMap() }[l.xmlLang.orEmpty()] = l.value.orEmpty() }
            }
        return names.mapValues { (_, of) ->
            PersonalNames(
                given = of.filterValues { !it }.keys.map { labels[it].orEmpty() },
                family = of.filterValues { it }.keys.map { labels[it].orEmpty() },
            )
        }
    }

    /** The given and family names of an entry: of each, its label by language. */
    class PersonalNames(private val given: List<Map<String, String>>, private val family: List<Map<String, String>>) {
        /**
         * Whether the [label] of the language [lang] is made of these names, as named in the language or of every
         * language, in any order: every family name in it, one of the given names at least when there are any — some
         * left out (Peter Parker of Peter, Benjamin and Parker) —, and nothing else; a family name not named so makes
         * none, nor a family name alone of one with given names (Wilson of Jim Wilson).
         */
        fun make(lang: String, label: String): Boolean {
            val familyWords = family.map { it[lang] ?: it[EVERY_LANGUAGE] ?: return false }.flatMap(::wordsOf)
            val givenWords = given.mapNotNull { it[lang] ?: it[EVERY_LANGUAGE] }.flatMap(::wordsOf).toSet()
            val said = wordsOf(label).toSet()
            return said.isNotEmpty() &&
                said.containsAll(familyWords) &&
                (givenWords + familyWords).containsAll(said) &&
                (given.isEmpty() || said.any { it in givenWords })
        }
    }

    companion object {
        private val ITEM = Regex("Q\\d+")

        /** The property of a family name, P734, as the query names it. */
        private const val FAMILY_NAME = "P734"

        /** The classes of another name: pseudonym, pen name, alter ego, persona in a work of fiction. */
        private val OTHER_NAMES = setOf("Q61002", "Q127843", "Q201662", "Q65048168")

        /** The classes of the name under the mask: secret identity, secret superhero identity. */
        private val SECRET_IDENTITIES = setOf("Q930420", "Q135268030")

        /** The digits of [realName], each worth more than all after it together. */
        private const val OWN_NAME = 8
        private const val NO_OTHER_NAME = 4
        private const val SECRET_IDENTITY = 2
        private const val NAMED = 1

        /** The words of a name, lower case: split at spaces and at hyphens. */
        private fun wordsOf(name: String): List<String> =
            name.lowercase().split(Regex("[\\s\\-‐]+")).filter { it.isNotEmpty() }

        /**
         * How much an entry of [labels] (by language), of the [classes], with the given and family [names] (none when
         * it has none) is a real name rather than another one: the rules above as digits, the first the greatest.
         */
        fun realName(labels: Map<String, String>, classes: Collection<String>, names: PersonalNames?): Int {
            val own = names != null && labels.any { (lang, label) -> names.make(lang, label) }
            return (if (own) OWN_NAME else 0) +
                (if (classes.none { it in OTHER_NAMES }) NO_OTHER_NAME else 0) +
                (if (classes.any { it in SECRET_IDENTITIES }) SECRET_IDENTITY else 0) +
                (if (names != null) NAMED else 0)
        }
    }
}
