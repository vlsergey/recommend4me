package io.github.vlsergey.recommend4me.source.aff

import io.github.vlsergey.recommend4me.source.Source
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.web.client.RestClient

/** adult-fanfiction.org as a source, asking the site by the client of the sites the application gives (SiteClient). */
@AutoConfiguration
class AffAutoConfiguration {
    @Bean fun aff(sites: RestClient): Source = Aff(sites)
}
