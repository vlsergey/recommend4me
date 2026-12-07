package io.github.vlsergey.recommend4me.clock

import java.time.Clock
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * THE APPLICATION'S CLOCK: what time it is to a decision that waits days — an entry a catalogue did not answer of,
 * asked again a day later ([io.github.vlsergey.recommend4me.universe.EntryReading]). The tests move one of their own.
 */
@Configuration
class ApplicationClock {
    @Bean fun clock(): Clock = Clock.systemUTC()
}
