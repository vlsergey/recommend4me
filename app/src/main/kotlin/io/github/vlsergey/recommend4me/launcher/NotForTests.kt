package io.github.vlsergey.recommend4me.launcher

/**
 * WHAT NO TEST RUNS, AS IT CANNOT RUN IN ONE (owner, 2026-12-03: "the launcher and the stop are left out of the tests,
 * marked; such must be the fewest"): the start of the process with its plugins, and its end — a test runs in an
 * application started by its framework, and ends it never. The check of the methods no test calls passes such a class
 * by, and every class nested in it (the root's uncalledMethods); of a file (`@file:NotForTests`), its class of what is
 * declared at its top too. Whatever a test can reach otherwise is tested, not marked.
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FILE)
@Retention(AnnotationRetention.BINARY)
annotation class NotForTests
