package io.github.vlsergey.recommend4me.setvector

import io.github.vlsergey.recommend4me.database.oneOf
import io.github.vlsergey.recommend4me.database.source.tables.references.SET_VECTOR
import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.vector.Vectors
import io.github.vlsergey.recommend4me.worklist.WorkDatum
import org.jooq.DSLContext

/**
 * The kinds of sets an item has, with the key of their block in the models' input and the kind of the work's data it is
 * made of ([datum]). The windows of the chapters' text are no set: no model reads their vectors, nothing that moves a
 * grade, directly or not (owner, 2026-12-14: "the vectors of the texts of the work's chapters must IN NO WAY influence
 * the grade"; "no one influencing the grade directly or indirectly must read the vectors of the text's windows").
 */
enum class SetKind(val key: String, val datum: WorkDatum) {
    /** The screenshots one by one. */
    SCREENS("set:screens", WorkDatum.ITEM_PICTURE_ANALYSES),

    /** What other people write, opinion by opinion, each read whole. */
    REVIEWS("set:reviews", WorkDatum.ITEM_REVIEWS);

    /**
     * What the members of the sets of this kind are encoded by, of the [plugins]: the image encoder, the text encoder.
     */
    fun encoderIn(plugins: Plugins): String? =
        when (this) {
            SCREENS -> plugins.imageEncoder()?.id
            REVIEWS -> plugins.textEncoder()?.id
        }
}

/**
 * The set vectors of one source's items, each made by the directions [embedding id][SET_VECTOR.EMBEDDING_ID] of its
 * content type.
 */
class SetVectorRepository(private val db: DSLContext) {
    /**
     * The vector of the set of [kind] of the item kept, of [source] members by the directions [embeddingId]: whether it
     * is other than the one kept — the same written nowhere.
     */
    fun save(itemId: Long, kind: SetKind, embeddingId: Long, source: Int, vector: FloatArray): Boolean {
        val packed = Vectors.pack(vector)
        val kept =
            db.select(SET_VECTOR.EMBEDDING_ID, SET_VECTOR.SOURCE, SET_VECTOR.VEC)
                .from(SET_VECTOR)
                .where(SET_VECTOR.ITEM_ID.eq(itemId), SET_VECTOR.KIND.eq(kind.name))
                .fetchOne()
                ?.let { Triple(it.value1(), it.value2(), it.value3()) }
        if (kept?.let { (e, n, v) -> e == embeddingId && n == source && v contentEquals packed } == true) return false
        db.insertInto(SET_VECTOR)
            .set(SET_VECTOR.ITEM_ID, itemId)
            .set(SET_VECTOR.KIND, kind.name)
            .set(SET_VECTOR.EMBEDDING_ID, embeddingId)
            .set(SET_VECTOR.SOURCE, source)
            .set(SET_VECTOR.VEC, packed)
            .onDuplicateKeyUpdate()
            .set(SET_VECTOR.EMBEDDING_ID, embeddingId)
            .set(SET_VECTOR.SOURCE, source)
            .set(SET_VECTOR.VEC, packed)
            .execute()
        return true
    }

    /**
     * The vectors of the items by the directions in use ([current], kind to embedding id): item to block key to vector.
     */
    fun ofMany(ids: Collection<Long>, current: Map<SetKind, Long>): Map<Long, Map<String, FloatArray>> {
        val out = HashMap<Long, MutableMap<String, FloatArray>>()
        ids.distinct().chunked(BATCH).forEach { chunk ->
            db.select(SET_VECTOR.ITEM_ID, SET_VECTOR.KIND, SET_VECTOR.EMBEDDING_ID, SET_VECTOR.VEC)
                .from(SET_VECTOR)
                .where(SET_VECTOR.ITEM_ID.oneOf(chunk))
                .fetch { r ->
                    val kind = SetKind.valueOf(r.value2()!!)
                    if (current[kind] == r.value3())
                        out.getOrPut(r.value1()!!) { HashMap() }[kind.key] = Vectors.unpack(r.value4()!!)
                }
        }
        return out
    }

    private companion object {
        /** The items read by one statement: the length of a query's list, not a meaning. */
        const val BATCH = 500
    }
}
