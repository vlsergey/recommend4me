import { useMemo } from "react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, type CharacterInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { ButtonGroup } from "@/components/ui/button-group";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { cn } from "@/lib/utils";
import type { EntryRef } from "./universeQueries";

/** The key of a row: the version. */
const rowOf = (c: CharacterInfo) => c.character;

/** A row read again the same as it is shown: merged or not, by the same word, of the same names. */
const sameRow = (a: CharacterInfo, b: CharacterInfo) =>
  a.main === b.main && a.originalChosen === b.originalChosen && a.names[0] === b.names[0] && a.originalName === b.originalName;

/**
 * THE VERSIONS OF A CHARACTER (owner, 2026-12-10): of an entry's characters, those the catalogue says are
 * a version of a character of the same universe — of a film or a series, based on the one of the
 * original work. They are one character unless the user says they are two: the version merged into its
 * original, both kept (the relation of the characters, `mergeCharacter`) — the version's answers its own,
 * counting as the original's, and parted it is what it was. Every row has the user's two words — one character, or
 * two —, the pressed one telling how it stands; the user's own word pressed again is taken back, the
 * catalogue deciding again. A word is sent at once and shown once kept (docs/ui.md, section 4): the
 * entry's characters read anew, the list shown calmly (section 1).
 */
export function VersionCharacters({ entry, characters, onChanged }: { entry: EntryRef; characters: CharacterInfo[]; onChanged: () => Promise<unknown> }) {
  const { t } = useTranslation("universe");
  const versions = useMemo(() => characters.filter((c) => c.original && c.included), [characters]);
  const calm = useCalmUpdates(versions, rowOf, sameRow);
  const rows = calm.shown ?? [];
  if (rows.length === 0) return null;
  /** The word [one] said of the version [c], or taken back when it is the user's already. */
  const say = async (c: CharacterInfo, one: boolean, pressed: boolean) => {
    const params = { path: { catalogue: entry.catalogue, universe: entry.universe, character: c.character } };
    ensureOk(
      pressed && c.originalChosen
        ? await api.DELETE("/api/universes/{catalogue}/{universe}/characters/{character}/original", { params })
        : await api.PUT("/api/universes/{catalogue}/{universe}/characters/{character}/original", { params, body: { one } }),
    );
    await onChanged();
  };
  return (
    <section className="flex flex-col gap-1 rounded-lg border p-2">
      <div className="text-xs text-muted-foreground" title={t("VersionCharacters.hint")}>
        {t("VersionCharacters.title")}
      </div>
      <ul className={cn("flex flex-col divide-y", calm.locked && "pointer-events-none")} aria-busy={calm.locked}>
        {rows.map((c) => {
          const one = c.main !== undefined && c.main !== null;
          const original = c.originalName ?? c.original ?? "";
          return (
            <li key={rowOf(c)} ref={calm.rowRef(rowOf(c))} className="flex flex-wrap items-center gap-2 py-1">
              <span className="min-w-0 flex-1 basis-56">
                <span className="font-medium">{original}</span>
                <span className="text-muted-foreground"> ← {c.names[0] ?? c.character}</span>
                {c.description && <span className="ml-1 text-xs text-muted-foreground">{c.description}</span>}
                <span className="ml-1 text-xs text-muted-foreground">{t(c.originalChosen ? "CharacterRow.yourChoice" : "SameCharacters.byCatalogue")}</span>
              </span>
              <ButtonGroup>
                {[true, false].map((word) => {
                  const pressed = word === one;
                  return (
                    <AsyncButton
                      key={String(word)}
                      size="xs"
                      variant={pressed ? "secondary" : "outline"}
                      aria-pressed={pressed}
                      disabled={calm.locked}
                      onClick={() => say(c, word, pressed)}
                      title={pressed && c.originalChosen ? t("SameCharacters.takeBackHint") : word ? t("VersionCharacters.oneHint", { name: original }) : t("SameCharacters.twoHint")}
                    >
                      {word ? t("VersionCharacters.one") : t("SameCharacters.two")}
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
