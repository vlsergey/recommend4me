package io.github.vlsergey.recommend4me.refusal

import io.github.vlsergey.recommend4me.i18n.I18nKeys
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

private val log = LoggerFactory.getLogger(Refusal::class.java)

/**
 * WHY A REQUEST IS REFUSED, by the key of its words in the interface's standard namespace ("standard:error.<code>"):
 * the server words nothing for the user. The values the words are filled with are named in [params]; the interface
 * keeps the words of every one.
 */
enum class Refusal(val code: String, private val params: List<String> = emptyList()) {
    /** The source has no such field (facet, text, number). */
    NO_FIELD("noField", listOf("field")),

    /** A field of the site, never corrected; [params] "field" — the key of its label. */
    SITE_FIELD("siteField", listOf("field")),

    /** A field of tags answered on by the generic answer: a tag is answered on by its number. */
    TAG_FIELD("tagField"),

    /** The field of the universes answered on by the generic answer: a universe is answered on by its number. */
    UNIVERSE_FIELD("universeField"),

    /**
     * A field of the characters or of the pairings answered on by the generic answer: a character and a pairing are
     * answered on by their numbers.
     */
    CHARACTER_FIELD("characterField"),

    /** No normalized character by the number. */
    NO_SUCH_CHARACTER("noSuchCharacter"),

    /** A character asked to be merged into itself, or into a character merged into it. */
    CHARACTER_MERGED_INTO_ITSELF("characterMergedIntoItself"),
    NO_VALUE("noValue"),
    NO_SUCH_WORK("noSuchWork"),

    /** No type of works (books, games) by the id. */
    NO_SUCH_TYPE("noSuchType"),

    /** No site by the id, or none of the type asked. */
    NO_SUCH_SOURCE("noSuchSource"),

    /** No item of the site by the id. */
    NO_SUCH_ITEM("noSuchItem"),
    NO_SUCH_AUTHOR("noSuchAuthor"),
    NO_SUCH_SERIES("noSuchSeries"),
    NO_SUCH_TAG("noSuchTag"),

    /**
     * A tag an AI agent makes named as one there is, any case: that one is answered instead; [params] "tag" — its name,
     * "key" — its key.
     */
    TAG_NAMED("tagNamed", listOf("tag", "key")),

    /** No catalogue (of the universes, of the tags, of the authors) by the id. */
    NO_SUCH_CATALOGUE("noSuchCatalogue"),

    /** No entry of a catalogue by the id. */
    NO_SUCH_ENTRY("noSuchEntry"),
    NO_SUCH_PICTURE("noSuchPicture"),

    /** No part (chapter) of the item by the id. */
    NO_SUCH_PART("noSuchPart"),
    NO_SUCH_REVIEW("noSuchReview"),

    /** No words of the interface in the language asked. */
    NO_SUCH_LANGUAGE("noSuchLanguage"),
    NO_SUCH_DATABASE("noSuchDatabase"),

    /** A page of an address no site reads. */
    NO_SOURCE_OF_PAGE("noSourceOfPage"),

    /** What the request names is not there, the code naming it not said ([RefusalAnswers.notFound]). */
    NOT_FOUND("notFound"),

    /** The request itself is wrong: a value of no meaning, a parameter missing or not of its type. */
    BAD_REQUEST("badRequest"),

    /** The application failed to answer, its log telling why ([RefusalAnswers.failed]). */
    FAILED("failed"),

    /** The word "different" on two works of one series, by the sites or the user's words: the series is stronger. */
    SERIES_HOLDS("seriesHolds"),
    JOIN_TYPES("joinTypes"),
    JOIN_SELF("joinSelf"),
    BAD_RANGE("badRange", listOf("range")),
    NO_DOWNLOADS("noDownloads"),
    SITE_SILENT("siteSilent", listOf("error")),
    REFRESH_FAILED("refreshFailed"),
    SITE_RATE_LIMITED("siteRateLimited"),
    BAD_GRADE("badGrade", listOf("min", "max")),
    BAD_MARK("badMark"),
    BAD_ANSWER("badAnswer"),
    NO_UNIVERSES("noUniverses"),
    NOT_IN_CATALOGUE("notInCatalogue", listOf("universe")),
    CATALOGUE_SILENT("catalogueSilent", listOf("error")),
    NO_SUCH_UNIVERSE("noSuchUniverse"),

