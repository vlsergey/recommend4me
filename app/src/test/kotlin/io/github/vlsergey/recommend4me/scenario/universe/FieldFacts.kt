package io.github.vlsergey.recommend4me.scenario.universe

import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo.Corrected
import io.github.vlsergey.recommend4me.scenario.universe.WorkFieldSteps.Field
import io.github.vlsergey.recommend4me.scenario.universe.WorkFieldSteps.Value
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * WHAT A ROW OF THE FIELD OF A WORK SAYS ([WorkFieldSteps]), by the thing it names:
 * - of the values exactly, by commas — "given" (shown, not offered), "given by the model", "shown, not crossed out",
 *   "shown, not by the model", "offered" by "…", "drafted" of the site's words by the dictionary, "answered" the work
 *   has (added or confirmed), "answered, the work has not" (crossed out), "given or offered, not both";
 * - of every value named — "shown", "not shown", "shown or offered", "neither shown nor offered", "offered of no
 *   chance", "not likely", "shown or offered first", "shown or offered, else shown of the characters", "answered not
 *   clear" and "not answered not clear" (as its card to mark by the value says);
 * - of the field — "site says" (the words of the sites above it), "all named" (yes, no, none), "offered in order" (the
 *   likeliest first, then those of no chance), "offered, every one of no chance" (some);
 * - of one value — "name of <value>", "name key of <value>" ("none" of a value shown by its name), "merged into it of
 *   <value>" (the names of the characters merged into a character, by commas; "none"), "offered by its names, unless a
 *   main one" ("<value>: <names>"), "given or offered, if the model gives it the universe <universe>" ("a character of
 *   <catalogue>"), "shown or offered, every pair of the main and the original characters" (a pair among them).
 */
class FieldFacts(private val steps: WorkFieldSteps) {
    fun check(field: Field, what: String, values: String) {
        val tokens = values.split(", ").filter { it.isNotEmpty() && it != NONE }
        val exact = exact[what]
        val each = each[what]
        val one = one[what]
        when {
            exact != null -> sameValues(tokens, exact(field), "$what of ${field.shown}")
            each != null -> tokens.forEach { assertTrue(each(field, it), "$what: $it of ${field.shown}") }
            one != null -> assertEquals(values, one(field), what)
            else -> checkOne(field, what, values)
        }
    }

    private fun sameValues(tokens: List<String>, values: List<Value>, what: String) {
        val shown = values.map { "${it.key} (${it.name})" }
        assertEquals(tokens.size, values.size, "$what: $shown")
        assertTrue(tokens.all { t -> values.any { steps.matches(t, it.key, it.name) } }, "$what: $shown")
    }

    private fun named(values: List<FacetValueInfo>) = values.map { Value(it.key, it.name) }

    private val exact: Map<String, (Field) -> List<Value>> =
        mapOf(
            "given" to { f -> named(f.shown.filter { it.offered != true }) },
            "given by the model" to { f -> named(f.shown.filter { it.inferred == true && it.offered != true }) },
            "shown, not crossed out" to
                { f ->
                    named(f.shown.filter { it.corrected != Corrected.REMOVED })
                },
            "shown, not by the model" to { f -> named(f.shown.filter { it.inferred != true }) },
            "offered" to { f -> f.more.map { Value(it.key, it.name) } },
            "drafted" to { f -> named(f.shown.filter { it.draftedFrom != null }) },
            "answered" to { f -> named(f.shown.filter { it.corrected in HAS }) },
            "answered, the work has not" to { f -> named(f.shown.filter { it.corrected == Corrected.REMOVED }) },
            "given or offered, not both" to ::givenOrOffered,
        )

    private fun givenOrOffered(f: Field): List<Value> {
        val given = f.shown.filter { it.offered != true }.map { it.key }
        assertTrue(f.more.none { it.key in given }, "offered ${f.more}, given $given")
        return named(f.shown.filter { it.offered != true }) + f.more.map { Value(it.key, it.name) }
    }

    private val each: Map<String, (Field, String) -> Boolean> =
        mapOf(
            "shown" to { f, t -> f.shows(t) },
            "not shown" to { f, t -> !f.shows(t) },
            "shown or offered" to { f, t -> f.shows(t) || f.offers(t) },
            "neither shown nor offered" to { f, t -> !f.shows(t) && !f.offers(t) },
            "offered of no chance" to { f, t -> f.more.any { steps.matches(t, it.key, it.name) && it.chance == null } },
            "not likely" to { f, t -> f.shown.none { steps.matches(t, it.key, it.name) && it.likely == true } },
            "answered not clear" to { f, t -> f.unclear(t) },
            "not answered not clear" to { f, t -> !f.unclear(t) },
            "shown or offered first" to
                { f, t ->
                    f.shows(t) || f.more.firstOrNull()?.let { steps.matches(t, it.key, it.name) } == true
                },
            "shown or offered, else shown of the characters" to
                { f, t ->
                    f.shows(t) || f.offers(t) || f.of(UniverseFacets.CHARACTERS).shows(t)
                },
        )

