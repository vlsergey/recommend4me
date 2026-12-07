package io.github.vlsergey.recommend4me.clock

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * THE CLOCK OF THE TESTS: the time of the world, moved ahead as a scenario says days pass ([move]) and put back after
 * it ([reset]) — the one application of the tests is every scenario's.
 */
class MovingClock : Clock() {
    /** How far ahead of the world's time it is. */
    @Volatile private var ahead: Duration = Duration.ZERO

    fun move(by: Duration) {
        ahead += by
    }

    fun reset() {
        ahead = Duration.ZERO
    }

    override fun instant(): Instant = Instant.now().plus(ahead)

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = Clock.offset(Clock.system(zone), ahead)
}
