package io.github.vlsergey.recommend4me.suggestion

/**
 * THE OTHER FACETS' VALUES AS THE CONTEXT OF A FACET'S WORKS: of every work, in the order of the task's rows, the
 * columns of its values ([of]); [keys] — the column's value, "facet\u0001key" ([SuggestionTask.context],
 * [SuggestionTask.contextKeys]).
 */
internal class TaskContext(val of: List<IntArray>, val keys: List<String>) {
    companion object {
        /**
         * The context of the works whose columns are given by their keys ([rows]): every key one column, in the order
         * the works first have them. Of the works of a request, read by the columns of the layout fitted last: every
         * value of their own kept.
         */
        fun ofKeys(rows: List<List<String>>): TaskContext {
            val names = ArrayList<String>()
            val number = HashMap<String, Int>()
            // A column once a work, in the order of its keys, none boxed: a work's row of the last of them seen
            var seenIn = IntArray(START) { -1 }
            val numbered = rows.mapIndexed { r, row ->
                val out = IntArray(row.size)
                var n = 0
                for (k in row) {
                    val c = number.getOrPut(k) { names.add(k).let { names.size - 1 } }
                    if (c >= seenIn.size) {
                        val had = seenIn.size
                        seenIn = seenIn.copyOf(maxOf(c + 1, had * 2)).also { it.fill(-1, had) }
                    }
                    if (seenIn[c] == r) continue
                    seenIn[c] = r
                    out[n++] = c
                }
                out.copyOf(n)
            }
            return TaskContext(numbered, names)
        }

        /**
         * The reading has numbered the values of all facets. Leave the facet itself out and number the rest in first
         * encounter order, translating each reading number only once, even for a sparse dictionary.
         */
        fun of(made: WorksRead.Context, facet: String): TaskContext {
            val own = made.places[facet] ?: -1
            val local = IntArray(made.names.size) { -1 }
            val names = ArrayList<String>()
            val number = HashMap<String, Int>()
            val seen = IntArray(local.size) { -1 }
            val rows =
                made.of.mapIndexed { r, work ->
                    if (work == null) return@mapIndexed EMPTY
                    var size = 0
                    work.forEachIndexed { k, part -> if (k != own && part != null) size += part.size }
                    val row = IntArray(size)
                    var n = 0
                    work.forEachIndexed { k, part ->
                        if (k != own && part != null)
                            for (v in part) {
                                var c = local[v]
                                if (c < 0) {
                                    val key = made.names[v]
                                    c =
                                        number.getOrPut(key) {
                                            names.add(key)
                                            names.lastIndex
                                        }
                                    local[v] = c
                                }
                                if (seen[c] != r) {
                                    seen[c] = r
                                    row[n++] = c
                                }
                            }
                    }
                    if (n == size) row else row.copyOf(n)
                }
            return TaskContext(rows, names)
        }

        /** Only a reader of a site's line needs the keys of the context as strings. */
        fun keysOf(made: WorksRead.Context, facet: String): List<List<String>> {
            val own = made.places[facet]
            return made.of.map { work ->
                if (work == null) return@map emptyList()
                val out = ArrayList<String>()
                work.forEachIndexed { k, part ->
                    if (k != own && part != null) part.forEach { out += made.names[it] }
                }
                out
            }
        }

        private val EMPTY = IntArray(0)

        /** The room for the columns first seen of the works: memory, not meaning. */
        private const val START = 256
    }
}
