package io.github.vlsergey.recommend4me.source.ao3

import io.github.vlsergey.recommend4me.source.SiteHttp
import io.github.vlsergey.recommend4me.source.Source
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.web.client.RestClient

/**
 * archiveofourown.org as a source, asking the site by the client of the sites the application gives, if any
 * ([SiteHttp]).
 */
@AutoConfiguration
class Ao3AutoConfiguration {
    @Bean
    fun ao3(sites: ObjectProvider<RestClient.Builder>): Source = Ao3(sites.getIfAvailable(SiteHttp::builder).build())
}
