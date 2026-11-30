package io.github.vlsergey.recommend4me.source.fanficsme

import io.github.vlsergey.recommend4me.source.SiteHttp
import io.github.vlsergey.recommend4me.source.Source
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.web.client.RestClient

/** fanfics.me as a source, asking the site by the client of the sites the application gives, if any ([SiteHttp]). */
@AutoConfiguration
class FanficsMeAutoConfiguration {
    @Bean
    fun fanficsMe(sites: ObjectProvider<RestClient.Builder>): Source =
        FanficsMe(sites.getIfAvailable(SiteHttp::builder).build())
}
