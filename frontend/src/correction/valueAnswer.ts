import type { Corrections } from "./useCorrections";

/**
 * A value as an answer names it: the normative ones by their numbers — a tag's, a universe's, a character's, the two
 * characters of a pairing —, any other by its key.
 */
export type AnsweredValue = { key: string; tag?: number; universe?: number; character?: number; pairing?: number[] };

/** The work has the [value] of the [facet] ([added]) or has it not, answered on by what names it. */
export function answerValue(corrections: Corrections, facet: string, value: AnsweredValue, added: boolean) {
  const { tag, universe, character, pairing } = value;
  if (tag !== undefined) return corrections.answerTag({ tag }, added);
  if (universe !== undefined) return corrections.answerUniverse(universe, added);
  if (character !== undefined) return corrections.answerCharacter(facet, { character }, added);
  if (pairing !== undefined) return corrections.answerPairing(pairing, added);
  return corrections.setFacet(facet, { key: value.key }, added);
}

/** The user's word on the [value] of the [facet] taken back. */
export function takeBackValue(corrections: Corrections, facet: string, value: AnsweredValue) {
  const { tag, universe, character, pairing } = value;
  if (tag !== undefined) return corrections.takeBackTag(tag);
  if (universe !== undefined) return corrections.takeBackUniverse(universe);
  if (character !== undefined) return corrections.takeBackCharacter(facet, character);
  if (pairing !== undefined) return corrections.takeBackPairing(pairing[0], pairing[1]);
  return corrections.resetFacet(facet, value.key);
}
