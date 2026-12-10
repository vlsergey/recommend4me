package io.github.vlsergey.recommend4me.correction

import io.github.vlsergey.recommend4me.character.CharacterMains
import io.github.vlsergey.recommend4me.character.CharacterMerging
import io.github.vlsergey.recommend4me.database.WholeKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_WORK
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.WORK_FACET_UNKNOWN
import io.github.vlsergey.recommend4me.item.ItemKey
import io.github.vlsergey.recommend4me.value.ValueKinds
import io.github.vlsergey.recommend4me.work.WorkRepository
import java.time.Instant
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** The user's word that whether the work [itemId] has the value [key] of the [facet] is not clear of it. */
data class Unknown(val itemId: Long, val facet: String, val key: String, val saidAt: Instant)

/**
 * The user's word, of the normalized works (in the dictionaries) as the items of one source see them, that whether a
 * work has a value is not clear of it — apart from the corrections: the value is asked of the work no more, and nothing
 * learns of it; the work's values stay as they were. A word whose key is no value of its facet's kind ([kinds]) — of a
 * facet of tags, no number — is none, skipped as it is read.
 */
class UnknownRepository(
    private val db: DSLContext,
    private val source: String,
    private val works: WorkRepository,
    private val kinds: ValueKinds,
) {
    /** The characters merged into others: a word on one read as one on its main one ([CharacterMains]). */
    private val merging = CharacterMerging(db)

    fun say(itemId: Long, facet: String, key: String, now: Instant) {
        val u = WORK_FACET_UNKNOWN
        db.insertInto(u)
            .set(u.WORK, works.of(ItemKey(source, itemId), now))
            .set(u.FACET, facet)
            .set(u.VALUE_KEY, key)
            .set(u.SAID_AT, now)
            .onDuplicateKeyUpdate()
            .set(u.SAID_AT, now)
            .execute()
    }

    /** The word on the value [key] of the [facet] of the work taken back, with those read as it ([asked]). */
    fun forget(itemId: Long, facet: String, key: String) {
        val u = WORK_FACET_UNKNOWN
        db.deleteFrom(u)
            .where(
                u.WORK.eq(works.of(ItemKey(source, itemId), Instant.now())),
                u.FACET.eq(facet),
                u.VALUE_KEY.`in`(asked(facet, key).second + key),
            )
            .execute()
    }

    /** Every word of the [facet] of any work of the source, read as the work's card reads it ([asMains]). */
    fun ofFacet(facet: String): List<Unknown> = asMains(said(WORK_FACET_UNKNOWN.FACET.eq(facet)))

    /**
     * The words on the value [key] of the [facet] of the works of the source, read as the work's card reads them
     * ([asMains]) — of a character, those on a character merged into it too —: by the index of the values.
     */
    fun ofValue(facet: String, key: String): List<Unknown> {
        val (wanted, keys) = asked(facet, key)
        return asMains(said(WholeKeys.of(WORK_FACET_UNKNOWN.FACET, WORK_FACET_UNKNOWN.VALUE_KEY, facet, keys))).filter {
            it.key == wanted
        }
    }

    /**
     * The value [key] of the [facet] as the work's card reads it — of a character merged into another, that one — and
     * the keys of every value read so ([CharacterMains.asked]); of a key of no value of the facet, none.
     */
    private fun asked(facet: String, key: String): Pair<String?, List<String>> {
        val value = kinds.read(facet, key)
        val mains = CharacterMains.of(merging, listOfNotNull(value))
        val wanted = value?.let(mains::key)
        return wanted?.text to mains.asked(merging, listOfNotNull(wanted)).map { it.text }
    }

    /**
     * The [words] read as the work's card reads them: a word on a character merged into another as one on its main one,
     * on a pairing of it as on the pairing of the main one ([CharacterMains]) — of a work said of both, the newest
     * standing; one on a pairing of a character with its own main one none.
     */
    private fun asMains(words: List<Unknown>): List<Unknown> {
        fun valueOf(w: Unknown) = kinds.read(w.facet, w.key)!!
        return CharacterMains.of(merging, words.map(::valueOf)).newest(
            words,
            ::valueOf,
            { it.itemId to it.facet },
            { it.saidAt },
        ) { w, value ->
            w.copy(key = value.text)
        }
    }

    /**
     * The words on the values [from] of the [facet] moved to the value [to] — of a work said of both, the newest
     * standing —, of the works of the source; the items of the source whose words moved. By the index of the values,
     * then of the works (as [CorrectionRepository.moveFacetValues]).
     */
    fun moveFacetValues(facet: String, from: Collection<String>, to: String): Set<Long> {
        val u = WORK_FACET_UNKNOWN
        val moved = HashSet<Long>()
        db.transaction { c ->
            val tx = DSL.using(c)
            val words = tx.selectFrom(u).where(WholeKeys.of(u.FACET, u.VALUE_KEY, facet, from + to)).fetch()
            val items = itemsOf(tx, words.map { it.work!! })
            words
                .filter { it.work in items }
                .groupBy { it.work!! }
                .forEach { (work, said) ->
                    if (said.all { it.valueKey == to }) return@forEach
                    val newest = said.maxOf { it.saidAt!! }
                    tx.deleteFrom(u).where(u.WORK.eq(work), u.FACET.eq(facet), u.VALUE_KEY.`in`(from + to)).execute()
                    tx.insertInto(u)
                        .set(u.WORK, work)
                        .set(u.FACET, facet)
                        .set(u.VALUE_KEY, to)
                        .set(u.SAID_AT, newest)
                        .execute()
                    moved += items.getValue(work)
                }
        }
        return moved
    }

    /** Of the normalized [works], the items of the source of each: by the index of the works, a [BATCH] a query. */
    private fun itemsOf(tx: DSLContext, works: Collection<Long>): Map<Long, List<Long>> =
        works
            .distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                tx.select(SITE_WORK.NORMALIZED, SITE_WORK.SOURCE, SITE_WORK.ITEM)
                    .from(SITE_WORK)
                    .where(SITE_WORK.NORMALIZED.`in`(chunk))
                    .fetch()
                    .filter { it.value2() == source }
                    .map { it.value1()!! to it.value3()!! }
            }
            .groupBy({ it.first }, { it.second })

    private fun said(condition: Condition): List<Unknown> {
        val u = WORK_FACET_UNKNOWN
        return db.select(SITE_WORK.ITEM, u.FACET, u.VALUE_KEY, u.SAID_AT)
            .from(SITE_WORK)
            .join(u)
            .on(u.WORK.eq(SITE_WORK.NORMALIZED))
            .where(SITE_WORK.SOURCE.eq(source), condition)
            .fetch { Unknown(it.value1()!!, it.value2()!!, it.value3()!!, it.value4()!!) }
            .filter { kinds.read(it.facet, it.key) != null }
    }

    private companion object {
        /** The works asked for by their ids a query at most. */
        const val BATCH = 1000
    }
}
