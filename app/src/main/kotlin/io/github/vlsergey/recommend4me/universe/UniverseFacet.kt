package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * The facets the application gives every work of a content type with universes ([UniverseFacets]). Their values are
 * kept as the user's corrections of the work's source — the site has none — and worked out by the model, as any
 * facet's:
 *
 * - the kind — fan fiction, realism, an alternative history, an original work — is the site's when it says, suggested
 *   otherwise;
 * - the universes are worked out of every universe of the dictionary for a work that is not known to have none, and
 *   given to it: the work's characters are chosen within them;
 * - the main characters are worked out of the characters of the work's universes and the original characters, the
 *   secondary ones the same way, the pairings of pairs of the work's main characters — given to the work at once. A
 *   character is a work's main one or its secondary one, never both ([leftOut]).
 *
 * All five are of the application's layer over the source: the user corrects them. Their definitions in a source's
 * schema: [UniverseFacetDefs].
 */
object UniverseFacet {
    const val KEY = UniverseFacets.UNIVERSE

    /** The original female character, a normalized character of every dictionary. */
    const val ORIGINAL_FEMALE = 1L

    /** The original male character, a normalized character of every dictionary. */
    const val ORIGINAL_MALE = 2L

    /** The values of the kind of a work, with their names as the model and the search read them. */
    val KINDS = UniverseFacets.KIND_FACET.values!!.associate { it.key to it.modelName }

    /**
     * The source's facet of the site's fandoms, the works' universes told by them ([FandomSites]); null when it has
     * none.
     */
    fun fandomFacet(schema: SourceSchema): String? =
        schema.facets.firstOrNull { it.standard === UniverseFacets.FANDOM_FACET }?.key

    /** The value of a universe or a character of a catalogue: "wikidata:Q8337". */
    fun valueOf(catalogue: String, id: String) = "$catalogue:$id"

    /** The catalogue and the id of a value; null when it is not one. */
    fun parse(value: String): Pair<String, String>? =
        value.indexOf(':').takeIf { it > 0 }?.let { value.substring(0, it) to value.substring(it + 1) }

    /**
     * The original characters of a work, of no universe — the normalized characters 1 and 2, the entries "oc"/"female"
     * and "oc"/"male" of every dictionary (V85) —: the values every work may have besides its universes' characters,
     * with their names as the model and the search read them — one language, whatever the user reads; the user is shown
     * them by their keys ([originalCharacterKey]).
     */
    val ORIGINAL_CHARACTERS =
        mapOf(
            ORIGINAL_FEMALE.toString() to "ОЖП (оригинальный женский персонаж)",
            ORIGINAL_MALE.toString() to "ОМП (оригинальный мужской персонаж)",
        )

    /** The words of the original characters' names, by their numbers. */
    private val ORIGINAL_WORDS = mapOf(ORIGINAL_FEMALE to "oc-female", ORIGINAL_MALE to "oc-male")

    /**
     * The key of the name of an original character (1 — "standard:character.oc-female"); null of any other character. A
     * normalized character alone: a site's own value of the same digits is no character of the application's.
     */
    fun originalCharacterKey(character: ValueKey.Character): String? =
        ORIGINAL_WORDS[character.character]?.let { I18nKeys.qualified(I18nKeys.STANDARD, "character.$it") }

    /** The two facets of a work's characters: a character is in one of them, never in both. */
    val CHARACTER_FACETS = listOf(UniverseFacets.CHARACTERS, UniverseFacets.SECONDARY_CHARACTERS)

    /** The other facet of a work's characters; null for any other facet. */
    fun otherCharacters(facet: String): String? =
        when (facet) {
            UniverseFacets.CHARACTERS -> UniverseFacets.SECONDARY_CHARACTERS
            UniverseFacets.SECONDARY_CHARACTERS -> UniverseFacets.CHARACTERS
            else -> null
        }

    /**
     * The characters left out of the [facet] of a work — not given, not offered, not shown even crossed out — for they
     * are in its other facet of characters:
     * - of the secondary ones, every main one except those explicitly confirmed as secondary alone;
     * - of the main ones, every one the user said is secondary and not main. The model's word alone yields to the
     *   user's; of the model's word alone the main characters, worked out first, come first. The original characters
     *   are many persons: never left out.
     *
     * [has] gives what the work has of a facet — the site's and the model's with the user's answers on top; [said] what
     * the user said it has.
     */
    fun leftOut(facet: String, has: (String) -> Collection<String>, said: (String) -> Collection<String>): Set<String> =
        when (facet) {
            UniverseFacets.SECONDARY_CHARACTERS -> has(UniverseFacets.CHARACTERS).toSet() - secondaryOnly(said)
            UniverseFacets.CHARACTERS -> secondaryOnly(said)
            else -> emptySet()
        } - ORIGINAL_CHARACTERS.keys

    private fun secondaryOnly(said: (String) -> Collection<String>): Set<String> =
        said(UniverseFacets.SECONDARY_CHARACTERS).toSet() - said(UniverseFacets.CHARACTERS).toSet()

    /** The sexes of the original characters. */
    val ORIGINAL_SEXES =
        mapOf(ORIGINAL_FEMALE.toString() to CharacterSex.FEMALE, ORIGINAL_MALE.toString() to CharacterSex.MALE)

    /** The sex of every character of the dictionary of a type, and of the original characters: value to sex. */
    fun sexes(
        reads: WholeReads,
        universes: UniverseRepository,
        read: CharactersRead,
    ): Map<String, CharacterSex> {
        val out = HashMap<String, CharacterSex>(ORIGINAL_SEXES)
        read.every(reads)
        universes.entryKeys(reads).forEach { u ->
            read.of(u).forEach { e -> e.character.sex?.let { out[e.value!!] = it } }
        }
        return out
    }

    /**
     * The sexes of a pairing's two characters, in the order of [CharacterSex]; null when the value is no pairing or a
     * sex is not known.
     */
    fun sexesOf(pairing: String, sexes: Map<String, CharacterSex>): Pair<CharacterSex, CharacterSex>? {
        val (x, y) = members(pairing)?.let { (a, b) -> sexes[a] to sexes[b] } ?: return null
        return when {
            x == null || y == null -> null
            x <= y -> x to y
            else -> y to x
        }
    }

    /** A pairing of the two characters [a] and [b] (their numbers written out): one whatever their order. */
    fun pairing(a: String, b: String): String = UniverseFacets.pairing(a.toLong(), b.toLong())

    /** The two characters of a pairing ("12|34"), their numbers written out; null when the value is not one. */
    fun members(pairing: String): Pair<String, String>? =
        ValueKey.Pairing.read(pairing)?.pairing?.let { (a, b) -> a.toString() to b.toString() }
}
