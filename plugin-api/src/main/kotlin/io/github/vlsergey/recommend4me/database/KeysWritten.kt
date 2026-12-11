package io.github.vlsergey.recommend4me.database

import org.jooq.Condition
import org.jooq.Field
import org.jooq.impl.DSL

/**
 * THE ROWS WHOSE COLUMN IS ONE OF MANY KEYS, the keys written into the statement, never bound: `a IN (1, 2, …)`. Bound
 * as parameters — `a IN (?, ?, …)`, as jOOQ binds a list — H2 2.4 finds the rows by the index and then compares every
 * row found with the whole list, one key after another: the facets of a portion of 10 000 works, 200 000 rows, 3.5–8 s
 * (2026-12-11, `ConditionInList` in every sample of the fitting of the fields' models). Written as constants the list
 * is a set H2 looks every row up in: the same rows 7 ms. Every list of keys of a statement of H2 is so — of one column
 * [oneOf], of two [pairsOneOf].
 */
fun <T> Field<T>.oneOf(keys: Collection<T>): Condition = `in`(keys.distinct().map { DSL.inline(it, this) })

/** The rows whose pair of columns [first] and [second] is one of [pairs], written as [oneOf] writes its keys. */
fun <A, B> pairsOneOf(first: Field<A>, second: Field<B>, pairs: Collection<Pair<A, B>>): Condition =
    DSL.row(first, second).`in`(pairs.distinct().map { (a, b) -> DSL.row(DSL.inline(a, first), DSL.inline(b, second)) })
