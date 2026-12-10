package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.universe.WikidataClient.Companion.idOf

/**
 * The characters of a universe as Wikidata says them — whatever is said to be in it or in any part of it — each with
 * its names and descriptions in the user's languages, its classes, its sex, the statements asked and what it is based
 * on — the character an adaptation is a version of ([WikidataVersions]) —; the items said the same as it, and how much
 * it is the real name of the character ([WikidataRealNames]).
 */
internal class WikidataCharacters(private val client: WikidataClient) {

    fun of(id: String, languages: List<String>, properties: Set<String>): List<UniverseCharacter> {
        require(ITEM.matches(id)) { "Not an item of Wikidata: $id" }
        val ids = entriesOf(id)
        if (ids.isEmpty()) return emptyList()
        val entries = "VALUES ?c { ${ids.joinToString(" ") { "wd:$it" }} }"
        // What each entry is (P31 "instance of"), asked by itself: joined to the names, it multiplies
        // them. OPTIONAL keeps the order — the entries first, then their classes: a plain join lets
        // the service start from every P31 statement there is and run out of time
        val classes =
            itemsOf("SELECT ?c ?class WHERE { $entries OPTIONAL { ?c wdt:P31 ?class . } }", "class") { ArrayList() }
        // The sex or gender of each entry (P21), asked by itself the same way
        val sexes = itemsOf("SELECT ?c ?sex WHERE { $entries OPTIONAL { ?c wdt:P21 ?sex . } }", "sex") { HashSet() }
        // What each entry is based on (P144), asked by itself the same way: what a character's version in a film or a
        // series is of ([WikidataVersions])
        val basedOn =
            itemsOf("SELECT ?c ?original WHERE { $entries ?c wdt:P144 ?original . }", "original") { HashSet() }
        // Asked in English too, whatever the user's languages: of two items of one character, the real name is told
        // by its label made of its given and family names, English the language most items are named in
        val byCharacter = names(entries, (languages + ENGLISH).distinct())
        val stated = client.statements(entries, properties)
        val realNames = WikidataRealNames(client)
        val same = realNames.sameAs(entries)
        val personal = realNames.personalNames(entries, asked((languages + ENGLISH).distinct()))
        val versionOf =
            WikidataVersions(client)
                .of(
                    basedOn,
                    classes,
                    byCharacter.mapValues { (_, n) -> n.labels.values.mapTo(HashSet()) { it.lowercase() } },
                    byCharacter.mapValues { (_, n) ->
                        (n.labels.values + n.aliases.map { it.second }).mapTo(HashSet()) { it.lowercase() }
                    },
                    asked((languages + ENGLISH).distinct()),
                )
        return byCharacter
            .map { (character, n) ->
                UniverseCharacter(
                    character,
                    n.labels.inLanguages(languages),
                    n.aliases.groupBy({ it.first }, { it.second }).aliasesIn(languages),
                    n.descriptions.inLanguages(languages),
                    "$PAGE$character",
                    languages,
                    classes[character].orEmpty(),
                    sexes[character]?.let(::sexOf),
                    stated[character].orEmpty(),
                    same[character].orEmpty().sorted(),
                    WikidataRealNames.realName(
                        n.labels,
                        classes[character].orEmpty(),
                        personal[character],
                    ),
                    listOfNotNull(versionOf[character]),
                )
            }
            .filter { it.names.isNotEmpty() }
    }

    /**
     * The entries of the universe [id]: whatever is said to be in it or in any of its parts. The parts of the universe
     * are walked once as its own statements are (P1434 "takes place in fictional universe" too: a character only of a
     * work set in the universe is one of its characters), then its entries once from them; every later query is given
     * the entries as a list. A walk repeated in each query makes the service walk it each time, and a universe with
     * hundreds of works set in it then runs out of time.
     *
     * An entry says itself it is of a part — present in it (P1441), from it (P1080), of its franchise (P8345) — or a
     * member of the universe itself (P463, every statement but a deprecated one: a band's members, the former ones too;
     * the members of a part are not, the countries of a union of the universe's planets among them), or a part lists it
     * among its characters (P674). One a part lists that says itself it is of other works alone is a guest of that
     * part, no character of the universe ([guests]): Jean Grey of Marvel listed by the crossover "Star Trek/X-Men", set
     * in the universe of Star Trek and in Marvel's alike.
     */
    private fun entriesOf(id: String): List<String> {
        val parts = client.partsOf(id)
        val partList = parts.joinToString(" ") { "wd:$it" }
        // One query of three subqueries, each evaluated by itself and telling its way: the parts listing their
        // characters, asked by themselves, make the service walk every statement of P674 past its minute
        val ways =
            client
                .sparql(
                    """
                SELECT DISTINCT ?c ?way WHERE {
                  { SELECT DISTINCT ?c ("$SAID" AS ?way) WHERE {
                      VALUES ?part { $partList } ?c (wdt:P1441|wdt:P1080|wdt:P8345) ?part . } }
                  UNION
                  { SELECT DISTINCT ?c ("$LISTED" AS ?way) WHERE { VALUES ?part { $partList } ?part wdt:P674 ?c . } }
                  UNION
                  { SELECT DISTINCT ?c ("$MEMBER" AS ?way) WHERE {
                      ?c p:P463 ?member . ?member ps:P463 wd:$id ; wikibase:rank ?rank .
                      FILTER(?rank != wikibase:DeprecatedRank) } }
                }
                """
                        .trimIndent()
                )
                .map { idOf(it["c"]) to it["way"]?.value }
                .filter { (c, _) -> ITEM.matches(c) }
        val said = ways.filter { (_, way) -> way != LISTED }.map { it.first }.distinct()
        val listed = ways.filter { (_, way) -> way == LISTED }.map { it.first }.distinct()
        val guests = guests(listed - said.toSet(), parts.toSet())
        return (said + listed).distinct().filter { it !in guests }
    }

