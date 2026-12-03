package io.github.vlsergey.recommend4me.universe

import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.web.client.RestClient

/** Wikidata as a catalogue, asked by the client of the sites the application gives (SiteClient). */
@AutoConfiguration
class WikidataAutoConfiguration {
    /** Of its own class: a catalogue of universes and of tags both */
    @Bean fun wikidataCatalogue(sites: RestClient): WikidataCatalogue = WikidataCatalogue(sites)
}
