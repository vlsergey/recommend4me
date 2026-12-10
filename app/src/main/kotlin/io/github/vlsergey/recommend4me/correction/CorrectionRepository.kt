package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.character.CharacterMains
import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.database.SourceItems
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.value.ValueKey
import io.github.vlsergey.recommend4me.value.ValueKind
import io.github.vlsergey.recommend4me.value.ValueKinds
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * A value of a facet the user added to an item or took from it — of a facet of tags a tag by its number ([ValueKey]);
 * of a character by the number of its normalized character, of a pairing by its two; [saidBy] the AI agent that
 * answered so, none of the owner (docs/tagging.md, section 2a).
 */
data class FacetCorrection(
    val itemId: Long,
    val facet: String,
    val key: ValueKey,
    val added: Boolean,
    val name: String?,
    val saidBy: String? = null,
)

/**
 * The user's corrections of the normalized works (in the dictionaries), as the items of one source see them — every
 * item of a work has them alike: facet values added and taken away here; facets whose values are all named
 * ([CompleteFacets]) and fields overridden ([FieldCorrections]) each of its own. An answer on a facet of the tags or of
 * the universes is of a tag or a universe, written by its number ([setNormative]); a row is read as a value of its
 * facet's kind ([kinds]), one whose key is no value of it — of a facet of tags or of the universes, no number — no
 * answer, skipped (owner, 2026-12-10: "an attempt to read a non-number of the database as a tag's line is simply
 * ignored").
 */
