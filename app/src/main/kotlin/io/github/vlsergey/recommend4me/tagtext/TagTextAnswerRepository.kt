package io.github.vlsergey.recommend4me.tagtext

import io.github.vlsergey.recommend4me.database.corrections.tables.records.TagTextAnswerRecord
import io.github.vlsergey.recommend4me.database.corrections.tables.references.TAG_TEXT_ANSWER
import java.time.Instant
import org.jooq.DSLContext
import org.jooq.impl.DSL

/** The user's word on a tag offered by a passage of a work's text ([TextTags]). */
enum class TagTextVerdict {
    /** The work has the tag by this passage: answered on the work beside, and learnt from. */
    YES,

    /** The passage is of the tag, not enough for the work to have it: offered so no more, nothing learnt. */
    ENOUGH_NOT,

    /** The text and the tag are of different things: learnt from. */
    WRONG,
}

/**
 * An answer on a tag and a passage — known by the [hash] of its text, the part and the number telling where it was
 * answered — with their closeness as it was then, and the [cutting] it was given on.
 */
data class TagTextAnswer(
    val itemId: Long,
    val tag: Long,
    val partId: String,
    val passage: Int,
    val hash: String?,
    val verdict: TagTextVerdict,
    val closeness: Float,
    val cutting: Int = PASSAGES,
)

/**
 * The cutting of a work's text the answers are given on now: the spans of its chapters' pieces where a tag's name is
 * said, as the search finds the place of a line — a passage by its first piece and the hash of its text. The lines (1),
 * the paragraphs (2) and the windows (3, an hour of 2026-12-02) of before are of other passages, of another closeness:
 * kept, neither hiding a passage nor teaching the model.
 */
const val PASSAGES = 4

/**
 * The user's answers on the tags offered by the passages of the works of one source: the user's own word, kept with the
 * corrections, bound to the passage by the hash of its text. Each of the cutting it was given on: the model learns from
 * those of the cutting in use alone.
 */
class TagTextAnswerRepository(private val db: DSLContext) {

    /** Every answer on the passages of the item's text, of the cutting in use: one is known by its passage's hash. */
    fun ofItem(itemId: Long): List<TagTextAnswer> =
        db.selectFrom(TAG_TEXT_ANSWER)
            .where(TAG_TEXT_ANSWER.ITEM_ID.eq(itemId), TAG_TEXT_ANSWER.CUTTING.eq(PASSAGES))
            .fetch { it.toAnswer() }

    /**
     * Every answer of the source but those that teach nothing ([TagTextVerdict.ENOUGH_NOT]): what the model of the
     * closeness learns from.
     */
    fun teaching(): List<TagTextAnswer> =
        db.selectFrom(TAG_TEXT_ANSWER)
            .where(
                TAG_TEXT_ANSWER.VERDICT.ne(TagTextVerdict.ENOUGH_NOT.name),
                TAG_TEXT_ANSWER.CUTTING.eq(PASSAGES),
            )
            .fetch { it.toAnswer() }

    /** The answer kept, one given before on the same tag and passage — by its hash, or where it is now — replaced. */
    fun answer(a: TagTextAnswer, now: Instant) {
        db.transaction { c ->
            val tx = DSL.using(c)
            val t = TAG_TEXT_ANSWER
            val samePlace = t.PART_ID.eq(a.partId).and(t.PASSAGE.eq(a.passage))
            tx.deleteFrom(t)
                .where(
                    t.ITEM_ID.eq(a.itemId),
                    t.TAG.eq(a.tag),
                    a.hash?.let { samePlace.or(t.PASSAGE_HASH.eq(it)) } ?: samePlace,
                )
                .execute()
            tx.insertInto(t)
                .set(t.ITEM_ID, a.itemId)
                .set(t.TAG, a.tag)
                .set(t.PART_ID, a.partId)
                .set(t.PASSAGE, a.passage)
                .set(t.PASSAGE_HASH, a.hash)
                .set(t.VERDICT, a.verdict.name)
                .set(t.CLOSENESS, a.closeness)
                .set(t.SAID_AT, now)
                .set(t.CUTTING, a.cutting)
                .execute()
        }
    }

    /**
     * The answers on the tag [from], merged into [into], made answers on [into]: of a place answered on for both — the
     * same part and passage, or the same passage's hash — the newer answer stands, as [answer] replaces the older. The
     * tag's answers are read by a walk of the table: no index begins by the tag, and the answers are the user's own,
     * few.
     */
    fun moveTag(from: Long, into: Long) {
        db.transaction { c ->
            val tx = DSL.using(c)
            val t = TAG_TEXT_ANSWER
            val answers = tx.selectFrom(t).where(t.TAG.`in`(from, into)).fetch()
            val (older, newest) = answers.groupBy { it.itemId!! }.values.flatMap(::newestFirst).partition { it.second }
            // The older gone first: a newer one moved takes the place of its key
            older.forEach { (a, _) -> tx.deleteFrom(t).where(keyOf(a)).execute() }
            newest
                .filter { (a, _) -> a.tag != into }
                .forEach { (a, _) -> tx.update(t).set(t.TAG, into).where(keyOf(a)).execute() }
        }
    }

    /** The answers of one item, newest first, each told whether a newer one is of its place — then it is older. */
    private fun newestFirst(answers: List<TagTextAnswerRecord>): List<Pair<TagTextAnswerRecord, Boolean>> {
        val places = HashSet<Pair<String, Int>>()
        val hashes = HashSet<String>()
        return answers
            .sortedByDescending { it.saidAt!! }
            .map { a ->
                val place = a.partId!! to a.passage!!
                val taken = place in places || a.passageHash?.let { it in hashes } == true
                places += place
                a.passageHash?.let { hashes += it }
                a to taken
            }
    }

    private fun keyOf(a: TagTextAnswerRecord) =
        TAG_TEXT_ANSWER.ITEM_ID.eq(a.itemId)
            .and(TAG_TEXT_ANSWER.TAG.eq(a.tag))
            .and(TAG_TEXT_ANSWER.PART_ID.eq(a.partId))
            .and(TAG_TEXT_ANSWER.PASSAGE.eq(a.passage))

    private fun org.jooq.Record.toAnswer() =
        TagTextAnswer(
            get(TAG_TEXT_ANSWER.ITEM_ID)!!,
            get(TAG_TEXT_ANSWER.TAG)!!,
            get(TAG_TEXT_ANSWER.PART_ID)!!,
            get(TAG_TEXT_ANSWER.PASSAGE)!!,
            get(TAG_TEXT_ANSWER.PASSAGE_HASH),
            TagTextVerdict.valueOf(get(TAG_TEXT_ANSWER.VERDICT)!!),
            get(TAG_TEXT_ANSWER.CLOSENESS)!!,
            get(TAG_TEXT_ANSWER.CUTTING)!!,
        )
}