    /**
     * An entry of a catalogue taken off the last universe bound to it, its removal from the dictionary not confirmed by
     * the user, who is shown first what it takes; [params] "entry" — the entry's value.
     */
    ENTRY_REMOVAL_UNCONFIRMED("entryRemovalUnconfirmed", listOf("entry")),

    /** No source of a type with universes by the id, or one without the site's fandoms. */
    NO_FANDOMS("noFandoms"),

    /** A site's fandom works have, the user asking to let go of it; [params] "works" — how many. */
    FANDOM_HAS_WORKS("fandomHasWorks", listOf("works")),

    /** The last site's fandom of a universe, the user asking to let go of it: the universe would be of none. */
    FANDOM_LAST("fandomLast"),
    UNIVERSE_SELF("universeSelf"),
    UNIVERSE_ABOVE("universeAbove"),
    UNIVERSE_BELOW("universeBelow"),

    /** A universe above or under another through others: not said of the two, of the universes between. */
    UNIVERSE_THROUGH("universeThrough"),
    NO_SITE_TAGS("noSiteTags"),
    TAG_SELF("tagSelf"),
    TAG_ABOVE("tagAbove"),
    TAG_BELOW("tagBelow"),

    /** A tag above or under another through others: not said of the two, of the tags between. */
    TAG_THROUGH("tagThrough"),

    /**
     * A general tag under a tag of a universe (docs/tagging.md, section 3): its works of every universe would not be.
     */
    TAG_GENERAL_UNDER_UNIVERSE("tagGeneralUnderUniverse"),

    /**
     * A tag made of a universe with a tag of another universe under it, not of a universe under it (docs/tagging.md,
     * section 3): the tags under a tag of a universe are of that universe; [params] "tag" — the name of the tag under
     * it, "universe" — the name of the universe that tag is of.
     */
    TAG_UNDER_OTHER_UNIVERSE("tagUnderOtherUniverse", listOf("tag", "universe")),

    /**
     * A name typed for a facet of the dictionary's entries alone — a universe, a pairing — that is no entry of it;
     * [params] "value".
     */
    NOT_IN_DICTIONARY("notInDictionary", listOf("value")),

    /**
     * A tag the work has by a tag under it the user confirmed, said not to be the work's; [params] "tag" — that tag's
     * name.
     */
    TAG_IMPLIED("tagImplied", listOf("tag")),

    /**
     * A tag confirmed of a work under a tag the user said is not the work's: the work would have it and not; [params]
     * "tag" — the name of the tag above said not to be the work's.
     */
    TAG_UNDER_REJECTED("tagUnderRejected", listOf("tag")),

    /** An unknown or conflicting character trait. The "mark" parameter names the rejected choice. */
    INVALID_CHARACTER_TRAIT("invalidCharacterTrait", listOf("mark")),

    /** A mark of a character the work has not by an answer: a mark stands beside the answer (docs/tagging.md, 2a). */
    MARK_OF_NO_CHARACTER("markOfNoCharacter"),

    /** Two authors said to be different or partly one who are one normalized author by now. */
    AUTHORS_ONE("authorsOne"),

    /** A word of the journal of the pairs of works that is no longer what its pair has: a newer word on it. */
    NOT_UNDOABLE("notUndoable"),
    NO_SETTING("noSetting", listOf("setting")),
    NO_SCORER("noScorer", listOf("scorer")),
    ACCESS_REFUSED("accessRefused"),
    NO_EXTENSION_FOLDER("noExtensionFolder");

    /** The key of its words: "standard:error.noField". */
    val key: String
        get() = I18nKeys.qualified(I18nKeys.STANDARD, "error.$code")

