package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.character.CharacterMains
import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKinds
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE USER'S ANSWERS FOUND BY THE VALUES AND THE FACETS THEY ARE ON, as the items of the [source] see them: by the
 * index of the answers' facets and values, then the source's items of their works — never every answer of the source. A
 * row is read as a value of its facet's kind ([kinds]): one whose key is no value of it — of a facet of tags, no number
 * — is no answer, skipped.
 */
class ValueAnswers(private val db: DSLContext, private val source: String, private val kinds: ValueKinds) {
    /** The characters merged into others: an answer on one read as one on its main one ([CharacterMains]). */
    private val merging = CharacterMerging(db)

    /**
     * The answers of every item of the source on the values [keys] of the [facet]: what holds those values — those on a
     * character merged into one of them read as on it, as the work's card reads them ([CharacterMains]), a character
     * merged into another holding none —; [named] alone, those that name a value the user made up.
     */
    fun facetsWith(facet: String, keys: Collection<ValueKey>, named: Boolean = false): List<FacetCorrection> {
        // Every value read as one of those asked: of a character merged into another, nothing — it reads as that one
        val wanted = keys.toSet()
        val mains = CharacterMains.of(merging, keys)
        val asked = mains.asked(merging, keys.filter { mains.key(it) == it }).map { it.text }
        if (asked.isEmpty()) return emptyList()
        // By the index of the values asked whole: of the facet and a list of keys, H2 walks every answer on the facet
        return answersWhere(
                WholeKeys.of(WORK_FACET_CORRECTION.FACET, WORK_FACET_CORRECTION.VALUE_KEY, facet, asked)
                    .and(if (named) WORK_FACET_CORRECTION.NAME.isNotNull else DSL.noCondition())
            )
            .filter { it.key in wanted }
    }

    /**
     * The answers of every item of the source on the [facet], by the index of the values: the user's answers, by hand,
     * of one facet — never every answer of the source —, those on a character merged into another read as on it.
     */
    fun ofFacet(facet: String): List<FacetCorrection> = answersWhere(WORK_FACET_CORRECTION.FACET.eq(facet))

    /** The values of the [facet] the user made up — named by an answer — named holding [query], any case. */
    fun keysNamedHolding(facet: String, query: String): Set<ValueKey> =
        db.selectDistinct(WORK_FACET_CORRECTION.VALUE_KEY)
            .from(WORK_FACET_CORRECTION)
            .where(WORK_FACET_CORRECTION.FACET.eq(facet), WORK_FACET_CORRECTION.NAME.containsIgnoreCase(query))
            .fetch { it.value1()!! }
            .mapNotNullTo(HashSet()) { kinds.read(facet, it) }

    private fun answersWhere(condition: Condition): List<FacetCorrection> {
        val f = WORK_FACET_CORRECTION
        // The answers by the index of the values, then the source's items of their works: joined in one query, every
        // item of the source was walked to find them
        val answers =
            db.select(f.WORK, f.FACET, f.VALUE_KEY, f.ADDED, f.NAME, f.SAID_BY, f.CORRECTED_AT)
                .from(f)
                .where(condition)
                .fetch()
                .mapNotNull { a -> kinds.read(a.value2()!!, a.value3()!!)?.let { a to it } }
        if (answers.isEmpty()) return emptyList()
        // By the index of the works alone: with the source beside it, H2 walks the source's items ([SourceItems])
        val items =
            db.select(SITE_WORK.NORMALIZED, SITE_WORK.ITEM, SITE_WORK.SOURCE)
                .from(SITE_WORK)
                .where(SITE_WORK.NORMALIZED.oneOf(answers.map { it.first.value1() }.toSet()))
                .fetch()
                .filter { it.value3() == source }
                .groupBy({ it.value1() }, { it.value2() })
        val read = answers.flatMap { (a, key) ->
            items[a.value1()].orEmpty().map { item ->
                FacetCorrection(item!!, a.value2()!!, key, a.value4()!!, a.value5(), a.value6()) to a.value7()!!
            }
        }
        return CharacterMains.of(merging, read.map { it.first.key })
            .newest(read, { it.first.key }, { it.first.itemId to it.first.facet }, { it.second }) { (c, at), key ->
                c.copy(key = key) to at
            }
            .map { it.first }
    }
}
