package io.github.vlsergey.recommend4me.scenario.tag

import io.github.vlsergey.recommend4me.source.Stores
import io.github.vlsergey.recommend4me.tag.TagRepository

/** The key of the normalized tag the site's tag [name] of [source] is bound to; null of one bound to none. */
fun Stores.boundTag(source: String, name: String): String? =
    typeOf(source).tags.bindingsOf(source, listOf(name))[name]?.let(TagRepository::key)

/**
 * The key of the normalized tag a scenario names: the one the site's tag [ref] of [source] is bound to, or of another
 * site's tag written "<site>:<tag>".
 */
fun Stores.tagOf(source: String, ref: String): String {
    val (site, name) = if (':' in ref) ref.substringBefore(':') to ref.substringAfter(':') else source to ref
    return boundTag(site, name) ?: error("the site's tag \"$name\" of $site is bound to no tag")
}

/** The id of the [work] of [source] the application has. */
fun Stores.workOf(source: String, work: String): Long =
    source(source)?.items?.idOf(work) ?: error("$source has no work $work")