    private val one: Map<String, (Field) -> String> =
        mapOf(
            "site says" to
                { f ->
                    f.field?.said.orEmpty().flatMap { it.words }.joinToString(", ") { it.name }.ifEmpty { NONE }
                },
            "all named" to
                { f ->
                    when (f.field?.complete) {
                        true -> "yes"
                        false -> "no"
                        null -> NONE
                    }
                },
            "offered in order" to ::inOrder,
            "offered, every one of no chance" to
                { f ->
                    if (f.more.isNotEmpty() && f.more.all { it.chance == null }) "some" else "${f.more}"
                },
        )

    /** The likeliest first; after them those the model has no chance of. */
    private fun inOrder(f: Field): String {
        val chances = f.more.map { it.chance }
        val ordered =
            chances.dropWhile { it != null }.all { it == null } &&
                chances.filterNotNull().zipWithNext().all { (a, b) -> a >= b }
        return if (ordered) "the likeliest first, then those of no chance" else "$chances"
    }

    private fun checkOne(field: Field, what: String, values: String) {
        val of = OF.matchEntire(what)
        val ifGiven = IF_GIVEN.matchEntire(what)
        when {
            of != null -> {
                val (property, token) = of.destructured
                val value =
                    field.shown.singleOrNull { steps.matches(token, it.key, it.name) }
                        ?: error("no one value $token among ${field.shown.map { "${it.key} (${it.name})" }}")
                val shown =
                    when (property) {
                        "name" -> value.name
                        "name key" -> value.nameKey ?: NONE
                        else -> value.merged.orEmpty().joinToString(", ") { it.name }.ifEmpty { NONE }
                    }
                assertEquals(values, shown, what)
            }
            ifGiven != null -> ifGiven(field, ifGiven.groupValues[1], values.removePrefix("a character of "))
            what == "offered by its names, unless a main one" -> byNames(field, values)
            what == "shown or offered, every pair of the main and the original characters" -> pairs(field, values)
            else -> error("no thing \"$what\" of a field")
        }
    }

    /** A universe the model gives a work, more likely than not, lets it have the universe's characters. */
    private fun ifGiven(field: Field, universe: String, catalogue: String) {
        val value = steps.universeOf(universe)
        if (field.of(UniverseFacets.UNIVERSE).shown.none { it.key == value && it.inferred == true }) return
        val chosen = (field.shown.map { it.key } + field.more.map { it.key }).map { steps.refOf(field.facet!!, it) }
        assertTrue(chosen.any { it.startsWith("$catalogue:") }, "characters of ${field.work} $chosen")
    }

    /** Offered with every name it goes by, the shown one first — unless given as a main one. */
    private fun byNames(field: Field, values: String) {
        val (ref, names) = values.split(": ", limit = 2)
        val key = steps.keyOf(ref)
        val offered = field.more.firstOrNull { it.key == key }
        if (offered != null) assertEquals(names.split(", "), offered.names)
        else assertTrue(field.of(UniverseFacets.CHARACTERS).shows(key), "$key given as a main one")
    }

    /** A pair of characters added after the fitting too: the model has no chance of it, offered all the same. */
    private fun pairs(field: Field, among: String) {
        val had =
            field
                .of(UniverseFacets.CHARACTERS)
                .shown
                .filter { it.offered != true && it.corrected != Corrected.REMOVED }
                .map { it.key }
        val mains = (had + UniverseFacet.ORIGINAL_CHARACTERS.keys).distinct().sorted()
        val pairs = mains.flatMapIndexed { k, a -> mains.drop(k + 1).map { b -> UniverseFacet.pairing(a, b) } }.toSet()
        assertTrue(steps.keyOf(among) in pairs, "pairs $pairs")
        val pairings = field.shown.map { it.key } + field.more.map { it.key }
        assertTrue(pairings.containsAll(pairs), "pairings $pairings, pairs $pairs")
    }

    private companion object {
        const val NONE = "none"

        /** The marks of a value the user said the work has. */
        val HAS = setOf(Corrected.ADDED, Corrected.CONFIRMED)
        val OF = Regex("(name|name key|merged into it) of (.+)")
        val IF_GIVEN = Regex("given or offered, if the model gives it the universe (.+)")
    }
}
