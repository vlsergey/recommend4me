package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.AskedKeys
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.TAG_VECTOR
import io.github.vlsergey.recommend4me.vector.Vectors
import org.jooq.DSLContext
import org.jooq.impl.DSL

/**
 * THE VECTORS OF THE TAGS' NAMES, in the user's dictionaries ([db]): one of every name of a tag by an encoder, made in
 * the background ([TagVectors]) and dropped when its names change. And the vectors of the pieces of every name by the
 * projection of the pieces of a type ([piecesModel]): of a name, its pieces' vectors one after another — what the tags
 * by a work's text find the place of a tag in its chapters by, as the search finds a line's.
 */
class TagVectorRepository(private val db: DSLContext) {

    /** The vectors of the tags [ids] dropped: their names changed, they are made anew in the background. */
    fun forgetVectors(ids: Collection<Long>) {
        if (ids.isNotEmpty()) db.deleteFrom(TAG_VECTOR).where(TAG_VECTOR.TAG.`in`(ids)).execute()
    }

    /** The tags that have no vector by [plugin]'s [model]: a join, not a read of every tag. */
    fun withoutVectors(plugin: String, model: String): List<Long> {
        val v = TAG_VECTOR
        return db.select(NORMALIZED_TAG.ID)
            .from(NORMALIZED_TAG)
            .leftJoin(v)
            .on(v.TAG.eq(NORMALIZED_TAG.ID), v.PLUGIN.eq(plugin), v.MODEL.eq(model))
            .where(v.TAG.isNull)
            .fetch { it.value1()!! }
    }

    /** Keeps the vectors of the tags, one of every name of each; none: a tag of no name to encode. */
    fun keepVectors(plugin: String, model: String, vectors: Map<Long, List<FloatArray>>) = db.transaction { c ->
        val tx = DSL.using(c)
        val v = TAG_VECTOR
        vectors.forEach { (tag, list) ->
            val packed = list.map(Vectors::half).toTypedArray<ByteArray?>()
            tx.insertInto(v)
                .set(v.TAG, tag)
                .set(v.PLUGIN, plugin)
                .set(v.MODEL, model)
                .set(v.VECTORS, packed)
                .onDuplicateKeyUpdate()
                .set(v.VECTORS, packed)
                .execute()
        }
    }

    /** The vectors of every tag's names by [plugin]'s [model], by key: the tags of no name left out. */
    fun vectors(plugin: String, model: String): Map<String, List<FloatArray>> {
        val v = TAG_VECTOR
        return db.select(v.TAG, v.VECTORS)
            .from(v)
            .where(v.PLUGIN.eq(plugin), v.MODEL.eq(model))
            .fetch()
            .mapNotNull { r ->
                r.value2()!!
                    .mapNotNull { it?.let(Vectors::fromHalf) }
                    .takeIf { it.isNotEmpty() }
                    ?.let { TagRepository.key(r.value1()!!) to it }
            }
            .toMap()
    }

    /**
     * Keeps the pieces of the names of the tags by [plugin]'s projection [model] ([piecesModel]): of every name its
     * pieces' vectors, one after another; none: a tag of no name to read.
     */
    fun keepPieces(plugin: String, model: String, pieces: Map<Long, List<List<FloatArray>>>) =
        keepVectors(plugin, model, pieces.mapValues { (_, names) -> names.map(::joined) })

    /**
     * The pieces of every name of the tags [tags] by [plugin]'s projection [model] ([piecesModel]), [width] numbers a
     * piece, by tag: read by the tags' keys; a tag of none left out.
     */
    fun piecesOf(tags: Collection<Long>, plugin: String, model: String, width: Int): Map<Long, List<List<FloatArray>>> {
        val out = HashMap<Long, List<List<FloatArray>>>()
        val v = TAG_VECTOR
        tags.distinct().chunked(BATCH).forEach { chunk ->
            val asked = AskedKeys.numbers(chunk)
            db.select(v.TAG, v.VECTORS)
                .from(asked.table)
                .join(v)
                .on(v.TAG.eq(asked.key))
                .where(v.PLUGIN.eq(plugin), v.MODEL.eq(model))
                .fetch { r ->
                    val names =
                        r.value2()!!.mapNotNull { packed ->
                            packed?.let(Vectors::fromHalf)?.let { all ->
                                List(all.size / width) { all.copyOfRange(it * width, (it + 1) * width) }
                            }
                        }
                    if (names.any { it.isNotEmpty() }) out[r.value1()!!] = names
                }
        }
        return out
    }

    /** The vectors of every name of the tag [tag] by the encoder [model] of [plugin]; none when it has none. */
    fun vectorsOf(tag: Long, plugin: String, model: String): List<FloatArray> {
        val v = TAG_VECTOR
        return db.select(v.VECTORS)
            .from(v)
            .where(v.TAG.eq(tag), v.PLUGIN.eq(plugin), v.MODEL.eq(model))
            .fetchOne()
            ?.value1()
            ?.mapNotNull { it?.let(Vectors::fromHalf) }
            .orEmpty()
    }

    companion object {
        /** The tags read by one statement: the length of a query's list, not a meaning. */
        private const val BATCH = 1000

        /** The vectors [pieces] one after another, as a name's pieces are kept. */
        private fun joined(pieces: List<FloatArray>): FloatArray {
            val out = FloatArray(pieces.sumOf { it.size })
            var at = 0
            pieces.forEach {
                it.copyInto(out, at)
                at += it.size
            }
            return out
        }

        /** The model the pieces of the names are kept by: the projection of the pieces of the [key]. */
        fun piecesModel(key: String) = "pieces:$key"
    }
}
