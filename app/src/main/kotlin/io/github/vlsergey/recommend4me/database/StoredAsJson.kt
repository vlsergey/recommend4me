package io.github.vlsergey.recommend4me.database

/**
 * A CLASS THE APPLICATION KEEPS AS JSON AND READS BACK ITSELF — a column of a database, not a message between the web
 * interface and the application, whose JSON is described by api/openapi.yaml and generated. Jackson reads its
 * properties as it writes it and calls its constructor as it reads it, and so for every class of the types of its
 * properties: the checks of the methods called — `deadMethods` and `uncalledMethods` — take those accessors and
 * constructors for called by their framework (owner, 2026-12-03: "for the JSON coming in we ignore the writing, for the
 * JSON going out the reading"), and none of them is made private, Jackson seeing no more what is.
 */
@Target(AnnotationTarget.CLASS) @Retention(AnnotationRetention.RUNTIME) annotation class StoredAsJson
