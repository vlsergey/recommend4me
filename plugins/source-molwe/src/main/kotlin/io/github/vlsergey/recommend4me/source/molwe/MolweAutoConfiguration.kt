package io.github.vlsergey.recommend4me.source.molwe

import io.github.vlsergey.recommend4me.source.Source
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.web.client.RestClient

/** molwe.ru as a source, asking the site by the client of the sites the application gives (SiteClient). */
@AutoConfiguration
class MolweAutoConfiguration {
    @Bean fun molwe(sites: RestClient): Source = Molwe(sites)
}
