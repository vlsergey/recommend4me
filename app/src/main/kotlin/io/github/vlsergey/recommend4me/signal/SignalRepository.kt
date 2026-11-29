package io.github.vlsergey.recommend4me.signal

import io.github.vlsergey.recommend4me.database.ratings.tables.references.SITE_SIGNAL
import java.time.Instant
import org.jooq.DSLContext

/**
 * The user's own actions on a site as its pages show them, kept with the user's grades; shown, never read by the model.
 */
class SignalRepository(private val db: DSLContext) {

    fun set(itemId: Long, signal: String, value: String?) {
        val known =
            db.select(SITE_SIGNAL.CONTENT)
                .from(SITE_SIGNAL)
                .where(SITE_SIGNAL.ITEM_ID.eq(itemId), SITE_SIGNAL.SIGNAL.eq(signal))
                .fetchOne(SITE_SIGNAL.CONTENT)
        if (known == value) return
        if (value == null) {
            db.deleteFrom(SITE_SIGNAL).where(SITE_SIGNAL.ITEM_ID.eq(itemId), SITE_SIGNAL.SIGNAL.eq(signal)).execute()
        } else {
            db.insertInto(SITE_SIGNAL)
                .set(SITE_SIGNAL.ITEM_ID, itemId)
                .set(SITE_SIGNAL.SIGNAL, signal)
                .set(SITE_SIGNAL.CONTENT, value.take(CONTENT_LENGTH))
                .set(SITE_SIGNAL.SEEN_AT, Instant.now())
                .onDuplicateKeyUpdate()
                .set(SITE_SIGNAL.CONTENT, value.take(CONTENT_LENGTH))
                .set(SITE_SIGNAL.SEEN_AT, Instant.now())
                .execute()
        }
    }

    fun withSignal(signal: String): Map<Long, String> =
        db.select(SITE_SIGNAL.ITEM_ID, SITE_SIGNAL.CONTENT)
            .from(SITE_SIGNAL)
            .where(SITE_SIGNAL.SIGNAL.eq(signal))
            .fetch()
            .associate { it.value1()!! to it.value2()!! }

    /** The signals of the items [ids], by the key of the signals, a batch a query: item to signal to value. */
    fun ofItems(ids: Collection<Long>): Map<Long, Map<String, String>> =
        ids.distinct()
            .chunked(BATCH)
            .flatMap { chunk ->
                db.select(SITE_SIGNAL.ITEM_ID, SITE_SIGNAL.SIGNAL, SITE_SIGNAL.CONTENT)
                    .from(SITE_SIGNAL)
                    .where(SITE_SIGNAL.ITEM_ID.`in`(chunk))
                    .fetch()
            }
            .groupBy({ it.value1()!! }, { it.value2()!! to it.value3()!! })
            .mapValues { it.value.toMap() }

    /** Removes every value of a signal not among [signals]; how many were removed of each. */
    fun keepOnly(signals: Collection<String>): Map<String, Int> {
        val gone =
            db.select(SITE_SIGNAL.SIGNAL)
                .from(SITE_SIGNAL)
                .where(SITE_SIGNAL.SIGNAL.notIn(signals))
                .fetch(SITE_SIGNAL.SIGNAL)
                .groupingBy { it!! }
                .eachCount()
        if (gone.isNotEmpty()) db.deleteFrom(SITE_SIGNAL).where(SITE_SIGNAL.SIGNAL.notIn(signals)).execute()
        return gone
    }

    fun ofItem(itemId: Long): Map<String, String> =
        db.select(SITE_SIGNAL.SIGNAL, SITE_SIGNAL.CONTENT)
            .from(SITE_SIGNAL)
            .where(SITE_SIGNAL.ITEM_ID.eq(itemId))
            .fetch()
            .associate { it.value1()!! to it.value2()!! }

    /** Every signal of the item removed from the library. */
    fun forget(itemId: Long) {
        db.deleteFrom(SITE_SIGNAL).where(SITE_SIGNAL.ITEM_ID.eq(itemId)).execute()
    }
}

/** The length of the column of a signal's content: a longer one is cut to it. */
private const val CONTENT_LENGTH = 500

/** The items asked for by one query at most: a list of keys in a query, not a meaning. */
private const val BATCH = 1000
