import type { components } from "../api/schema";
import type { Corrections, TagSort } from "./useCorrections";

/**
 * What names a value in an answer on it, as the application gives it with every value (`ValueRef`): a tag, a universe,
 * a character, a pairing by their numbers, a value of any other field by its word. The request is chosen by its kind,
 * every kind its own — never by which numbers a value happens to carry.
 */
export type ValueRef = components["schemas"]["ValueRef"];

/** What names a value found to add: one there is ([ValueRef]), or an entry of a catalogue a tag is made of. */
export type FoundValueRef = components["schemas"]["FoundValueRef"];

/**
 * The work has the value [ref] names of the [facet] ([added]) or has it not, answered on the one way its kind is; a tag
 * found shown in its group ([sort]) as soon as it is kept.
 */
export function answerValue(corrections: Corrections, facet: string, ref: FoundValueRef, added: boolean, sort?: TagSort): Promise<void> {
  switch (ref.kind) {
    case "tag":
      return corrections.answerTag({ tag: ref.tag }, added, sort);
    case "entry":
      return corrections.answerTag({ entry: ref.entry }, added, sort);
    case "universe":
      return corrections.answerUniverse(ref.universe, added);
    case "character":
      return corrections.answerCharacter(facet, { character: ref.character }, added);
    case "pairing":
      return corrections.answerPairing(ref.pairing, added);
    case "word":
      return corrections.setFacet(facet, { key: ref.key }, added);
  }
}

/** The user's word on the value [ref] names of the [facet] taken back, the one way its kind is. */
export function takeBackValue(corrections: Corrections, facet: string, ref: ValueRef): Promise<void> {
  switch (ref.kind) {
    case "tag":
      return corrections.takeBackTag(ref.tag);
    case "universe":
      return corrections.takeBackUniverse(ref.universe);
    case "character":
      return corrections.takeBackCharacter(facet, ref.character);
    case "pairing":
      return corrections.takeBackPairing(ref.pairing[0], ref.pairing[1]);
    case "word":
      return corrections.resetFacet(facet, ref.key);
  }
}
