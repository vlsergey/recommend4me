package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG
import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.SITE_TAG
import io.github.vlsergey.recommend4me.database.oneOf
import java.time.Instant
import org.jooq.DSLContext

/**
 * THE TAGS THAT KEEP THEIR WORKS OUT OF THE LIBRARY, in the user's dictionaries ([db]): a work a site tags with one, or
 * with a tag under one, is not kept ([KeptOutWorks]).
 */
class TagKeepOut(private val db: DSLContext) {

    /**
     * Whether the tag [id] keeps its works out of the library; said so, dated [at]: its works kept now wait to be
     * removed.
     */
    fun set(id: Long, keeps: Boolean, at: Instant) {
        db.update(NORMALIZED_TAG)
            .set(NORMALIZED_TAG.KEEPS_OUT, keeps)
            .apply { if (keeps) set(NORMALIZED_TAG.KEPT_OUT_AT, at) }
            .where(NORMALIZED_TAG.ID.eq(id))
            .execute()
    }

    /** The keys of the tags whose works kept now wait to be removed: said to keep them out after they last were. */
    fun removalWaits(): List<String> =
        db.select(NORMALIZED_TAG.ID)
            .from(NORMALIZED_TAG)
            .where(NORMALIZED_TAG.REMOVAL_WAITS.isNotNull)
            .orderBy(NORMALIZED_TAG.REMOVAL_WAITS.asc())
            .fetch { TagRepository.key(it.value1()!!) }

    /** The works the tag [key] keeps out removed, as they were kept [at]. */
    fun worksRemoved(key: String, at: Instant) {
        val id = TagRepository.idOf(key) ?: return
        db.update(NORMALIZED_TAG).set(NORMALIZED_TAG.WORKS_REMOVED_AT, at).where(NORMALIZED_TAG.ID.eq(id)).execute()
    }

    /** The keys of the tags [ids] that keep their works out: of those alone, by their keys. */
    fun tagsOf(ids: Collection<Long>): Set<String> =
        ids.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.select(NORMALIZED_TAG.ID)
                .from(NORMALIZED_TAG)
                .where(NORMALIZED_TAG.ID.oneOf(chunk), NORMALIZED_TAG.KEEPS_OUT.isTrue)
                .fetch { TagRepository.key(it.value1()!!) }
        }

    /** The keys of the tags that keep their works out. */
    fun tags(): Set<String> =
        db.select(NORMALIZED_TAG.ID).from(NORMALIZED_TAG).where(NORMALIZED_TAG.KEEPS_OUT.isTrue).fetchSet {
            TagRepository.key(it.value1()!!)
        }

    /**
     * The site's tags of the [source] bound to any of the normalized tags [keys]: the site's keys. By the index of the
     * normalized tags alone, the source picked of the few site's tags of each: asked with the source beside, H2 takes
     * the key of the source and walks every tag of it (2026-11-27,
     * [io.github.vlsergey.recommend4me.database.WholeKeys]).
     */
    fun siteTags(source: String, keys: Collection<String>): Set<String> {
        val ids = keys.mapNotNull(TagRepository::idOf)
        return if (ids.isEmpty()) emptySet()
        else
            db.select(SITE_TAG.SOURCE, SITE_TAG.TAG)
                .from(SITE_TAG)
                .where(SITE_TAG.NORMALIZED.oneOf(ids))
                .fetch()
                .filter { it.value1() == source }
                .mapTo(HashSet()) { it.value2()!! }
    }

    private companion object {
        /** The tags asked for a query at most. */
        const val BATCH = 1000
    }
}
