package io.github.vlsergey.recommend4me.suggestion

import io.github.vlsergey.recommend4me.encoder.TextEncoder
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.tag.TagHierarchy
import io.github.vlsergey.recommend4me.value.ValueKey
import java.time.Instant
import java.util.stream.IntStream

/**
 * The two inputs to [WorksPrint] for every work. Sort the schema once per fit. The portion's workers prepare the bytes
 * independently and the caller feeds them to each digest in work order.
 */
internal class WorkBases(private val facet: String, fields: List<String>) {
    private val order = fields.distinct().sorted()

    class Row(val own: ByteArray, val others: ByteArray)

    /**
     * Prepare only the site's values with the user's corrections and the tag hierarchy. Keep predictions out of the
     * fingerprint as in [FacetBasis.of]. Read the dates once, before starting parallel work.
     */
    fun of(store: SourceStore, encoder: TextEncoder, read: WorksRead, changed: Map<Long, Instant>): Array<Row> {
        val ids = read.ids
        val schema = store.schema
        val hierarchies = read.hierarchies
        val encoderId = encoder.id
        val site = read.siteKeys
        val corrections = read.corrections
        val out = arrayOfNulls<Row>(ids.size)
        IntStream.range(0, ids.size).parallel().forEach { i ->
            val id = ids[i]
            val values =
                TagHierarchy.corrected(
                    ModelValues.of(schema, site[id].orEmpty(), null),
                    corrections[id].orEmpty(),
                    hierarchies,
                    store.singleFacets,
                )
            out[i] = row(id, encoderId, changed[id]?.toEpochMilli() ?: 0, values)
        }
        return out.requireNoNulls()
    }

    /** Keep the existing UTF-8 representation, including empty values and the two different prefixes. */
    fun row(id: Long, encoder: String, changed: Long, fields: Map<String, List<ValueKey>>): Row {
        val own = StringBuilder().append(id).append(':').append(encoder).append('@').append(changed).append(':')
        val others = StringBuilder().append(id).append(':')
        val prefix = others.length
        for (key in order) {
            val values = fields[key] ?: continue
            val dest = if (key == facet) own else others
            if (dest === others && others.length > prefix) others.append(';')
            dest.append(key).append('=')
            if (values.size == 1) dest.append(values[0].text)
            else Array(values.size) { values[it].text }.apply { sort() }.joinTo(dest, "+")
        }
        return Row(own.toString().toByteArray(), others.toString().toByteArray())
    }
}
