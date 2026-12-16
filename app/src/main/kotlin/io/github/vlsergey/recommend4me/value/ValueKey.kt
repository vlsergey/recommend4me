package io.github.vlsergey.recommend4me.value

import io.github.vlsergey.recommend4me.api.model.CharacterValueRef
import io.github.vlsergey.recommend4me.api.model.FoundValueRef
import io.github.vlsergey.recommend4me.api.model.PairingValueRef
import io.github.vlsergey.recommend4me.api.model.TagValueRef
import io.github.vlsergey.recommend4me.api.model.UniverseValueRef
import io.github.vlsergey.recommend4me.api.model.ValueRef
import io.github.vlsergey.recommend4me.api.model.WordValueRef
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceSchema
import io.github.vlsergey.recommend4me.universe.UniverseFacets

/**
 * THE KEY OF A VALUE OF A FACET AS THE APPLICATION HOLDS IT (owner, 2026-12-10: the tags are numbers inside the facet
 * engine too; "the universes are numbers, normative"; "all in the API and in the models to the ids of the characters"):
 * of a facet of tags the tag's number ([Tag]), of the universes the normalized fandom's number ([Universe]), of the
 * characters the normalized character's ([Character]), of the pairings the two characters' ([Pairing]), of any other
 * facet its word ([Word]) — what a facet's values are is told by its definition ([ValueKind.of]). A value is written
 * out as a string ([text]) at three places alone: the generic API of the suggesters (the task's keys and the keys of a
 * model kept), the rows of the databases keeping it and the generic `key` of the application's API; a string read there
 * is made a key again by its facet's kind ([ValueKind.read]).
 */
sealed interface ValueKey {
    /** The value written out: the key of a suggester, of a row of a database, of the API's generic field. */
    val text: String

    /**
     * What names this value in an answer on it, by what it is (the API's `ValueRef`): every kind tells its own, so a
     * value the application shows carries the one way it is answered on, and the interface chooses no request by which
     * of its numbers happen to be there.
     */
    val ref: ValueRef

    /** The same as a value found to add names it ([FoundValueRef]): every kind of [ref] is one of those too. */
    val found: FoundValueRef
        get() = ref as FoundValueRef

    /** The tag this value is, by its number; none of a value of another kind. */
    val tag: Long?
        get() = null

    /** The universe this value is, by the normalized fandom's number; none of a value of another kind. */
    val universe: Long?
        get() = null

    /** The character this value is, by the normalized character's number; none of a value of another kind. */
    val character: Long?
        get() = null

    /** The two characters of the pairing this value is, by their numbers, the lesser first; none of another kind. */
    val pairing: Pair<Long, Long>?
        get() = null

    /** A tag of a facet of tags, by its number. */
    data class Tag(private val id: Long) : ValueKey {
        override val text: String
            get() = id.toString()

        override val tag: Long
            get() = id

        override val ref: ValueRef
            get() = TagValueRef(tag = id)

        override fun toString() = text
    }

    /** A universe of the works, by the number of its normalized fandom. */
    data class Universe(private val id: Long) : ValueKey {
        override val text: String
            get() = id.toString()

        override val universe: Long
            get() = id

        override val ref: ValueRef
            get() = UniverseValueRef(universe = id)
    }

    /** A character of the works — a main or a secondary one —, by the number of its normalized character. */
    data class Character(private val id: Long) : ValueKey {
        override val text: String
            get() = id.toString()

        override val character: Long
            get() = id

        override val ref: ValueRef
            get() = CharacterValueRef(character = id)
    }

    /**
     * A pairing of two characters by their numbers, one whatever their order: written out "<lesser>|<greater>". An
     * original character may be paired with itself — two original women.
     */
    class Pairing(a: Long, b: Long) : ValueKey {
        override val pairing: Pair<Long, Long> = if (a <= b) a to b else b to a

        override val text: String
            get() = "${pairing.first}$SEPARATOR${pairing.second}"

        override val ref: ValueRef
            get() = PairingValueRef(pairing = pairing.toList())

        override fun equals(other: Any?) = other is Pairing && other.pairing == pairing

        override fun hashCode() = pairing.hashCode()

