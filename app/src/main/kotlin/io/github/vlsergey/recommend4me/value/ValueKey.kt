package io.github.vlsergey.recommend4me.value

import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceSchema

/**
 * THE KEY OF A VALUE OF A FACET AS THE APPLICATION HOLDS IT (owner, 2026-12-10: the tags are numbers inside the facet
 * engine too): of a facet of tags the tag's number ([Tag]), of any other facet its word ([Word]) — what a facet's
 * values are is told by its definition ([ValueKind.of]). A value is written out as a string ([text]) at three places
 * alone: the generic API of the suggesters (the task's keys and the keys of a model kept), the rows of the databases
 * keeping it and the generic `key` of the application's API; a string read there is made a key again by its facet's
 * kind ([ValueKind.read]).
 */
sealed interface ValueKey {
    /** The value written out: the key of a suggester, of a row of a database, of the API's generic field. */
    val text: String

    /** The tag this value is, by its number; none of a value of another kind. */
    val tag: Long?
        get() = null

    /** A tag of a facet of tags, by its number. */
    data class Tag(val id: Long) : ValueKey {
        override val text: String
            get() = id.toString()

        override val tag: Long
            get() = id

        override fun toString() = text
    }

    /** A value of any other facet, by its word: the site's, or the layer's. */
    data class Word(val key: String) : ValueKey {
        override val text: String
            get() = key

        override fun toString() = text
    }
}

/** What the values of a facet are ([ValueKey]): told by the facet's definition, never by who declared it. */
enum class ValueKind {
    /** A facet of the layer learnt from the sites' tags by their names: its values are tags, by their numbers. */
    TAG {
        override fun read(text: String): ValueKey? = text.toLongOrNull()?.let(ValueKey::Tag)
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
        /** What the values of the facet [def] are. */
        fun of(def: FacetDef): ValueKind = if (def.editable && def.examplesFrom != null) TAG else WORD
    }
}

/** What the values of every facet of a source's [schema] are, by the facet's key ([ValueKind.of]). */
class ValueKinds(schema: SourceSchema) {
    private val kinds: Map<String, ValueKind> = schema.facets.associate { it.key to ValueKind.of(it) }

    /** The facets whose values are tags. */
    val tagFacets: Set<String> = kinds.filterValues { it == ValueKind.TAG }.keys

    /** What the values of the [facet] are; of a facet the source has not, words. */
    fun of(facet: String): ValueKind = kinds[facet] ?: ValueKind.WORD

    /** The value of the [facet] written out as [text]; null of a text that is no value of the facet's kind. */
    fun read(facet: String, text: String): ValueKey? = of(facet).read(text)

    /**
     * The values of a work's facets as a site or a row keeps them ([values]: facet to their texts), as keys of their
     * facets' kinds; a text that is no value of its facet's kind left out.
     */
    fun keysOf(values: Map<String, List<String>>): Map<String, List<ValueKey>> =
        if (values.isEmpty()) emptyMap() else values.mapValues { (facet, texts) -> of(facet).readAll(texts) }
}
