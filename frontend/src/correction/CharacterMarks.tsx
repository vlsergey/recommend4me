import { useTranslation } from "react-i18next";
import type { CharacterMark, FacetValueInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { DropdownMenuCheckboxItem, DropdownMenuSub, DropdownMenuSubContent, DropdownMenuSubTrigger } from "@/components/ui/dropdown-menu";
import { cn } from "@/lib/utils";
import type { Corrections } from "./useCorrections";

/** The two facets of the characters: a character answered in one of them carries marks (docs/tagging.md, section 2a). */
export const MARKED_FACETS = new Set(["characters", "secondary-characters"]);

const PAIRINGS = "pairings";

const TRAITS = [
  { kind: "sex", choices: ["male", "female"] },
  { kind: "role", choices: ["alpha", "beta", "omega"] },
] as const;

type Trait = (typeof TRAITS)[number]["choices"][number];

/**
 * The marks of a character in the work by its chip — "(омега, девушка)" — quiet, each an agent's with a dotted line
 * under it and the agent in its title; of a pairing, its members' — "Драко: омега". None of a value of no marks.
 */
export function CharacterMarks({ facet, value }: { facet: string; value: FacetValueInfo }) {
  const { t } = useTranslation("correction");
  const marks = value.marks ?? [];
  if (marks.length === 0) return null;
  const mark = (m: CharacterMark) => (
    <span key={`${m.character}/${m.mark}`} className={cn(m.saidBy && "underline decoration-dotted")} title={m.saidBy ? t("CharacterMarks.byAgent", { agent: m.saidBy }) : t("CharacterMarks.mine")}>
      {t(`CharacterMarks.${m.mark as Trait}`)}
    </span>
  );
  // Of a pairing, its members' apart, in the order the server gives them: the first member's first
  const groups = facet !== PAIRINGS ? [marks] : [...new Set(marks.map((m) => m.character))].map((c) => marks.filter((m) => m.character === c));
  return (
    <span className="text-[10px] text-muted-foreground" data-marks="">
      (
      {groups.map((own, i) => (
        <span key={own[0].character}>
          {i > 0 && "; "}
          {facet === PAIRINGS && `${own[0].characterName}: `}
          {own.map((m, k) => [k > 0 && ", ", mark(m)])}
        </span>
      ))}
      )
    </span>
  );
}

function useToggle(facet: string, character: number, value: FacetValueInfo, corrections: Corrections) {
  const has = new Set((value.marks ?? []).filter((m) => m.character === character).map((m) => m.mark));
  const confirms = value.corrected !== "ADDED" && value.corrected !== "CONFIRMED";
  return { has, confirms, toggle: (mark: Trait) => corrections.markCharacter(facet, character, mark, !has.has(mark)) };
}

/** "Marks ▸" in a chip's menu of a character: the two characteristics of this character in this work. */
export function MarksMenu({ facet, character, value, corrections }: { facet: string; character: number; value: FacetValueInfo; corrections: Corrections }) {
  const { t } = useTranslation("correction");
  const { has, confirms, toggle } = useToggle(facet, character, value, corrections);
  return (
    <DropdownMenuSub>
      <DropdownMenuSubTrigger>{t("CharacterMarks.menu")}</DropdownMenuSubTrigger>
      <DropdownMenuSubContent className="max-h-80 overflow-y-auto">
        {confirms && <div className="max-w-64 px-2 py-1 text-xs text-muted-foreground">{t("CharacterMarks.confirms")}</div>}
        {TRAITS.map(({ kind, choices }) => (
          <div key={kind}>
            <div className="px-2 py-1 text-xs font-medium text-muted-foreground">{t(`CharacterMarks.${kind}`)}</div>
            {choices.map((code) => (
              <DropdownMenuCheckboxItem key={code} checked={has.has(code)} onCheckedChange={() => void toggle(code).catch(() => undefined)}>
                {t(`CharacterMarks.${code}`)}
              </DropdownMenuCheckboxItem>
            ))}
          </div>
        ))}
      </DropdownMenuSubContent>
    </DropdownMenuSub>
  );
}

export function MarksSheet({ facet, character, value, corrections }: { facet: string; character: number; value: FacetValueInfo; corrections: Corrections }) {
  const { t } = useTranslation("correction");
  const { has, confirms, toggle } = useToggle(facet, character, value, corrections);
  return (
    <div className="flex flex-col gap-1">
      <div className="text-sm font-medium">{t("CharacterMarks.menu")}</div>
      {confirms && <div className="text-xs text-muted-foreground">{t("CharacterMarks.confirms")}</div>}
      {TRAITS.map(({ kind, choices }) => (
        <div key={kind}>
          <div className="mb-1 text-xs text-muted-foreground">{t(`CharacterMarks.${kind}`)}</div>
          <div className="flex flex-wrap gap-1">
            {choices.map((code) => (
              <AsyncButton key={code} variant={has.has(code) ? "default" : "outline"} aria-pressed={has.has(code)} onClick={() => toggle(code)}>
                {t(`CharacterMarks.${code}`)}
              </AsyncButton>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}
