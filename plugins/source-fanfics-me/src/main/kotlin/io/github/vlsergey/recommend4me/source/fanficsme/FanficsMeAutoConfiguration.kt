package io.github.vlsergey.recommend4me.source.fanficsme

import io.github.vlsergey.recommend4me.source.Source
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.web.client.RestClient

/** fanfics.me as a source, asking the site by the client of the sites the application gives (SiteClient). */
@AutoConfiguration
class FanficsMeAutoConfiguration {
    @Bean fun fanficsMe(sites: RestClient): Source = FanficsMe(sites)
}
