package io.github.vlsergey.recommend4me.author

import io.github.vlsergey.recommend4me.work.WorkGroupChangeEvent
import java.util.concurrent.ConcurrentHashMap
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * THE AUTHORS MERGED INTO OTHERS WHILE THEIR DUPLICATES ARE LOOKED FOR: a search of the authors' duplicates reads every
 * work and account as it begins and writes its pairs anew whole minutes later, and the pages captured meanwhile merge
 * authors — a name given alone with its own key ([NamedAuthors]), an account a page lists —, their pairs taken out of
 * the store at once ([AuthorOffers.authorsGone]) and written back by the search of what it read before. Of a type
 * searched, the authors gone since its search began ([begin]): not written by it ([gone]), and taken out of what it
 * wrote as it ends ([end]). Nothing kept but the authors of a search under way.
 */
@Component
class MergesWhileSearching {
    private val goneOf = ConcurrentHashMap<String, MutableSet<Long>>()

    /** The search of the authors' duplicates of the type [typeId] begun: its authors merged away noted from now. */
    fun begin(typeId: String) {
        goneOf[typeId] = ConcurrentHashMap.newKeySet()
    }

    /** The authors of the type [typeId] merged into others since its search began. */
    fun gone(typeId: String): Set<Long> = goneOf[typeId]?.toSet().orEmpty()

    /** The search of the type [typeId] ended: the authors merged away since it began, noted no more. */
    fun end(typeId: String): Set<Long> = goneOf.remove(typeId).orEmpty()

    /** The authors merged away noted of every type searched: the normalized authors are of every type alike. */
    @EventListener
    fun authorsGone(event: WorkGroupChangeEvent) {
        if (event.goneAuthors.isNotEmpty()) goneOf.values.forEach { it.addAll(event.goneAuthors) }
    }
}
