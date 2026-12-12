package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.value.ValueKey
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * THE CHANCES OF THE FACETS BEFORE ONE IN THE CHAIN, MADE ONCE FOR ONE FITTING OF IT (owner, 2026-12-12). Every walk of
 * a facet's pass — the walk of its values, those of its suggester's fitting, that of its chances — goes over the same
 * works in the same portions ([WorkPasses.forEachPortion]), and what the models before it give them stays the same
 * through the fitting: those models are fitted already. Made of a portion the first time it is walked
 * ([FacetChain.before]) — two thirds of the time of a walk: of ficbook's languages, five walks over 1.37 million works,
 * 20 minutes — they are kept packed for the walks after, and let go with the pass ([FacetPass]).
 *
 * Kept of every work and every facet what a facet after it reads of them and nothing more: the values given
 * ([ModelValues.given]) and, of a facet of one value, the likeliest one besides ([ModelValues.likeliest]) — what the
 * works' context, their universes and their characters are made of. A chance kept in 16 bits, whether it is likely told
 * as it was: the order of the values alone is read of it.
 */
internal class ChancesBefore(private val store: SourceStore) {
    /** The chances of the works of one portion, by the [ids] of the portion in their order, packed ([pack]). */
    private class Kept(val ids: LongArray, val bytes: ByteArray)

    /** The portions kept, by the first work of each. */
    private val kept = HashMap<Long, Kept>()

    /** The places of the facets in the schema: a facet written by its place. */
    private val places = store.schema.facets.withIndex().associate { (k, f) -> f.key to k }

    /** The bytes kept of every portion: what the fitting holds of them. */
    var bytes = 0L
        private set

    /** Whether the chances of the portion of the works [ids] are kept. */
    fun has(ids: List<Long>): Boolean = find(ids) != null

    private fun find(ids: List<Long>): Kept? =
        ids.firstOrNull()
            ?.let { kept[it] }
            ?.takeIf { k -> k.ids.size == ids.size && ids.indices.all { k.ids[it] == ids[it] } }

    /** The chances [made] of the portion of the works [ids] kept, what a facet after reads of them alone. */
    fun keep(ids: List<Long>, made: WorkChances) {
        if (ids.isEmpty()) return
        val packed = pack(ids, made)
        kept[ids.first()] = Kept(ids.toLongArray(), packed)
        bytes += packed.size
    }

    /** The chances kept of the portion of the works [ids]: as [keep] was handed them, but what no facet after reads. */
    fun of(ids: List<Long>): MadeChances {
        val k = checkNotNull(find(ids)) { "${store.id}: no chances kept of the portion of ${ids.firstOrNull()}" }
        val facets = store.schema.facets
        val made = MadeChances()
        DataInputStream(ByteArrayInputStream(k.bytes)).use { input ->
            k.ids.forEach { id ->
                repeat(readNumber(input).toInt()) {
                    val facet = facets[readNumber(input).toInt()].key
                    val chances = Array(readNumber(input).toInt()) { readChance(input, id, facet) }
                    made.getOrPut(id) { HashMap() }[facet] = FewChances(chances)
                }
            }
        }
        return made
    }

    private fun pack(ids: List<Long>, made: WorkChances): ByteArray {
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
     * Of a work's [chances] of the [facet], what a facet after it reads: those given, and of a facet of one value the
     * likeliest the work has not besides — the likeliest first, as they are read.
     */
    private fun readAfter(facet: String, chances: Map<ValueKey, Chance>): List<Chance> {
        val open = chances.values.filter { !it.had }
        val given = open.filter { it.drafted || it.likely }
        val single = store.schema.facets.getOrNull(places.getValue(facet))?.single == true
        val likeliest = if (single) open.maxByOrNull { it.chance } else null
        return (given + listOfNotNull(likeliest)).distinct().sortedByDescending { it.chance }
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

    private companion object {
        /** The kinds of the keys, the lowest bits of a chance's flags. */
        const val TAG = 0
        const val UNIVERSE = 1
        const val CHARACTER = 2
        const val PAIRING = 3
        const val WORD = 4
        const val KIND = 7

        /** The chance is likely ([Chance.likely]). */
        const val LIKELY = 8

        /** The value is a draft ([Chance.draftedFrom] follows). */
        const val DRAFTED = 16

        /** The bits of a number written a byte at a time, and the bit telling that another byte follows. */
        const val SEVEN_BITS = 0x7F
        const val MORE = 0x80
        const val BITS_A_BYTE = 7

        /** A number of either sign written a few bytes at a time: of the small numbers of the keys, two or three. */
        fun writeNumber(out: DataOutputStream, n: Long) {
            // Its sign the lowest bit: the small negative numbers stay short
            var rest = (n shl 1) xor (n shr Long.SIZE_BITS - 1)
            while (rest and SEVEN_BITS.toLong().inv() != 0L) {
                out.writeByte(((rest and SEVEN_BITS.toLong()).toInt()) or MORE)
                rest = rest ushr BITS_A_BYTE
            }
            out.writeByte(rest.toInt())
        }

        fun readNumber(input: DataInputStream): Long {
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
    }
}
