package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.character.CharacterMains
import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKinds
import org.jooq.DSLContext

/**
 * THE ANSWERS OF A WORK READ AS A CHARACTER'S THOUGH GIVEN ON ANOTHER: on a character merged into it, on a pairing of
 * one ([CharacterMains]). The user's new word on the character — given or taken back — is the work's, shown as it is
 * given: these give way to it, so its taking back leaves none behind.
 */
internal class MergedAnswers(
    private val db: DSLContext,
    private val kinds: ValueKinds,
    private val merging: CharacterMerging,
) {
    /**
     * Of the [work], the values of the [facet] answered on that are read as the character or the pairing [value] though
     * not it; none of a value of another kind.
     */
    fun of(work: Long, facet: String, value: ValueKey): List<ValueKey> {
        val f = WORK_FACET_CORRECTION
        val keys =
            if (value.character == null && value.pairing == null) emptyList()
            else
                db.select(f.VALUE_KEY)
                    .from(f)
                    .where(f.WORK.eq(work), f.FACET.eq(facet))
                    .fetch { it.value1()!! }
                    .mapNotNull {
                        kinds.read(facet, it)
                    }
        val mains = CharacterMains.of(merging, keys)
        return keys.filter { it != value && mains.key(it) == value }
    }
}
