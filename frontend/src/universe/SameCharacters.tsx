import { useMemo } from "react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, type CharacterInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { ButtonGroup } from "@/components/ui/button-group";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { cn } from "@/lib/utils";
import type { EntryRef } from "./universeQueries";

/** Two entries of an entry the catalogue says are one character, each the other's only such entry there. */
type Pair = { first: CharacterInfo; second: CharacterInfo };

/** The key of a row: its two entries. */
const rowOf = (p: Pair) => `${p.first.character}|${p.second.character}`;

/** A row read again the same as it is shown: the same main one, by the same word, of the same names. */
const sameRow = (a: Pair, b: Pair) =>
  [a.first, a.second].every((c, i) => {
    const d = i === 0 ? b.first : b.second;
    return c.main === d.main && c.sameChosen === d.sameChosen && c.names[0] === d.names[0];
  });

/** The pairs among the [characters] of an entry: both kept as characters, the first of the smaller id. */
function pairsOf(characters: CharacterInfo[]): Pair[] {
  const byId = new Map(characters.map((c) => [c.character, c]));
  return characters.flatMap((c) => {
    const other = c.sameAs ? byId.get(c.sameAs) : undefined;
    if (!other || other.sameAs !== c.character || c.character > other.character || !c.included || !other.included) return [];
    return [{ first: c, second: other }];
  });
}

/**
 * ONE CHARACTER IN TWO ENTRIES (#158): of an entry's characters, the pairs the catalogue says are the
 * same character under another name — a hero and the person behind the mask, a pseudonym and its
 * bearer. A pair whose real name the catalogue tells is one character, shown by it; the rest wait for
 * the user's word. Every row has the user's three words — either one is the character, the other
 * merged into it, or they are two —, the pressed one telling how the pair stands; the user's own word
 * pressed again is taken back, the catalogue deciding again. A word is sent at once and shown once kept
 * (docs/ui.md, section 4): the entry's characters read anew, the list shown calmly (section 1).
 */
export function SameCharacters({ entry, characters, onChanged }: { entry: EntryRef; characters: CharacterInfo[]; onChanged: () => Promise<unknown> }) {
  const { t } = useTranslation("universe");
  const pairs = useMemo(() => pairsOf(characters), [characters]);
  const calm = useCalmUpdates(pairs, rowOf, sameRow);
  const rows = calm.shown ?? [];
  if (rows.length === 0) return null;
  const path = { catalogue: entry.catalogue, universe: entry.universe };
  /** The word [main] (an entry's id, or null of two characters) said of the pair [p], or taken back when it is the user's already. */
  const say = async (p: Pair, main: string | null, pressed: boolean) => {
    const params = { path: { ...path, character: p.first.character } };
    ensureOk(
      pressed && p.first.sameChosen
        ? await api.DELETE("/api/universes/{catalogue}/{universe}/characters/{character}/same", { params })
        : await api.PUT("/api/universes/{catalogue}/{universe}/characters/{character}/same", { params, body: { main } }),
    );
    await onChanged();
  };
  const nameOf = (c: CharacterInfo) => c.names[0] ?? c.character;
  return (
    <section className="flex flex-col gap-1 rounded-lg border p-2">
      <div className="text-xs text-muted-foreground" title={t("SameCharacters.hint")}>
        {t("SameCharacters.title")}
      </div>
      <ul className={cn("flex flex-col divide-y", calm.locked && "pointer-events-none")} aria-busy={calm.locked}>
        {rows.map((p) => {
          // Which way the pair stands: the main one of the two, two characters, or not told
          const main = p.first.main ? p.second : p.second.main ? p.first : null;
          const two = main === null && p.first.sameChosen === true;
          const word = (c: CharacterInfo | null) => (c === null ? two : main?.character === c.character);
          return (
            <li key={rowOf(p)} ref={calm.rowRef(rowOf(p))} className="flex flex-wrap items-center gap-2 py-1">
              <span className="min-w-0 flex-1 basis-56">
                {main ? (
                  <>
                    <span className="font-medium">{nameOf(main)}</span>
                    <span className="text-muted-foreground"> ← {nameOf(main === p.first ? p.second : p.first)}</span>
                  </>
                ) : (
                  <>
                    <span className="font-medium">{nameOf(p.first)}</span>
                    <span className="text-muted-foreground"> · </span>
                    <span className="font-medium">{nameOf(p.second)}</span>
                    {!two && <span className="ml-1 text-xs text-primary">{t("SameCharacters.undecided")}</span>}
                  </>
                )}
                <span className="ml-1 text-xs text-muted-foreground">{t(p.first.sameChosen ? "CharacterRow.yourChoice" : main ? "SameCharacters.byCatalogue" : "SameCharacters.notTold")}</span>
              </span>
              <ButtonGroup>
                {[p.first, p.second, null].map((c) => {
                  const pressed = word(c);
                  return (
                    <AsyncButton
                      key={c?.character ?? "two"}
                      size="xs"
                      variant={pressed ? "secondary" : "outline"}
                      aria-pressed={pressed}
                      disabled={calm.locked}
                      onClick={() => say(p, c?.character ?? null, pressed)}
                      title={pressed && p.first.sameChosen ? t("SameCharacters.takeBackHint") : c ? t("SameCharacters.mainHint", { name: nameOf(c) }) : t("SameCharacters.twoHint")}
                    >
                      {c ? nameOf(c) : t("SameCharacters.two")}
                    </AsyncButton>
                  );
                })}
              </ButtonGroup>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
