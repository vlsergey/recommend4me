package io.github.vlsergey.recommend4me.tag

import io.github.vlsergey.recommend4me.database.dictionaries.tables.references.NORMALIZED_TAG
import io.github.vlsergey.recommend4me.database.oneOf
import org.jooq.DSLContext

/**
 * THE TAGS THE USER IGNORES, in the user's dictionaries ([db]): kept with their works and read by every model as the
 * sites give them (owner, 2026-12-11), never offered to mark nor compared by the search of the duplicates.
 */
class TagIgnoring(private val db: DSLContext) {

    /** Whether the user ignores the tag [id]. */
    fun set(id: Long, ignored: Boolean) {
        db.update(NORMALIZED_TAG).set(NORMALIZED_TAG.IGNORED, ignored).where(NORMALIZED_TAG.ID.eq(id)).execute()
    }

    /** The keys of the tags the user ignores. */
    fun tags(): Set<String> =
        db.select(NORMALIZED_TAG.ID).from(NORMALIZED_TAG).where(NORMALIZED_TAG.IGNORED.isTrue).fetchSet {
            TagRepository.key(it.value1()!!)
        }

    /** The keys of the tags [ids] the user ignores: of those alone, by their keys. */
    fun tagsOf(ids: Collection<Long>): Set<String> =
        ids.distinct().chunked(BATCH).flatMapTo(HashSet()) { chunk ->
            db.select(NORMALIZED_TAG.ID)
                .from(NORMALIZED_TAG)
                .where(NORMALIZED_TAG.ID.oneOf(chunk), NORMALIZED_TAG.IGNORED.isTrue)
                .fetch { TagRepository.key(it.value1()!!) }
        }

    private companion object {
        /** The tags asked for a query at most. */
        const val BATCH = 1000
    }
}
