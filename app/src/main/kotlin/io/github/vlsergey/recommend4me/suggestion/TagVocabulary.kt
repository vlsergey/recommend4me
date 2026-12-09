package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacets
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/**
 * THE TAGS OF THE UNIVERSES A WORK MAY NOT HAVE (docs/tagging.md, section 3): a tag of a universe is offered to the
 * works of that universe and of the universes under it alone — a crossover taking the tags of each of its universes —,
 * a general tag to every work. A work's universes are the user's answers and the model's before the tags in the chain
 * ([WorkUniverses.universesOf]); a work of none takes the general tags alone.
 */
internal object TagVocabulary {
    /**
     * Of each work, the tags among [tags] it may not have: of a universe that is none of its own and none above them.
     * The universes of the tags and those above the works' read now by their keys; the chances of the works' universes
     * [made] asked once some tag is of a universe — null when none is.
     */
    fun barred(
        stores: Stores,
        store: SourceStore,
        tags: Which<Long>,
        made: () -> WorkChances,
        answers: Answers,
    ): ((Long) -> Set<String>)? {
        val ofUniverse = store.tags.sorts.universesOf(tags)
        if (ofUniverse.isEmpty()) return null
        val universes = WorkUniverses.universesOf(answers, made())
        val own = universes.values.flatten().mapNotNullTo(HashSet(), FandomRepository::idOf)
        val above = stores.typeOf(store.id).universes.fandoms.relations.ancestorsOf(own)
        // One set for every work of the same universes, the works asked side by side
        val sets = ConcurrentHashMap<Set<String>, Set<String>>()
        return { id ->
            sets.computeIfAbsent(universes[id].orEmpty().toSet()) { us ->
                val ids = us.mapNotNullTo(HashSet(), FandomRepository::idOf)
                val may = ids + ids.flatMap { above[it].orEmpty() }
                ofUniverse.filterValues { its -> its.none(may::contains) }.keys.mapTo(HashSet(), TagRepository::key)
            }
        }
    }
}

/**
 * THE TAGS OF OTHER UNIVERSES THAN ONE WORK'S ([TagVocabulary]), of what offers a work tags beside its candidates — the
 * tags by its text: its universes made now of this work, the chain of the models down to them.
 */
@Component
class WorkTagUniverses internal constructor(private val stores: Stores, private val chain: FacetChain) {
    /** Of the tags [keys], those of universes the work [itemId] may not have. */
    fun barred(store: SourceStore, itemId: Long, keys: Collection<String>): Set<String> {
        val ids = listOf(itemId)
        val made by lazy { chain.chances(store, ids, through = UniverseFacets.UNIVERSE) }
        val tags = Which.of(keys.mapNotNull(TagRepository::idOf))
        return TagVocabulary.barred(stores, store, tags, { made }, Answers.of(store, ids))?.invoke(itemId).orEmpty()
    }
}
