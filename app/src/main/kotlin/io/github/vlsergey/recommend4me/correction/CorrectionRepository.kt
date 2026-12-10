package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.database.SourceItems
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.WholeReads
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_CORRECTION
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.CharacterMains
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * A value of a facet the user added to an item or took from it; [saidBy] the AI agent that answered so, none of the
 * owner (docs/tagging.md, section 2a). Of a character of an entry merged into another, or a pairing of one, [key] is
 * the value it counts as and [stored] the value it was given on (#158, [CharacterMains]).
 */
data class FacetCorrection(
    val itemId: Long,
    val facet: String,
    val key: String,
    val added: Boolean,
    val name: String?,
    val saidBy: String? = null,
    val stored: String = key,
)

/**
 * The user's corrections of the normalized works (in the dictionaries), as the items of one source see them — every
 * item of a work has them alike: facet values added and taken away here; facets whose values are all named
 * ([CompleteFacets]) and fields overridden ([FieldCorrections]) each of its own. An answer on a facet of the
 * [tagFacets] is of a tag, written by its number ([setTag]); one read whose key is no number is no answer, skipped
 * (owner, 2026-12-10: "an attempt to read a non-number of the database as a tag's line is simply ignored").
 */
class CorrectionRepository(
    private val db: DSLContext,
    private val source: String,
    private val works: WorkRepository,
    private val tagFacets: Set<String>,
) :
    FieldCorrections by WorkFieldCorrections(db, source, works),
    CompleteFacets by WorkCompleteFacets(db, source, works) {

    private fun workOf(itemId: Long, now: Instant = Instant.now()) = works.of(ItemKey(source, itemId), now)

    /** The answers of the source's items found by the values and the facets they are on. */
    val onValues = ValueAnswers(db, source, tagFacets)

    /** The marks of the characters answered on the source's works ([CharacterMarks]). */
    val marks = CharacterMarks(db, source, works)

    /** The rows of the answers, written and taken back by the value's key. */
    private val rows = AnswerRows(db)

    /**
     * The answer [added] on the value [key] of the [facet] of the work of the item [itemId], given by [saidBy] — an AI
     * agent, none of the owner: in place of the one there — of a character, of the one given on an entry merged into
     * it, where that stands. A value said not the work's carries no marks of a character any more. Not of a facet of
     * tags: a tag is answered on by its number ([setTag]).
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
        require(facet !in tagFacets) { "A tag of $facet is answered on by its number, not by the key $key" }
        rows.write(workOf(itemId, now), facet, key, added, name, now, saidBy)
    }

    /** The answer [added] on the [tag] of the [facet] of tags of the work of the item [itemId], given by [saidBy]. */
    fun setTag(itemId: Long, facet: String, tag: Long, added: Boolean, now: Instant, saidBy: String?) {
        require(facet in tagFacets) { "$facet is no facet of tags of $source" }
        rows.write(workOf(itemId, now), facet, TagRepository.key(tag), added, null, now, saidBy)
    }

    /**
     * The answer on the value [key] of the [facet] taken back, with the marks of a character standing on it — of a
     * character, the answers given on the entries merged into it too: the work shows them as one. Not of a facet of
     * tags ([unsetTag]).
     */
    fun unsetFacet(itemId: Long, facet: String, key: String) {
        require(facet !in tagFacets) { "A tag of $facet is taken back by its number, not by the key $key" }
        rows.unset(workOf(itemId), facet, key)
    }

    /** The answer on the [tag] of the [facet] of tags taken back. */
    fun unsetTag(itemId: Long, facet: String, tag: Long) {
        require(facet in tagFacets) { "$facet is no facet of tags of $source" }
        rows.unset(workOf(itemId), facet, TagRepository.key(tag))
    }

    /**
     * The answers [condition] chooses: of a character of an entry merged into another, or a pairing of one, as the
     * value it counts as ([CharacterMains]) — of a work answered on both, the newest answer.
     */
    private fun seenFacets(condition: Condition): List<FacetCorrection> {
        val f = WORK_FACET_CORRECTION
        val read =
            db.select(SITE_WORK.ITEM, f.FACET, f.VALUE_KEY, f.ADDED, f.NAME, f.SAID_BY, f.CORRECTED_AT)
                .from(SITE_WORK)
                .join(f)
                .on(f.WORK.eq(SITE_WORK.NORMALIZED))
                .where(condition)
                .fetch {
                    FacetCorrection(
                        it.value1()!!,
                        it.value2()!!,
                        it.value3()!!,
                        it.value4()!!,
                        it.value5(),
                        it.value6(),
                    ) to it.value7()!!
                }
                .filter { (a, _) -> isAnswer(tagFacets, a.facet, a.key) }
        val mains =
            read.groupBy({ it.first.facet }, { it.first.key }).mapValues { (facet, keys) -> mains.of(facet, keys) }
        if (mains.values.all { it.isEmpty() }) return read.map { it.first }
        return read
            .map { (a, at) -> (mains[a.facet]?.get(a.key)?.let { a.copy(key = it, stored = a.key) } ?: a) to at }
            .groupBy { (a, _) -> Triple(a.itemId, a.facet, a.key) }
            .map { (_, answers) -> answers.maxBy { it.second }.first }
    }

    /** The character an entry merged into another is, as the answers are read. */
    private val mains = CharacterMains(db)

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
    fun moveFacetValues(facet: String, from: Collection<String>, to: String): Set<Long> {
        val moved = HashSet<Long>()
        db.transaction { c ->
            val tx = DSL.using(c)
            val f = WORK_FACET_CORRECTION
            // The answers on the values by their index — a few — then those of the source's works by theirs: not every
            // work of the source read for them, of a million works ten seconds a merging (user, 2026-11-17)
            val answers = tx.selectFrom(f).where(WholeKeys.of(f.FACET, f.VALUE_KEY, facet, from + to)).fetch()
            val own = ownOf(tx, answers.map { it.work!! })
            answers
                .filter { it.work in own }
                .groupBy { it.work!! }
                .forEach { (work, own) ->
                    if (own.all { it.valueKey == to }) return@forEach
                    val newest = own.maxBy { it.correctedAt!! }
                    tx.deleteFrom(f).where(f.WORK.eq(work), f.FACET.eq(facet), f.VALUE_KEY.`in`(from + to)).execute()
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

/**
 * Whether a row of the answers on the value [key] of the [facet] is an answer: of a facet of the [tagFacets], only of a
 * tag's number — a word kept there before the answers on tags were typed is skipped.
 */
internal fun isAnswer(tagFacets: Set<String>, facet: String, key: String): Boolean =
    facet !in tagFacets || TagRepository.idOf(key) != null
