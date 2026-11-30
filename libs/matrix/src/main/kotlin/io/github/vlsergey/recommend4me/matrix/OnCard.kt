package io.github.vlsergey.recommend4me.matrix

/**
 * THE WORK OF A CLASS IS ON THE VIDEO CARD: an implementation made only when the process has a card ([Cublas.open]
 * opened it, [CardHealth] has not lost it) — of an interface or a way whose other implementation is the processor's.
 * The tests where there is no card (CI) never reach it: the check of the methods no test calls passes such a class by,
 * and every class nested in it (the root's uncalledMethods); of a file of the card's work alone (`@file:OnCard`), its
 * class of what is declared at its top too. Of the card's work alone: a class that works on the card and the processor
 * alike is no such class — its card's part is one of its own.
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FILE) @Retention(AnnotationRetention.BINARY) annotation class OnCard
