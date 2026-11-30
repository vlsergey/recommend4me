package io.github.vlsergey.recommend4me.source.aff

import io.github.vlsergey.recommend4me.source.SiteHttp
import io.github.vlsergey.recommend4me.source.Source
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.web.client.RestClient

/**
 * adult-fanfiction.org as a source, asking the site by the client of the sites the application gives, if any
 * ([SiteHttp]).
 */
@AutoConfiguration
class AffAutoConfiguration {
    @Bean
    fun aff(sites: ObjectProvider<RestClient.Builder>): Source = Aff(sites.getIfAvailable(SiteHttp::builder).build())
}
