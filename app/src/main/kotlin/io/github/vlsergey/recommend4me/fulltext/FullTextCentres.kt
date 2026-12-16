package io.github.vlsergey.recommend4me.fulltext

import io.github.vlsergey.recommend4me.plugin.Plugins
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.bind.DefaultValue
import org.springframework.stereotype.Service

/**
 * The centres of a site's full-text vectors: of the windows of its [chapters], and of each of its texts searched by
 * meaning by its key ([texts]) — a text of no centre of its own turned as it is.
 */
class SiteCentres(val chapters: FullTextCentre, private val texts: Map<String, FullTextCentre>) {
    /** The centre of the site's text [key]. */
    fun text(key: String): FullTextCentre = texts[key] ?: FullTextCentre.none

    companion object {
        /** The centres of a site never computed: none, its vectors turned as they are. */
        val none = SiteCentres(FullTextCentre.none, emptyMap())
    }
}

/**
 * The centres of the sites' full-text vectors as the configuration keeps them (`recommend4me/full-text-centres.yaml` of
 * every site's plugin, [io.github.vlsergey.recommend4me.plugin.PluginConfiguration]): of every site by its id, when
 * they were computed and, of every encoder of windows by its windows' key, the centre of the chapters and of every text
 * searched by meaning.
 */
@ConfigurationProperties("recommend4me.full-text")
class FullTextCentreSettings(@DefaultValue val centres: Map<String, SiteCentreSettings>)

/** The centres of a site: when computed, and of every encoder of windows its own. */
class SiteCentreSettings(val computed: String, @DefaultValue val encoders: Map<String, EncoderCentreSettings>)

/** The centres of a site by an encoder of windows: of its chapters' windows, and of every text by its key. */
class EncoderCentreSettings(val chapters: CentreSettings?, @DefaultValue val texts: Map<String, CentreSettings>)

/** A centre: its numbers. */
class CentreSettings(val centre: FloatArray)

/**
 * THE CENTRES OF THE SITES' FULL-TEXT VECTORS, what every window's full-text vector is made by ([FullTextVectors]): a
 * constant of every site (owner, 2026-12-16: "the site is not added out of nowhere: it is a constant of the SITE, not
 * of the user's data"), computed outside the application by `tools/full-text-centres` of all the vectors of the owner's
 * data and kept in the configuration of the site's plugin ([FullTextCentreSettings]) — the mean of the windows of its
 * chapters, and of every text searched by meaning its own: they are far apart, 0.26–0.33, where the sites' own differ
 * by 0.09 (2026-12-16) —, by the encoder of the windows. Of a site, an encoder or a kind of text none was computed of,
 * none: the vectors turned as they are.
 */
@Service
class FullTextCentres(private val plugins: Plugins, private val settings: FullTextCentreSettings) {

    /** The centres of the site [source] by the encoder of the windows of now. */
    fun of(source: String): SiteCentres {
        val site = settings.centres[source]
        val encoder = plugins.textEncoder()?.windowsId?.let { site?.encoders?.get(it) }
        if (site == null || encoder == null) return SiteCentres.none
        val centre = { kind: String, c: CentreSettings ->
            FullTextCentre("$source:$kind:${site.computed}", c.centre)
        }
        return SiteCentres(
            encoder.chapters?.let { centre(CHAPTERS, it) } ?: FullTextCentre.none,
            encoder.texts.mapValues { (key, c) -> centre(key, c) },
        )
    }

    private companion object {
        /** The kind of the centre of the windows of the chapters, in its key. */
        const val CHAPTERS = "chapters"
    }
}
