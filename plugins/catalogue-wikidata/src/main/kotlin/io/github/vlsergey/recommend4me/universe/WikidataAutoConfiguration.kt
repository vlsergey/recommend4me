package io.github.vlsergey.recommend4me.universe

import io.github.vlsergey.recommend4me.source.SiteHttp
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.web.client.RestClient
import tools.jackson.databind.json.JsonMapper

/** Wikidata as a catalogue, asked by the client of the sites the application gives, if any ([SiteHttp]). */
@AutoConfiguration
class WikidataAutoConfiguration {
    /** Of its own class: a catalogue of universes and of tags both */
    @Bean
    fun wikidataCatalogue(json: JsonMapper, sites: ObjectProvider<RestClient.Builder>): WikidataCatalogue =
        WikidataCatalogue(json, SiteHttp.client(sites))
}
