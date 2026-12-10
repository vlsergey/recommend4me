package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import io.github.vlsergey.recommend4me.universe.CharacterMains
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
    /**
     * The answers of every item of the source on the values [keys] of the [facet]: what holds those values; [named]
     * alone, those that name a value the user made up.
     */
    fun facetsWith(facet: String, keys: Collection<ValueKey>, named: Boolean = false): List<FacetCorrection> {
        val texts = keys.map { it.text }
        // Of a character, the answers given on the entries merged into it as well: they count as it (#158)
        val standing = mains.standingFor(facet, texts)
        val asked = texts + standing.values.flatten()
        // By the index of the values asked whole: of the facet and a list of keys, H2 walks every answer on the facet
        return counted(
            answersWhere(
                WholeKeys.of(WORK_FACET_CORRECTION.FACET, WORK_FACET_CORRECTION.VALUE_KEY, facet, asked.distinct())
                    .and(if (named) WORK_FACET_CORRECTION.NAME.isNotNull else DSL.noCondition())
            )
        )
    }

    /**
     * The answers of every item of the source on the [facet], by the index of the values: the user's answers, by hand,
     * of one facet — never every answer of the source.
     */
    fun ofFacet(facet: String): List<FacetCorrection> = counted(answersWhere(WORK_FACET_CORRECTION.FACET.eq(facet)))

    /**
     * The [answers] as the values they count as: of a character of an entry merged into another, or a pairing of one,
     * as that one ([CharacterMains]), the value given on kept.
     */
    private fun counted(answers: List<FacetCorrection>): List<FacetCorrection> = countedAsMains(mains, kinds, answers)

    /** The character an entry merged into another is, as the answers are read. */
    private val mains = CharacterMains(db)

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
            db.select(f.WORK, f.FACET, f.VALUE_KEY, f.ADDED, f.NAME, f.SAID_BY)
                .from(f)
                .where(condition)
                .fetch()
                .mapNotNull { a -> kinds.read(a.value2()!!, a.value3()!!)?.let { a to it } }
        if (answers.isEmpty()) return emptyList()
        // By the index of the works alone: with the source beside it, H2 walks the source's items ([SourceItems])
        val items =
            db.select(SITE_WORK.NORMALIZED, SITE_WORK.ITEM, SITE_WORK.SOURCE)
                .from(SITE_WORK)
                .where(SITE_WORK.NORMALIZED.`in`(answers.map { it.first.value1() }.toSet()))
                .fetch()
                .filter { it.value3() == source }
                .groupBy({ it.value1() }, { it.value2() })
        return answers.flatMap { (a, key) ->
            items[a.value1()].orEmpty().map { item ->
                FacetCorrection(item!!, a.value2()!!, key, a.value4()!!, a.value5(), a.value6())
            }
        }
    }
}

/**
 * The [answers] as they count ([CharacterMains]): of a character of an entry merged into another, or a pairing of one,
 * the answer on the value it is — the database's words of the characters read as values of their facets ([kinds]) —,
 * the value given on kept ([FacetCorrection.stored]); every other as it is.
 */
internal fun countedAsMains(
    mains: CharacterMains,
    kinds: ValueKinds,
    answers: List<FacetCorrection>,
): List<FacetCorrection> {
    val byFacet =
        answers.groupBy({ it.facet }, { it.key.text }).mapValues { (facet, keys) ->
            mains.of(facet, keys).mapValues { kinds.read(facet, it.value) }
        }
    return answers.map { a -> byFacet[a.facet]?.get(a.key.text)?.let { a.copy(key = it, stored = a.key) } ?: a }
}
