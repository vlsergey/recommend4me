package io.github.vlsergey.recommend4me.source

/**
 * A part an author of a site has in a work, by which the site counts the author's works: "Работы", "Соавтор", "Бета",
 * "Гамма" of ficbook's menu of a profile ([SourceContext.authorWorks]). A translation is counted among the works of its
 * translator, its author on the sites.
 */
enum class AuthorRole {
    /** The works the author wrote or translated. */
    AUTHOR,
    /** The works the author co-wrote. */
    COAUTHOR,
    /** The works the author beta-read. */
    BETA,
    /** The works the author gamma-read. */
    GAMMA,
}
