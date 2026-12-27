package io.github.vlsergey.recommend4me.agent.mcp

import io.github.vlsergey.recommend4me.agent.DigestsController
import io.github.vlsergey.recommend4me.api.ainotes.model.NewWorkDigest
import io.github.vlsergey.recommend4me.item.ItemKey

/** The composer reads across editions. Chapter boundaries and repeated submissions belong to one edition. */
class DigestTools(private val notes: DigestsController) {
    fun list(args: Arguments): Any {
        val key = args.item()
        val rows = notes.listWorkDigests(key.source, key.id).body!!
        return slice(rows, args, PAGE_SIZE) { it }
    }

    fun save(args: Arguments): Any {
        val key = args.item()
        val order = notes.chapterOrder(key)
        fun position(part: String) = requireNotNull(order[part]) { "Unknown chapter: $part" }
        val agent = args.text("agent")
        val entries =
            args.entries("digests").map {
                val first = it.text("firstPart")
                val last = it.text("lastPart")
                require(position(first) <= position(last)) { "Reversed chapter range: $first to $last" }
                NewWorkDigest(first, last, it.text("text"), agent)
            }
        return saveDistinct(key, entries)
    }

    /** Readers can submit the same batch concurrently, including after an interrupted response. */
    @Synchronized
    private fun saveDistinct(key: ItemKey, entries: List<NewWorkDigest>): Any {
        val ids =
            notes
                .recorded(key)
                .filter { it.source == key.source && it.item == key.id }
                .associateTo(mutableMapOf()) { NewWorkDigest(it.firstPart, it.lastPart, it.text, it.reader) to it.id }
        val fresh = entries.distinct().filter { it !in ids }
        if (fresh.isNotEmpty()) {
            val saved = notes.addWorkDigests(key.source, key.id, fresh).body!!
            fresh.zip(saved).forEach { (digest, row) -> ids[digest] = row.id }
        }
        return mapOf("ids" to entries.map(ids::getValue), "created" to fresh.size)
    }

    private companion object {
        const val PAGE_SIZE = 10
    }
}
