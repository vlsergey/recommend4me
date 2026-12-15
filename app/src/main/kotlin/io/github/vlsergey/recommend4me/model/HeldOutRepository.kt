package io.github.vlsergey.recommend4me.model

import io.github.vlsergey.recommend4me.database.SourceItems
import io.github.vlsergey.recommend4me.database.model.tables.references.HELD_OUT
import io.github.vlsergey.recommend4me.database.model.tables.references.HELD_OUT_EXPLAINED
import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * What the model that had not seen a graded work says of it, as kept: no [score] when there were too few works for
 * folds; the [explanation] as JSON.
 */
class Explained(val score: Double?, val gradePlace: Double?, val explanation: String?)

/**
 * WHAT THE MODELS THAT HAD NOT SEEN THE GRADED WORKS SAY OF THEM, in the model database of a content type: the score of
 * every graded item by the cross-validation, and what is worked out of one when a page asks for it.
 */
class HeldOutRepository(private val db: DSLContext) {

    /** What the model that had not seen the graded work says of it, as worked out; null while it is not. */
    fun explained(key: ItemKey): Explained? =
        db.select(HELD_OUT_EXPLAINED.SCORE, HELD_OUT_EXPLAINED.GRADE_PLACE, HELD_OUT_EXPLAINED.EXPLANATION)
            .from(HELD_OUT_EXPLAINED)
            .where(
                HELD_OUT_EXPLAINED.SOURCE.eq(key.source),
                HELD_OUT_EXPLAINED.ITEM_ID.eq(key.id),
                HELD_OUT_EXPLAINED.EXPLAINED_AT.isNotNull,
            )
            .fetchOne { Explained(it.value1(), it.value2(), it.value3()) }

    /** A page asked [at] what the model that had not seen the graded work says of it: it waits to be worked out. */
    fun asked(key: ItemKey, at: Instant) {
        db.insertInto(HELD_OUT_EXPLAINED)
            .set(HELD_OUT_EXPLAINED.SOURCE, key.source)
            .set(HELD_OUT_EXPLAINED.ITEM_ID, key.id)
            .set(HELD_OUT_EXPLAINED.ASKED_AT, at)
            .onDuplicateKeyUpdate()
            .set(HELD_OUT_EXPLAINED.ASKED_AT, at)
            .execute()
    }

    /**
     * Of the [source], the graded item a page asked for since [since] and not worked out after ([asked]), the one asked
     * last; none of none.
     */
    fun waiting(source: String, since: Instant): ItemKey? =
        db.select(HELD_OUT_EXPLAINED.ITEM_ID)
            .from(HELD_OUT_EXPLAINED)
            .where(HELD_OUT_EXPLAINED.SOURCE.eq(source), HELD_OUT_EXPLAINED.EXPLAINING_WAITS.ge(since))
            .orderBy(HELD_OUT_EXPLAINED.EXPLAINING_WAITS.desc())
            .limit(1)
            .fetchOne { ItemKey(source, it.value1()!!) }

    /**
     * Keeps what the model that had not seen the graded work says of it, worked out of what it is made of as it was
     * [at]: its [score], none for a work with too few works for folds.
     */
    fun keepExplained(key: ItemKey, score: Double?, gradePlace: Double?, explanation: String?, at: Instant) {
        db.insertInto(HELD_OUT_EXPLAINED)
            .set(HELD_OUT_EXPLAINED.SOURCE, key.source)
            .set(HELD_OUT_EXPLAINED.ITEM_ID, key.id)
            .set(HELD_OUT_EXPLAINED.SCORE, score)
            .set(HELD_OUT_EXPLAINED.GRADE_PLACE, gradePlace)
            .set(HELD_OUT_EXPLAINED.EXPLANATION, explanation)
            .set(HELD_OUT_EXPLAINED.EXPLAINED_AT, at)
            .onDuplicateKeyUpdate()
            .set(HELD_OUT_EXPLAINED.SCORE, score)
            .set(HELD_OUT_EXPLAINED.GRADE_PLACE, gradePlace)
            .set(HELD_OUT_EXPLAINED.EXPLANATION, explanation)
            .set(HELD_OUT_EXPLAINED.EXPLAINED_AT, at)
            .execute()
    }

    /** What was worked out of the graded work goes: a word on it changed what it is made of. */
    fun forgetExplained(key: ItemKey) {
        db.deleteFrom(HELD_OUT_EXPLAINED)
            .where(HELD_OUT_EXPLAINED.SOURCE.eq(key.source), HELD_OUT_EXPLAINED.ITEM_ID.eq(key.id))
            .execute()
    }

    /** Replaces the predictions of the graded items by the models that had not seen them, in one transaction. */
    fun replace(scores: Map<ItemKey, Double>) {
        db.transaction { configuration ->
            val tx = DSL.using(configuration)
            tx.deleteFrom(HELD_OUT).execute()
            scores.entries.chunked(BATCH).forEach { chunk ->
                val batch =
                    tx.batch(
                        tx.insertInto(HELD_OUT, HELD_OUT.SOURCE, HELD_OUT.ITEM_ID, HELD_OUT.SCORE)
                            .values(null as String?, null as Long?, null as Double?)
                    )
                chunk.forEach { (key, score) -> batch.bind(key.source, key.id, score) }
                batch.execute()
            }
        }
    }

    /** Every prediction of a source's graded items by the model that had not seen them: item to score. */
    fun scores(source: String): Map<Long, Double> =
        db.select(HELD_OUT.ITEM_ID, HELD_OUT.SCORE).from(HELD_OUT).where(HELD_OUT.SOURCE.eq(source)).fetch().associate {
            it.value1()!! to it.value2()!!
        }

    /**
     * The predictions of the items [ids] of a source by the model that had not seen them, by their keys a [BATCH] at a
     * time — never every score read to pick from: item to score.
     */
    fun scores(source: String, ids: Collection<Long>): Map<Long, Double> =
        ids.distinct().chunked(BATCH).fold(HashMap()) { out, chunk ->
            db.select(HELD_OUT.ITEM_ID, HELD_OUT.SCORE)
                .from(HELD_OUT)
                .where(SourceItems.of(HELD_OUT.SOURCE, HELD_OUT.ITEM_ID, source, chunk))
                .forEach { out[it.value1()!!] = it.value2()!! }
            out
        }

    private companion object {
        const val BATCH = 1000
    }
}