        companion object {
            /** What parts the two characters of a pairing written out. */
            const val SEPARATOR = '|'

            /** The pairing written out as [text] ("12|34"); null of a text that is none. */
            fun read(text: String): Pairing? {
                val numbers = text.split(SEPARATOR).mapNotNull(String::toLongOrNull)
                // Written out as it is written: two numbers, the lesser first, nothing else
                return if (numbers.size == 2) Pairing(numbers[0], numbers[1]).takeIf { it.text == text } else null
            }
        }
    }

    /** A value of any other facet, by its word: the site's, or the layer's. */
    data class Word(private val key: String) : ValueKey {
        override val text: String
            get() = key

        override val ref: ValueRef
            get() = WordValueRef(key = key)
    }
}

/** What the values of a facet are ([ValueKey]): told by the facet's definition, never by who declared it. */
enum class ValueKind {
    /** A facet of the layer learnt from the sites' tags by their names: its values are tags, by their numbers. */
    TAG {
        override fun read(text: String): ValueKey? = text.toLongOrNull()?.let(ValueKey::Tag)
    },

    /** The universes of the works: its values are normalized fandoms, by their numbers. */
    UNIVERSE {
        override fun read(text: String): ValueKey? = text.toLongOrNull()?.let(ValueKey::Universe)
    },

    /** The main and the secondary characters of the works: its values are normalized characters, by their numbers. */
    CHARACTER {
        override fun read(text: String): ValueKey? =
            text.toLongOrNull()?.takeIf { it.toString() == text }?.let(ValueKey::Character)
    },

    /** The pairings of the works: its values are pairs of normalized characters, by their numbers. */
    PAIRING {
        override fun read(text: String): ValueKey? = ValueKey.Pairing.read(text)
    },

    /** Any other facet: its values are words. */
    WORD {
        override fun read(text: String): ValueKey = ValueKey.Word(text)
    };

    /** The value written out as [text] ([ValueKey.text]); null of a text that is no value of this kind. */
    abstract fun read(text: String): ValueKey?

    /** The values written out as [texts], in their order; a text that is no value of this kind left out. */
    fun readAll(texts: Collection<String>): List<ValueKey> = texts.mapNotNull(::read)

    companion object {
        /** What the values of the facet [def] are: the universes are the application's own facet of the layer. */
        fun of(def: FacetDef): ValueKind =
            when {
                def.key == UniverseFacets.UNIVERSE -> UNIVERSE
                def.key == UniverseFacets.CHARACTERS || def.key == UniverseFacets.SECONDARY_CHARACTERS -> CHARACTER
                def.key == UniverseFacets.PAIRINGS -> PAIRING
                def.editable && def.examplesFrom != null -> TAG
                else -> WORD
            }
    }
}

/** What the values of every facet of a source's [schema] are, by the facet's key ([ValueKind.of]). */
class ValueKinds(schema: SourceSchema) {
    private val kinds: Map<String, ValueKind> = schema.facets.associate { it.key to ValueKind.of(it) }

    /** The facets whose values are tags. */
    val tagFacets: Set<String> = kinds.filterValues { it == ValueKind.TAG }.keys

    /** What the values of the [facet] are; of a facet the source has not, words. */
    fun of(facet: String): ValueKind = kinds[facet] ?: ValueKind.WORD

    /**
     * Whether the [value] is a normative value of the [facet], answered on by its number — a tag of a facet of tags, a
     * universe of the universes, a character, a pairing —; no word of any facet is.
     */
    fun normative(facet: String, value: ValueKey): Boolean =
        of(facet) != ValueKind.WORD && read(facet, value.text) == value

    /** The value of the [facet] written out as [text]; null of a text that is no value of the facet's kind. */
    fun read(facet: String, text: String): ValueKey? = of(facet).read(text)

    /**
     * The values of a work's facets as a site or a row keeps them ([values]: facet to their texts), as keys of their
     * facets' kinds; a text that is no value of its facet's kind left out.
     */
    fun keysOf(values: Map<String, List<String>>): Map<String, List<ValueKey>> =
        if (values.isEmpty()) emptyMap() else values.mapValues { (facet, texts) -> of(facet).readAll(texts) }
}
