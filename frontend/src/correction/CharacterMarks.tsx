import { useTranslation } from "react-i18next";
import type { CharacterMark, FacetValueInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { DropdownMenuCheckboxItem, DropdownMenuSub, DropdownMenuSubContent, DropdownMenuSubTrigger } from "@/components/ui/dropdown-menu";
import { cn } from "@/lib/utils";
import type { Corrections } from "./useCorrections";

/** The two facets of the characters: a character answered in one of them carries marks (docs/tagging.md, section 2a). */
export const MARKED_FACETS = new Set(["characters", "secondary-characters"]);

const TRAITS = [
  { kind: "sex", choices: ["male", "female"] },
  { kind: "role", choices: ["alpha", "beta", "omega"] },
] as const;

type Trait = (typeof TRAITS)[number]["choices"][number];

/** Prefixes follow their character when a pairing changes order. */
export function CharacterMarks({ value, name }: { value: FacetValueInfo; name: string }) {
  const { t } = useTranslation("correction");
  const marks = value.marks ?? [];
  const prefix = (m: CharacterMark) => (
    <span key={m.mark} data-marks="" className={cn(m.saidBy && "underline decoration-dotted")} title={m.saidBy ? t("CharacterMarks.byAgent", { agent: m.saidBy }) : t("CharacterMarks.mine")}>
      {m.mark === "male" || m.mark === "female" ? t(`CharacterMarks.short.${m.mark}`) : t(`CharacterMarks.${m.mark as Trait}`).toLowerCase()}!
    </span>
  );
  const sex = (m: CharacterMark) => m.mark === "male" || m.mark === "female";
  const named = (text: string, own: CharacterMark[]) => (
    <span>{own.filter(sex).map(prefix)}{own.filter((m) => !sex(m)).map(prefix)}{text}</span>
  );
  if (value.ref.kind === "character") return named(name, marks);
  if (value.pairMembers?.length !== 2) return name;
  const members = value.pairMembers.map((member) => {
    const own = marks.filter((m) => m.character === member.character);
    return { sex: own.find(sex)?.mark ?? member.sex, label: named(member.name, own) };
  });
  if (members[0].sex === "female" && members[1].sex === "male") members.reverse();
  const [a, b] = members;
  const sign = !a.sex || !b.sex ? "" : a.sex === "other" || b.sex === "other" ? "⚧ " : a.sex !== b.sex ? "⚤ " : a.sex === "male" ? "⚣ " : "⚢ ";
  return <>{sign}{a.label} / {b.label}</>;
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