class CorrectionRepository(
    private val db: DSLContext,
    private val source: String,
    private val works: WorkRepository,
    private val kinds: ValueKinds,
) :
    FieldCorrections by WorkFieldCorrections(db, source, works),
    CompleteFacets by WorkCompleteFacets(db, source, works) {

    private fun workOf(itemId: Long, now: Instant = Instant.now()) = works.of(ItemKey(source, itemId), now)

    /** The answers of the source's items found by the values and the facets they are on. */
    val onValues = ValueAnswers(db, source, kinds)

    /** The marks of the characters answered on the source's works ([CharacterMarks]). */
    val marks = CharacterMarks(db, source, works)

    /** The rows of the answers, written and taken back by the value's key. */
    private val rows = AnswerRows(db)

    /** The characters merged into others, an answer on one read as one on its main one ([CharacterMains]). */
    private val merging = CharacterMerging(db)

    /** The answers read as a character's or a pairing's though given on another merged into it. */
    private val merged = MergedAnswers(db, kinds, merging)

    /**
     * The answer [added] on the value [key] of the [facet] of the work of the item [itemId], given by [saidBy] — an AI
     * agent, none of the owner: in place of the one there. Not of a facet of normative values: a tag, a universe, a
     * character or a pairing is answered on by its number ([setNormative]).
     */
    fun setFacet(
        itemId: Long,
        facet: String,
        key: String,
        added: Boolean,
        name: String?,
        now: Instant,
        saidBy: String?,
    ) {
        require(kinds.of(facet) == ValueKind.WORD) { "A value of $facet is answered on typed, not by the key $key" }
        rows.write(workOf(itemId, now), facet, key, added, name, now, saidBy)
    }

    /**
     * The answer [added] on the normative [value] — a tag, a universe, a character, a pairing, by its number — of the
     * [facet] of the work of the item [itemId], given by [saidBy]. A value said not the work's carries no marks of a
     * character any more.
     */
    fun setNormative(itemId: Long, facet: String, value: ValueKey, added: Boolean, now: Instant, saidBy: String?) {
        require(kinds.normative(facet, value)) { "$value is no normative value of $facet of $source" }
        val work = workOf(itemId, now)
        // The answers read as this one, given on a character merged into it, give way to the user's new word
        merged.of(work, facet, value).forEach { rows.unset(work, facet, it.text) }
        rows.write(work, facet, value.text, added, null, now, saidBy)
    }

    /**
     * The answer on the value [key] of the [facet] taken back. Not of a facet of normative values ([unsetNormative]).
     */
    fun unsetFacet(itemId: Long, facet: String, key: String) {
        require(kinds.of(facet) == ValueKind.WORD) { "A value of $facet is taken back typed, not by the key $key" }
        rows.unset(workOf(itemId), facet, key)
    }

    /**
     * The answer on the normative [value] of the [facet] — a tag, a universe, a character, a pairing — taken back, with
     * the marks of a character standing on it.
     */
    fun unsetNormative(itemId: Long, facet: String, value: ValueKey) {
        require(kinds.normative(facet, value)) { "$value is no normative value of $facet of $source" }
        val work = workOf(itemId)
        // The answers read as this one, given on a character merged into it, give way to the user's new word
        merged.of(work, facet, value).forEach { rows.unset(work, facet, it.text) }
        rows.unset(work, facet, value.text)
    }

    /**
     * The answers [condition] chooses, each as a value of its facet's kind: a row of no such value skipped. An answer
     * on a character merged into another is read as one on that one, of a pairing of it as one on the pairing of that
     * one ([CharacterMains]) — of a work answered on both, the newest standing; one on a pairing of a character with
     * one merged into it is none.
     */
    private fun seenFacets(condition: Condition): List<FacetCorrection> {
        val f = WORK_FACET_CORRECTION
        val rows =
            db.select(SITE_WORK.ITEM, f.FACET, f.VALUE_KEY, f.ADDED, f.NAME, f.SAID_BY, f.CORRECTED_AT)
                .from(SITE_WORK)
                .join(f)
                .on(f.WORK.eq(SITE_WORK.NORMALIZED))
                .where(condition)
                .mapNotNull { r ->
                    val facet = r.value2()!!
                    kinds.read(facet, r.value3()!!)?.let { key ->
                        FacetCorrection(r.value1()!!, facet, key, r.value4()!!, r.value5(), r.value6()) to r.value7()!!
                    }
                }
        val mains = CharacterMains.of(merging, rows.map { it.first.key })
        if (mains.none) return rows.map { it.first }
        return rows
            .mapNotNull { (c, at) -> mains.key(c.key)?.let { c.copy(key = it) to at } }
            .groupBy { (c, _) -> Triple(c.itemId, c.facet, c.key) }
            .map { (_, same) -> same.maxBy { it.second }.first }
    }

    fun facetsOf(itemId: Long): List<FacetCorrection> = facetsOf(listOf(itemId))[itemId].orEmpty()

    /**
     * The corrections of the items [ids]: by their ids, a [BATCH] of them a query — the items found by the key of the
     * source and the item ([SourceItems]), their works' answers by the work. Never every correction of the source read
     * for many: it walks every item of the source, 1.4 million of ficbook, 1.5 s, at every portion of ten thousand
     * (2026-11-17).
     */
    fun facetsOf(ids: Collection<Long>): Map<Long, List<FacetCorrection>> =
        ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk -> seenFacets(SourceItems.of(SITE_WORK.SOURCE, SITE_WORK.ITEM, source, chunk)) }
            .groupBy { it.itemId }

    /**
     * The user's answers on the values [from] of a facet made answers on [to] — the values merged into it: of a work
     * answered on more than one of them, the newest answer stands. Returns the items of the source whose answers moved.
     */
    fun moveFacetValues(facet: String, from: Collection<ValueKey>, into: ValueKey): Set<Long> {
        val gone = from.map { it.text }
        val to = into.text
        val moved = HashSet<Long>()
        db.transaction { c ->
            val tx = DSL.using(c)
            val f = WORK_FACET_CORRECTION
            // The answers on the values by their index — a few — then those of the source's works by theirs: not every
            // work of the source read for them, of a million works ten seconds a merging (user, 2026-11-17)
            val answers = tx.selectFrom(f).where(WholeKeys.of(f.FACET, f.VALUE_KEY, facet, gone + to)).fetch()
            val own = ownOf(tx, answers.map { it.work!! })
            answers
                .filter { it.work in own }
                .groupBy { it.work!! }
                .forEach { (work, own) ->
                    if (own.all { it.valueKey == to }) return@forEach
                    val newest = own.maxBy { it.correctedAt!! }
                    tx.deleteFrom(f).where(f.WORK.eq(work), f.FACET.eq(facet), f.VALUE_KEY.`in`(gone + to)).execute()
                    tx.insertInto(f)
                        .set(f.WORK, work)
                        .set(f.FACET, facet)
                        .set(f.VALUE_KEY, to.take(KEY_WIDTH))
                        .set(f.ADDED, newest.added)
                        .set(f.NAME, newest.name)
                        .set(f.CORRECTED_AT, newest.correctedAt)
                        .set(f.SAID_BY, newest.saidBy)
                        .execute()
                    moved += work
                }
        }
        // By the index of the works alone, the source picked of the few items of a work: asked with the source beside,
        // H2 takes the key of the source and walks every item of it (2026-11-27,
        // [io.github.vlsergey.recommend4me.database.WholeKeys])
        return moved.chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.select(SITE_WORK.SOURCE, SITE_WORK.ITEM)
                .from(SITE_WORK)
                .where(SITE_WORK.NORMALIZED.`in`(chunk))
                .fetch()
                .filter { it.value1() == source }
                .map { it.value2()!! }
        }
    }

    /**
     * Of the normalized works [works], those of the source: by their ids, a [BATCH] a query, by the index of the works
     * alone, the source picked of the few items of a work (the reason told in [moveFacetValues]).
     */
    private fun ownOf(tx: DSLContext, works: Collection<Long>): Set<Long> =
        works.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            tx.select(SITE_WORK.NORMALIZED, SITE_WORK.SOURCE)
                .from(SITE_WORK)
                .where(SITE_WORK.NORMALIZED.`in`(chunk))
                .fetch()
                .filter { it.value2() == source }
                .map { it.value1()!! }
        }

    /** Every facet correction: they are few, the user makes them by hand. */
    fun allFacets(reads: WholeReads): List<FacetCorrection> =
        reads.reading("every answer of the source $source") { seenFacets(SITE_WORK.SOURCE.eq(source)) }

    private companion object {
        /** The items asked for by their ids a query at most. */
        const val BATCH = 1000

        /** The width of the column of a value's key (VARCHAR(500)): a longer one is cut. */
        const val KEY_WIDTH = 500
    }
}
