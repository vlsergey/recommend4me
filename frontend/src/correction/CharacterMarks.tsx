import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { api, unwrap, type CharacterMark, type FacetValueInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { DropdownMenuCheckboxItem, DropdownMenuSub, DropdownMenuSubContent, DropdownMenuSubTrigger } from "@/components/ui/dropdown-menu";
import { cn } from "@/lib/utils";
import { TAGS } from "@/tag/tagQueries";
import type { Corrections } from "./useCorrections";

/** The two facets of the characters: a character answered in one of them carries marks (docs/tagging.md, section 2a). */
export const MARKED_FACETS = new Set(["characters", "secondary-characters"]);

const PAIRINGS = "pairings";

/** The group of the tags a mark of a character is of. */
const CHARACTERS_GROUP = "characters";

/** The tags of the group of the characters offered as marks at most: a group of a few dozen. */
const MARK_TAGS = 200;

/**
 * The marks of a character in the work by its chip — "(омега, девушка)" — quiet, each an agent's with a dotted line
 * under it and the agent in its title; of a pairing, its members' — "Драко: омега". None of a value of no marks.
 */
export function CharacterMarks({ facet, value }: { facet: string; value: FacetValueInfo }) {
  const { t } = useTranslation("correction");
  const marks = value.marks ?? [];
  if (marks.length === 0) return null;
  const mark = (m: CharacterMark) => (
    <span key={`${m.character}/${m.tag}`} className={cn(m.saidBy && "underline decoration-dotted")} title={m.saidBy ? t("CharacterMarks.byAgent", { agent: m.saidBy }) : t("CharacterMarks.mine")}>
      {m.name}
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

/** The tags a character may be marked with: those of the group of the characters, read as the menu or the sheet opens. */
function useMarkTags() {
  return useQuery({
    queryKey: [TAGS, "marks", CHARACTERS_GROUP, MARK_TAGS],
    queryFn: async () => unwrap(await api.GET("/api/tags", { params: { query: { group: CHARACTERS_GROUP, limit: MARK_TAGS } } })).tags,
  });
}

/** A mark of the tags of the group of the characters set or taken back, as the owner's. */
function useToggle(facet: string, character: number, value: FacetValueInfo, corrections: Corrections) {
  const has = new Set((value.marks ?? []).filter((m) => m.character === character).map((m) => m.tag));
  return { has, toggle: (tag: string) => corrections.markCharacter(facet, character, tag, !has.has(tag)) };
}

/** "Marks ▸" in a chip's menu of a character: every tag of the group of the characters, those it is marked with checked. */
export function MarksMenu({ facet, character, value, corrections }: { facet: string; character: number; value: FacetValueInfo; corrections: Corrections }) {
  const { t } = useTranslation("correction");
  const tags = useMarkTags();
  const { has, toggle } = useToggle(facet, character, value, corrections);
  return (
    <DropdownMenuSub>
      <DropdownMenuSubTrigger>{t("CharacterMarks.menu")}</DropdownMenuSubTrigger>
      <DropdownMenuSubContent className="max-h-80 overflow-y-auto">
        {tags.data?.length === 0 && <div className="px-2 py-1 text-xs text-muted-foreground">{t("CharacterMarks.none")}</div>}
        {(tags.data ?? []).map((tag) => (
          <DropdownMenuCheckboxItem key={tag.key} checked={has.has(tag.key)} onCheckedChange={() => void toggle(tag.key).catch(() => undefined)}>
            {tag.name}
          </DropdownMenuCheckboxItem>
        ))}
      </DropdownMenuSubContent>
    </DropdownMenuSub>
  );
}

/** The marks of a character on a finger's sheet: a button a tag of the group of the characters, pressed when it is marked. */
export function MarksSheet({ facet, character, value, corrections }: { facet: string; character: number; value: FacetValueInfo; corrections: Corrections }) {
  const { t } = useTranslation("correction");
  const tags = useMarkTags();
  const { has, toggle } = useToggle(facet, character, value, corrections);
  return (
    <div className="flex flex-col gap-1">
      <div className="text-sm font-medium">{t("CharacterMarks.menu")}</div>
      <div className="flex flex-wrap gap-1">
        {(tags.data ?? []).map((tag) => (
          <AsyncButton key={tag.key} variant={has.has(tag.key) ? "default" : "outline"} aria-pressed={has.has(tag.key)} onClick={() => toggle(tag.key)}>
            {tag.name}
          </AsyncButton>
        ))}
      </div>
    </div>
  );
}