    /**
     * The request refused with [status] for this reason; [detail] tells it in English for the log, [values] fill the
     * words, by their names ([params]).
     */
    fun refuse(status: HttpStatus, detail: String, vararg values: Pair<String, Any?>): Refused {
        val filled = values.associate { (name, value) -> name to value.toString() }
        check(filled.keys == params.toSet()) { "$code is filled with ${params}, not ${filled.keys}" }
        return Refused(status, this, filled, detail)
    }

    /** The request refused as of what it names not being there: 404 with these words; [detail] for the log. */
    fun notFound(detail: String): Nothing = throw refuse(HttpStatus.NOT_FOUND, detail)

    /** The refusal as an RFC 9457 problem: [key] its "code", the values its "params", [detail] for the log. */
    fun problem(status: HttpStatus, detail: String, params: Map<String, String> = emptyMap()): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail).also { coded(it, params) }

    /** The [key] and the [params] set on a [problem], made here or by Spring. */
    fun coded(problem: ProblemDetail, params: Map<String, String> = emptyMap()) {
        problem.setProperty("code", key)
        problem.setProperty("params", params)
    }
}

/** A request refused for [refusal], answered as a problem ([RefusalAnswers]). */
class Refused(val status: HttpStatus, val refusal: Refusal, val params: Map<String, String>, detail: String) :
    RuntimeException(detail)

/**
 * EVERY ERROR ANSWERED AS A PROBLEM WITH THE KEY OF ITS WORDS (#65): a refusal with its own; what Spring refuses itself
 * — a parameter missing or not of its type, a body unread, a method or an address unknown — with the words of its
 * status; a thing the code looked for and did not find with "notFound", a value of no meaning with "badRequest", and
 * whatever else failed with "failed", its stack in the log. The interface never shows a bare "HTTP 500".
 */
@RestControllerAdvice
class RefusalAnswers : ResponseEntityExceptionHandler() {

    @ExceptionHandler(Refused::class)
    fun refused(e: Refused): ResponseEntity<ProblemDetail> {
        // What is not there is asked for often — a picture not downloaded yet, a work removed: of the debug
        if (e.status == HttpStatus.NOT_FOUND) log.debug("refused ({}): {}", e.refusal.code, e.message)
        else log.info("refused ({}): {}", e.refusal.code, e.message)
        return ResponseEntity.status(e.status).body(e.refusal.problem(e.status, e.message.orEmpty(), e.params))
    }

    @ExceptionHandler(NoSuchElementException::class)
    fun notFound(e: NoSuchElementException): ResponseEntity<ProblemDetail> {
        log.info("not found: {}", e.message)
        return answer(HttpStatus.NOT_FOUND, Refusal.NOT_FOUND, e)
    }

    @ExceptionHandler(IllegalArgumentException::class)
    fun badRequest(e: IllegalArgumentException): ResponseEntity<ProblemDetail> {
        log.info("bad request: {}", e.message)
        return answer(HttpStatus.BAD_REQUEST, Refusal.BAD_REQUEST, e)
    }

    @ExceptionHandler(Exception::class)
    fun failed(e: Exception): ResponseEntity<ProblemDetail> {
        log.error("A request failed", e)
        return answer(HttpStatus.INTERNAL_SERVER_ERROR, Refusal.FAILED, e)
    }

    /** What Spring refuses itself, its problem given the words of its status. */
    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val problem = body as? ProblemDetail ?: ProblemDetail.forStatusAndDetail(statusCode, ex.message.orEmpty())
        val refusal =
            when {
                statusCode.value() == HttpStatus.NOT_FOUND.value() -> Refusal.NOT_FOUND
                statusCode.is4xxClientError -> Refusal.BAD_REQUEST
                else -> Refusal.FAILED
            }
        if (problem.properties?.containsKey("code") != true) refusal.coded(problem)
        return super.handleExceptionInternal(ex, problem, headers, statusCode, request)
    }

    private fun answer(status: HttpStatus, refusal: Refusal, e: Exception): ResponseEntity<ProblemDetail> =
        ResponseEntity.status(status).body(refusal.problem(status, e.message.orEmpty()))
}