    /**
     * Of the entries [listed] by the parts of a universe alone, those that say themselves they are of works or
     * universes (P1441, P1080, P8345) none of which is among its [parts]: guests from elsewhere. One that says nothing
     * of where it is from is the universe's.
     */
    private fun guests(listed: List<String>, parts: Set<String>): Set<String> {
        if (listed.isEmpty()) return emptySet()
        val homes =
            itemsOf(
                "SELECT ?c ?home WHERE { VALUES ?c { ${listed.joinToString(" ") { "wd:$it" }} } " +
                    "?c (wdt:P1441|wdt:P1080|wdt:P8345) ?home . }",
                "home",
            ) {
                HashSet()
            }
        return homes.filterValues { it.none(parts::contains) }.keys
    }

    /**
     * The items the [query] answers for each entry `?c` in its column [column] — its classes, its sexes, what it is
     * based on, where it is from — gathered into a collection [empty] makes.
     */
    private fun <C : MutableCollection<String>> itemsOf(query: String, column: String, empty: () -> C): Map<String, C> {
        val out = HashMap<String, C>()
        client.sparql(query).forEach { row ->
            val item = idOf(row[column])
            if (ITEM.matches(item)) out.getOrPut(idOf(row["c"]), empty) += item
        }
        return out
    }

    /**
     * The labels, the aliases and the descriptions of the entries [entries] in [languages] and of every one, by entry.
     */
    private fun names(entries: String, languages: List<String>): Map<String, Names> {
        val langs = asked(languages).joinToString(",") { "\"$it\"" }
        val query =
            """
            SELECT ?c ?kind ?text WHERE {
              $entries
              { ?c rdfs:label ?text . BIND("label" AS ?kind) }
              UNION { ?c skos:altLabel ?text . BIND("alias" AS ?kind) }
              UNION { ?c schema:description ?text . BIND("description" AS ?kind) }
              FILTER(LANG(?text) IN ($langs))
            }
        """
                .trimIndent()
        val byCharacter = LinkedHashMap<String, Names>()
        client.sparql(query).forEach { row ->
            val character = idOf(row["c"])
            val text = row["text"]
            val lang = text?.xmlLang.orEmpty()
            val value = text?.value.orEmpty()
            val names = byCharacter.getOrPut(character) { Names() }
            when (row["kind"]?.value) {
                "label" -> names.labels[lang] = value
                "alias" -> names.aliases += lang to value
                "description" -> names.descriptions[lang] = value
            }
        }
        return byCharacter
    }

    /** The names of an entry as the query service answers them. */
    private class Names(
        val labels: MutableMap<String, String> = HashMap(),
        val aliases: MutableList<Pair<String, String>> = ArrayList(),
        val descriptions: MutableMap<String, String> = HashMap(),
    )

    private companion object {
        private const val PAGE = "https://www.wikidata.org/wiki/"

        /** The language most items are named in: the labels are asked in it too, whatever the user's. */
        private const val ENGLISH = "en"
        private val ITEM = Regex("Q\\d+")

        /** How an entry is of the universe: of a part it says itself of (P1441, P1080, P8345). */
        private const val SAID = "said"

        /** How an entry is of the universe: listed among the characters of a part (P674). */
        private const val LISTED = "listed"

        /** How an entry is of the universe: a member of it (P463), as of a band. */
        private const val MEMBER = "member"

        /** The values of P21 that say male or female: of a person, and of an organism. */
        private val SEXES =
            mapOf(
                "Q6581097" to CharacterSex.MALE,
                "Q44148" to CharacterSex.MALE,
                "Q6581072" to CharacterSex.FEMALE,
                "Q43445" to CharacterSex.FEMALE,
            )

        /** One sex of the values of P21: male or female when that is all they say, anything else otherwise. */
        private fun sexOf(values: Set<String>): CharacterSex {
            val read = values.map { SEXES[it] ?: CharacterSex.OTHER }.toSet()
            return read.singleOrNull() ?: CharacterSex.OTHER
        }
    }
}
