package io.github.vlsergey.recommend4me.setvector

import io.github.vlsergey.recommend4me.plugin.Plugins
import io.github.vlsergey.recommend4me.vector.Vectors
import java.util.Base64
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.bind.DefaultValue

/**
 * The directions of the sets as the configuration keeps them (`recommend4me/set-directions.yaml` among the
 * application's resources, [io.github.vlsergey.recommend4me.plugin.PluginConfiguration]): of every content type by its
 * id.
 */
@ConfigurationProperties("recommend4me.set-directions")
class SetDirectionSettings(@DefaultValue val types: Map<String, TypeDirectionSettings>)

/**
 * The directions of the sets of a type: when they were computed — an instant —, and of every encoder of the members by
 * its id, of every kind of set by its name in small letters.
 */
class TypeDirectionSettings(
    val computed: String,
    @DefaultValue val encoders: Map<String, Map<String, DirectionSettings>>,
)

/**
 * The directions of a kind of sets: the centre of the members and every direction, each in half precision,
 * little-endian, in Base64, and the spread of the members along each.
 */
class DirectionSettings(val centre: String, val directions: List<String>, val scales: FloatArray)

/** The directions of a kind of sets in use: the id the set vectors made by them carry, the encoder of the members. */
class KeptDirections(val id: Long, val encoder: String, val embedding: SetEmbedding)

/**
 * THE DIRECTIONS OF THE SETS OF A CONTENT TYPE, A CONSTANT OF THE TYPE AND THE KIND OF SET (owner, 2026-12-16: "a
 * constant of the type and the field", as the centres of the sites' full-text vectors are of the site,
 * [io.github.vlsergey.recommend4me.fulltext.FullTextCentres]): the principal components of a sample of the members of
 * the sets of every site of the type — the reviews, the screenshots —, their centre and the spread along each, computed
 * outside the application by `tools/set-directions` of the owner's data and kept in the application's configuration
 * ([SetDirectionSettings]), by the encoder of the members. One space of every site of the type: the model of the grade
 * and of interest, one of the type, reads the set of a work of several sites made of the members of all of them
 * ([SetVectors]). Changed with a version of the application alone, whose migration asks every set made by those of
 * before to be made again ([SetVectorMaking]); the vectors carry the id of the directions they were made by, of their
 * date. Of a type, an encoder or a kind none was computed of, none: no set made.
 */
class SetDirections(
    private val type: String,
    private val settings: SetDirectionSettings,
    private val plugins: Plugins,
) {

    /** The directions of [kind] by the encoder of its members in use. */
    fun find(kind: SetKind): KeptDirections? {
        val of = settings.types[type] ?: return null
        return kind.encoderIn(plugins)?.let { encoder ->
            of.encoders[encoder]?.get(kind.name.lowercase())?.let { kept ->
                val embedding = SetEmbedding(halves(kept.centre), kept.directions.map(::halves), kept.scales)
                KeptDirections(Vectors.keyOf("$type:${kind.key}:$encoder:${of.computed}"), encoder, embedding)
            }
        }
    }

    /** The ids of the directions in use, by kind. */
    fun ids(): Map<SetKind, Long> = SetKind.entries.mapNotNull { kind -> find(kind)?.let { kind to it.id } }.toMap()

    private fun halves(base64: String): FloatArray = Vectors.fromHalf(Base64.getDecoder().decode(base64))
}
