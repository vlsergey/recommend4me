package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.database.WholeReads

/**
 * [body] given what reads a whole table, as the queue gives it to a work reading everything: what a test checks of a
 * whole table, or a part of a work it runs by itself, reads through it. The tests' alone — in the application the queue
 * gives it ([io.github.vlsergey.recommend4me.task.Tasks]).
 */
fun <T> wholly(body: (WholeReads) -> T): T = WholeReads.given(body)
