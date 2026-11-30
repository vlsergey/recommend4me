package io.github.vlsergey.recommend4me.source.f95zone

import io.github.vlsergey.recommend4me.source.Source
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Bean

@AutoConfiguration
class F95ZoneAutoConfiguration {
    @Bean fun f95zone(): Source = F95Zone()
}
