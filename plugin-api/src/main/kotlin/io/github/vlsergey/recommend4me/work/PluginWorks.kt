package io.github.vlsergey.recommend4me.work

import io.github.vlsergey.recommend4me.item.ItemKey
import java.time.Instant

/** The current mark that a field is complete. A null [saidBy] means the owner marked it. */
class FieldCompletion(val work: Long, val at: Instant, val saidBy: String?)

/**
 * A field of the works of a source a plugin names: its key, and whether its values are tags of the dictionary ([tags]),
 * universes of the dictionary ([universes]), characters ([characters]: the main or the secondary ones) or pairings of
 * them ([pairings]) — normative values, answered on by their numbers.
 */
class WorkField(
    val key: String,
    val tags: Boolean,
    val universes: Boolean,
    val characters: Boolean,
    val pairings: Boolean,
)

/** A pairing of two characters by the numbers of their normalized characters, one whatever their order. */
data class CharacterPair(val a: Long, val b: Long)

/**
 * THE WORKS AS A PLUGIN READS AND ANSWERS THEM, given by the application: the normalized work of a site's item, the
 * fields of its source and the names of their values, and an answer on a work's field written as the user's. What a
 * request of the plugin names and is not there is refused as the application refuses it (404, the key of its words).
 */
interface PluginWorks {
    /** The normalized work of the item [item]; refused of no such source or item. */
    fun workOf(item: ItemKey): Long

    /** Exactly the mark held by the normalized work, or null if the field is open. */
    fun completion(item: ItemKey, field: String): FieldCompletion?

    /** The field [field] of the works of the [source]; refused of no such field. */
    fun field(source: String, field: String): WorkField

    /** The values [keys] of the field [field] of the [source] by the names they are shown by. */
    fun names(source: String, field: String, keys: Collection<String>): Map<String, String>

    /**
     * The answers on the field [field] of the work of the item [item], written as the user's answers are, said by
     * [saidBy] — the agent answering, "<plugin>/<model>" (docs/tagging.md, section 2a): the work has the values [has]
     * (the user's ✓) and has not the values [hasNot] (the user's ✕); an answer of an agent of the plugin of [saidBy] on
     * a value none of [named] — the values the plugin's grounds of its answers on the work name, besides [has] and
     * [hasNot] — taken back, as the owner's ↺ takes one back. An agent's answer on one of them said anew by it, the
     * owner's left as they are — the owner's word is never said again nor taken back, of a character in either field of
     * the characters (one the owner marked among them), of a field of one value on any of its values —; the work's
     * models told. Refused, nothing answered then: a value both had and not; a field of tags (`tagField`: a tag is
     * answered on by its number, [answerTags]); the field of the universes (`universeField`: a universe is answered on
     * by its number, [answerUniverses]); a field of the characters or the pairings (`characterField`: answered on by
     * their numbers, [answerCharacters], [answerPairings]).
     */
    fun answer(
        item: ItemKey,
        field: String,
        has: Collection<String>,
        hasNot: Collection<String>,
        named: Collection<String>,
        saidBy: String,
    )

    /**
     * The answers on the tags of the work of the item [item], as [answer] answers on any other field, the tags by their
     * numbers: the work has the tags [has] and has not the tags [hasNot], an answer of the plugin's agents on a tag
     * none of these and [named] taken back. Refused, nothing answered then: a tag both had and not, a number that is no
     * tag, a tag said not the work's above one it would have by an answer (`tagImplied`), a source of no field of tags.
     */
    fun answerTags(item: ItemKey, has: LongArray, hasNot: LongArray, named: LongArray, saidBy: String)

    /**
     * The answers on the universes of the work of the item [item], as [answer] answers on any other field, the
     * universes by the numbers of their normalized fandoms — a crossover's second universe beside the first: the work
     * is of the universes [has] and is not of the universes [hasNot], an answer of the plugin's agents on a universe
     * none of these and [named] taken back. Refused, nothing answered then: a universe both had and not, a number that
     * is no universe, a source of no field of the universes.
     */
    fun answerUniverses(item: ItemKey, has: LongArray, hasNot: LongArray, named: LongArray, saidBy: String)

    /**
     * The answers on the field [field] of the main or of the secondary characters of the work of the item [item], as
     * [answer] answers on any other field, the characters by the numbers of their normalized characters: the work has
     * the characters [has] and has not the characters [hasNot], an answer of the plugin's agents on a character none of
     * these and [named] taken back; a character said one of the work's main ones is its secondary one no more, and the
     * other way round. Refused, nothing answered then: a character both had and not, a number that is no character, a
     * field that is neither.
     */
    fun answerCharacters(
        item: ItemKey,
        field: String,
        has: LongArray,
        hasNot: LongArray,
        named: LongArray,
        saidBy: String,
    )

    /**
     * The answers on the pairings of the work of the item [item], as [answer] answers on any other field: the work has
     * the pairings [has] and has not the pairings [hasNot], an answer of the plugin's agents on a pairing none of these
     * and [named] taken back. Refused, nothing answered then: a pairing both had and not, a number that is no
     * character, a source of no field of the pairings.
     */
    fun answerPairings(
        item: ItemKey,
        has: Collection<CharacterPair>,
        hasNot: Collection<CharacterPair>,
        named: Collection<CharacterPair>,
        saidBy: String,
    )

    /**
     * The marks of the [character] (the number of its normalized character) on the work of the item [item] the agents
     * set made the [tags] — normative tags of the group of the characters: how the character is in this work, its sex,
     * its omegaverse role, its age, its being —, said by [saidBy]: an agent's mark not among them taken back, the
     * owner's left as they are. Refused of a character the work has not by an answer, and of a tag not of the group of
     * the characters, nothing changed then. The marks of the character after, every one's.
     */
    fun mark(item: ItemKey, character: Long, tags: Collection<String>, saidBy: String): List<WorkMark>
}

/** A mark of a character on a work: the key of its tag, and the agent that set it — none of the owner. */
class WorkMark(val tag: String, val saidBy: String?)
