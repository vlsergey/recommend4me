package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.value.ValueKey
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * THE CHANCES OF THE FACETS BEFORE ONE IN THE CHAIN OF THE WORKS OF A PORTION, MADE ONCE FOR ONE FITTING OF IT (owner,
 * 2026-12-12). The walks of a facet's fitting go over the same works in the same portions
 * ([WorkPasses.forEachPortion]), and what the models before it give them stays the same through the fitting: those
 * models are fitted already. Made of a portion as the walk of the works' values reads it ([FacetChain.before]) — two
 * thirds of the time of a walk: of ficbook's languages, five walks over 1.37 million works, 20 minutes —, they are
 * packed and handed to the walk that makes the facet's task of the portion ([FacetPass.prepared]), which lets them go.
 *
 * Kept of every work and every facet what a facet after it reads of them and nothing more: the values given
 * ([ModelValues.given]) and, of a facet of one value, the likeliest one besides ([ModelValues.likeliest]) — what the
 * works' context, their universes and their characters are made of. A chance kept in 16 bits, whether it is likely told
 * as it was: the order of the values alone is read of it.
 */
internal class ChancesBefore private constructor(private val ids: LongArray, private val packed: ByteArray) {
    /** The bytes the chances are kept in. */
    val bytes: Int
        get() = packed.size

    /** The chances as they were packed ([packed]), but what no facet after reads. */
    fun unpacked(store: SourceStore): MadeChances {
        val facets = store.schema.facets
        val made = MadeChances()
        DataInputStream(ByteArrayInputStream(packed)).use { input ->
            ids.forEach { id ->
                repeat(readNumber(input).toInt()) {
                    val facet = facets[readNumber(input).toInt()].key
                    val chances = Array(readNumber(input).toInt()) { readChance(input, id, facet) }
                    made.getOrPut(id) { HashMap() }[facet] = FewChances(chances)
                }
            }
        }
        return made
    }

    /** The chances of the facets of a [store] packed: of every facet its place in the schema. */
    private class Packing(private val store: SourceStore) {
        private val places = store.schema.facets.withIndex().associate { (k, f) -> f.key to k }

        /** The facets of one value: of each, the likeliest value a work has not is read after besides. */
        private val single = store.schema.facets.filter { it.single }.mapTo(HashSet()) { it.key }

        fun pack(ids: List<Long>, made: WorkChances): ByteArray {
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).use { out ->
                ids.forEach { id ->
                    val read =
                        made[id].orEmpty().mapNotNull { (facet, chances) ->
                            places[facet]
                                ?.let { place -> place to readAfter(facet, chances) }
                                ?.takeIf { it.second.isNotEmpty() }
                        }
                    writeNumber(out, read.size.toLong())
                    read.forEach { (place, chances) ->
                        writeNumber(out, place.toLong())
                        writeNumber(out, chances.size.toLong())
                        chances.forEach { writeChance(out, it) }
                    }
                }
            }
            return bytes.toByteArray()
        }

        /**
         * Of a work's [chances] of the [facet], what a facet after it reads: those given, and of a facet of one value
         * the likeliest the work has not besides — the likeliest first, as they are read.
         */
        private fun readAfter(facet: String, chances: Map<ValueKey, Chance>): List<Chance> {
            // One walk over the chances, a work's dozens of every facet of every work of the portion
            val out = ArrayList<Chance>()
            var likeliest: Chance? = null
            for (c in chances.values) {
                if (c.had) continue
                if (ModelValues.isGiven(c)) out += c
                if (likeliest == null || c.chance > likeliest.chance) likeliest = c
            }
            if (facet in single && likeliest != null && !ModelValues.isGiven(likeliest)) out += likeliest
            out.sortByDescending { it.chance }
            return out
        }
    }

    companion object {
        /** The chances [made] of the works [ids] of a portion of the [store] packed: what a facet after reads alone. */
        fun packed(store: SourceStore, ids: List<Long>, made: WorkChances) =
            ChancesBefore(ids.toLongArray(), Packing(store).pack(ids, made))

        /** The kinds of the keys, the lowest bits of a chance's flags. */
        private const val TAG = 0
        private const val UNIVERSE = 1
        private const val CHARACTER = 2
        private const val PAIRING = 3
        private const val WORD = 4
        private const val KIND = 7

        /** The chance is likely ([Chance.likely]). */
        private const val LIKELY = 8

        /** The value is a draft ([Chance.draftedFrom] follows). */
        private const val DRAFTED = 16

        /** The bits of a number written a byte at a time, and the bit telling that another byte follows. */
        private const val SEVEN_BITS = 0x7F
        private const val MORE = 0x80
        private const val BITS_A_BYTE = 7

        /** A number of either sign written a few bytes at a time: of the small numbers of the keys, two or three. */
        private fun writeNumber(out: DataOutputStream, n: Long) {
            // Its sign the lowest bit: the small negative numbers stay short
            var rest = (n shl 1) xor (n shr Long.SIZE_BITS - 1)
            while (rest and SEVEN_BITS.toLong().inv() != 0L) {
                out.writeByte(((rest and SEVEN_BITS.toLong()).toInt()) or MORE)
                rest = rest ushr BITS_A_BYTE
            }
            out.writeByte(rest.toInt())
        }

        private fun readNumber(input: DataInputStream): Long {
            var rest = 0L
            var shift = 0
            while (true) {
                val b = input.readUnsignedByte()
                rest = rest or ((b and SEVEN_BITS).toLong() shl shift)
                if (b and MORE == 0) break
                shift += BITS_A_BYTE
            }
            return (rest ushr 1) xor -(rest and 1)
        }

        private fun writeChance(out: DataOutputStream, c: Chance) {
            val key = c.key
            val kind =
                when (key) {
                    is ValueKey.Tag -> TAG
                    is ValueKey.Universe -> UNIVERSE
                    is ValueKey.Character -> CHARACTER
                    is ValueKey.Pairing -> PAIRING
                    is ValueKey.Word -> WORD
                }
            val flags = kind or (if (c.likely) LIKELY else 0) or (if (c.drafted) DRAFTED else 0)
            out.writeByte(flags)
            when (key) {
                is ValueKey.Tag -> writeNumber(out, key.tag)
                is ValueKey.Universe -> writeNumber(out, key.universe)
                is ValueKey.Character -> writeNumber(out, key.character)
                is ValueKey.Pairing -> {
                    writeNumber(out, key.pairing.first)
                    writeNumber(out, key.pairing.second)
                }
                is ValueKey.Word -> out.writeUTF(key.text)
            }
            out.writeShort(java.lang.Float.floatToFloat16(c.chance.toFloat()).toInt())
            c.draftedFrom?.let(out::writeUTF)
        }

        private fun readChance(input: DataInputStream, id: Long, facet: String): Chance {
            val flags = input.readUnsignedByte()
            val key =
                when (flags and KIND) {
                    TAG -> ValueKey.Tag(readNumber(input))
                    UNIVERSE -> ValueKey.Universe(readNumber(input))
                    CHARACTER -> ValueKey.Character(readNumber(input))
                    PAIRING -> ValueKey.Pairing(readNumber(input), readNumber(input))
                    else -> ValueKey.Word(input.readUTF())
                }
            val chance = java.lang.Float.float16ToFloat(input.readShort()).toDouble()
            val draftedFrom = if (flags and DRAFTED != 0) input.readUTF() else null
            return Chance(id, facet, key, had = false, chance, draftedFrom, likely = flags and LIKELY != 0)
        }
    }
}
