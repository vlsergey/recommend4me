package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.matrix.HalfMatrix
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.ints
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.lists
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.longs
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.matrix
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.strings
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.writeInts
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.writeLists
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.writeLongs
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.writeMatrix
import io.github.vlsergey.recommend4me.suggestion.TaskFileArrays.writeStrings
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.IdentityHashMap
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * A [SuggestionTask] kept in a file whole, as the application handed it to a suggester: a fitting of real data, made
 * again and measured apart from the application — a profile of it, a change of the model tried on it — as often as
 * needed, without waiting for the data to change.
 */
object SuggestionTaskFile {
    /**
     * The format written and read: the items by the application's numbers, an input block of the items that have it
     * alone with the item of every row, the arrays of the allowed and of the names' rivals once each, the keys of the
     * folds of the items (9: their works'). A file of an older format is written again of the data (owner, 2026-12-03:
     * what no test reads is no code of ours).
     */
    private const val FORMAT = 9

    fun write(task: SuggestionTask, file: Path) {
        Files.createDirectories(file.parent)
        DataOutputStream(GZIPOutputStream(Files.newOutputStream(file)).buffered()).use { out ->
            out.writeInt(FORMAT)
            writeLongs(out, task.itemIds)
            out.writeInt(task.inputs.size)
            task.inputs.forEach { b ->
                out.writeUTF(b.name)
                writeMatrix(out, b.vectors)
                writeInts(out, b.rows)
            }
            writeMatrix(out, task.values)
            writeStrings(out, task.valueKeys)
            listOf(task.assigned, task.confirmed, task.rejected, task.context, task.examples).forEach {
                writeLists(out, it)
            }
            writeStrings(out, task.contextKeys)
            // Every array of the allowed once, each item by its number: one of thousands of characters for every work
            // of a universe
            val allowed = IdentityHashMap<IntArray, Int>()
            task.allowed.forEach { a -> if (a != null) allowed.putIfAbsent(a, allowed.size) }
            out.writeInt(allowed.size)
            allowed.entries.sortedBy { it.value }.forEach { writeInts(out, it.key) }
            out.writeInt(task.allowed.size)
            task.allowed.forEach { a -> out.writeInt(a?.let(allowed::getValue) ?: -1) }
            out.writeInt(task.groupings.size)
            task.groupings.forEach { g ->
                out.writeUTF(g.name)
                writeStrings(out, g.groups)
                writeLists(out, g.of)
            }
            out.writeDouble(task.lackWeight)
            // Every array of values the names are judged among once, each name by its number
            val among = IdentityHashMap<IntArray, Int>()
            task.hints.forEach { among.putIfAbsent(it.among, among.size) }
            out.writeInt(among.size)
            among.entries.sortedBy { it.value }.forEach { writeInts(out, it.key) }
            out.writeInt(task.hints.size)
            task.hints.forEach { h ->
                out.writeInt(h.value)
                out.writeInt(among.getValue(h.among))
            }
            writeMatrix(out, task.hintTexts)
            writeLists(out, task.drafts)
            out.writeDouble(task.draftWeight)
            writeLists(out, task.barred)
            writeLongs(out, task.foldKeys)
        }
    }

    fun read(file: Path): SuggestionTask =
        DataInputStream(GZIPInputStream(Files.newInputStream(file)).buffered()).use { input ->
            val format = input.readInt()
            check(format == FORMAT) { "$file: a task of format $format, not $FORMAT: write it again" }
            val itemIds = longs(input)
            val inputs =
                List(input.readInt()) { InputBlock(input.readUTF(), HalfMatrix.of(matrix(input)), ints(input)) }
            val values = matrix(input)
            val valueKeys = strings(input)
            val assigned = lists(input)
            val confirmed = lists(input)
            val rejected = lists(input)
            val context = lists(input)
            val examples = lists(input)
            val contextKeys = strings(input)
            val arrays = List(input.readInt()) { ints(input) }
            val allowed = List(input.readInt()) { input.readInt().takeIf { it >= 0 }?.let(arrays::get) }
            val groupings = List(input.readInt()) { ValueGrouping(input.readUTF(), strings(input), lists(input)) }
            val lackWeight = input.readDouble()
            val among = List(input.readInt()) { ints(input) }
            val hints = List(input.readInt()) { NameHint(input.readInt(), among[input.readInt()]) }
            val hintTexts = matrix(input)
            val drafts = lists(input)
            val draftWeight = input.readDouble()
            val barred = lists(input)
            val foldKeys = longs(input)
            SuggestionTask(
                itemIds,
                inputs,
                values,
                valueKeys,
                assigned,
                confirmed,
                rejected,
                context,
                contextKeys,
                allowed,
                groupings,
                lackWeight,
                examples,
                hints,
                hintTexts,
                drafts,
                draftWeight,
                barred,
                foldKeys,
            )
        }
}
