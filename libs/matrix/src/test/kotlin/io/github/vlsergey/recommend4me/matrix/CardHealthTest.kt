package io.github.vlsergey.recommend4me.matrix

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

/**
 * The card lost to a process is told once, whoever finds it after the first told the same loss; whoever listens is told
 * of it — at once when it was lost before they listened —, and every piece of work after it goes on the processor. A
 * health of its own, not the process's: the process's card stays its own.
 */
class CardHealthTest {
    @Test
    fun `the card lost is told once, to whoever listens before and after, every work after it refused the card`() {
        val health = CardHealth()
        health.check()
        val before = ArrayList<CardLoss>()
        health.whenLost { before += it }

        val first = health.lose(ILLEGAL_ADDRESS, "the card's free memory asked")
        val again = health.lose(LAUNCH_FAILED, "the card's free memory asked again")

        assertEquals(1, before.size, "told once")
        assertEquals(ILLEGAL_ADDRESS, before.single().status)
        assertEquals("the card is lost to the process: CUDA error 700 of the card's free memory asked", again.message)
        val after = ArrayList<CardLoss>()
        health.whenLost { after += it }
        assertSame(before.single(), after.single(), "a listener after the loss told of it at once")
        assertEquals(first.message, assertFailsWith<CardLost> { health.check() }.message)
    }

    private companion object {
        /** CUDA's illegal access of memory: a sticky error. */
        const val ILLEGAL_ADDRESS = 700

        /** CUDA's launch failed: another error, after the card is lost. */
        const val LAUNCH_FAILED = 719
    }
}
