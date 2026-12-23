package io.github.vlsergey.recommend4me.draft

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.DICTIONARY_DATE
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.value.ValueKind
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * The last change of each dictionary, kept even after the journal of individual values ([DictionaryChanges]) has been
 * pruned. A site's tag bindings belong to its content type. Universes and their characters are shared.
 */
class DictionaryDates(private val db: DSLContext) {
    fun tagsChanged(type: String, at: Instant) = changed(tags(type), at)

    fun universesChanged(at: Instant) = changed(UNIVERSES, at)

    fun charactersChanged(at: Instant) = changed(CHARACTERS, at)

    private fun changed(dictionary: String, at: Instant) {
        val d = DICTIONARY_DATE
        db.insertInto(d)
            .set(d.DICTIONARY, dictionary)
            .set(d.CHANGED_AT, at)
            .onDuplicateKeyUpdate()
            .set(d.CHANGED_AT, DSL.greatest(d.CHANGED_AT, DSL.inline(at)))
            .execute()
    }

    /** Read once, before any of a type's vocabularies. */
    fun of(type: String): DictionaryInputs {
        val d = DICTIONARY_DATE
        val dates =
            db.select(d.DICTIONARY, d.CHANGED_AT)
                .from(d)
                .where(d.DICTIONARY.oneOf(listOf(tags(type), UNIVERSES, CHARACTERS)))
                .fetchMap(d.DICTIONARY, d.CHANGED_AT)
        return DictionaryInputs(dates[tags(type)], dates[UNIVERSES], dates[CHARACTERS])
    }

    private companion object {
        const val UNIVERSES = "universes"
        const val CHARACTERS = "characters"

        fun tags(type: String) = "tags:$type"
    }
}

/** Which dictionary supplies the values of a field. A character or a pair also depends on universe membership. */
class DictionaryInputs(private val tags: Instant?, private val universes: Instant?, characters: Instant?) {
    private val cast = listOfNotNull(universes, characters).maxOrNull()

    fun changedAt(kind: ValueKind): Instant? =
        when (kind) {
            ValueKind.TAG -> tags
            ValueKind.UNIVERSE -> universes
            ValueKind.CHARACTER,
            ValueKind.PAIRING -> cast
            ValueKind.WORD -> null
        }
}
