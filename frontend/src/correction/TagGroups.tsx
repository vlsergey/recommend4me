import { Fragment, useState, type ReactNode } from "react";
import { EyeIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { TagGroup, TagGroupKey } from "@/api/client";
import { Button } from "@/components/ui/button";
import { groupOf, spoilerGroups } from "@/tag/tagGroups";
import { SMALL_BUTTON } from "./FacetAnswers";

/** What a value or a candidate of the tags is told by: the group it stands in, the universes it is of. */
type Sorted = { group?: TagGroupKey | null; tagUniverses?: string[] | null };

/** A chip of a line of tags, by its value's key, with the group it stands in and the universes it is of. */
export type GroupedChip = Sorted & { key: string; chip: ReactNode };

/**
 * HOW A WORK'S TAGS ARE SHOWN BY THEIR GROUPS (docs/tagging.md, sections 4 and 5): the groups in their order, and the
 * spoilers — on a work the user has not graded, the tags of a spoiler group that are of a universe (answers, the sites'
 * tags and the model's offers alike), behind an eye that opens them for the work while it is open. A general tag of a
 * spoiler group is shown.
 */
export type TagGrouping = {
  groups: TagGroup[];
  /** The value is hidden behind the eye now. */
  hidden: (v: Sorted) => boolean;
  open: (group: TagGroupKey) => void;
};

/** The grouping of a work's tags by [groups] (none while they are read), the spoilers hidden unless [graded]. */
export function useTagGrouping(groups: TagGroup[] | undefined, graded: boolean): TagGrouping | undefined {
  // Opened while the work is open: the screen of another work is another screen
  const [opened, setOpened] = useState<ReadonlySet<TagGroupKey>>(new Set());
  if (!groups) return undefined;
  const spoilers = spoilerGroups(groups);
  const closed = (group: TagGroupKey) => !graded && spoilers.has(group) && !opened.has(group);
  return {
    groups,
    hidden: (v) => (v.tagUniverses?.length ?? 0) > 0 && closed(groupOf(v)),
    open: (group) => setOpened(new Set([...opened, group])),
  };
}

/**
 * The chips of a line of tags [ordered] as first shown, by their groups: each group under its word, in the groups'
 * order, its "…" after its chips ([moreOf]: the candidates are offered of each group); a group with no value on the
 * work — no answer, no site's tag, no offer — is not shown. The first offer that came after the work was opened
 * ([later]) stands after [laterMark] in its group; [children] after the groups.
 */
export function GroupedChips({
  grouping,
  ordered,
  later,
  laterMark,
  moreOf,
  children,
}: {
  grouping: TagGrouping;
  ordered: GroupedChip[];
  later: ReadonlySet<string>;
  laterMark: ReactNode;
  moreOf?: (group: TagGroupKey) => ReactNode;
  children?: ReactNode;
}) {
  const { t } = useTranslation("tag");
  const sections = grouping.groups
    .map((group) => ({
      group: group.key,
      chips: ordered.filter((c) => groupOf(c) === group.key),
    }))
    .filter((s) => s.chips.length > 0);
  return (
    <div className="flex flex-col gap-1.5">
      {sections.map(({ group, chips }) => {
        const shown = chips.filter((c) => !grouping.hidden(c));
        const hidden = chips.length - shown.length;
        const firstLater = shown.find((c) => later.has(c.key))?.key;
        return (
          <div key={group} data-group={group} className="flex flex-col gap-0.5">
            <span className="text-[11px] text-muted-foreground">{t(`Group.${group}`)}</span>
            <div className="flex flex-wrap items-center gap-1">
              {shown.map((c) => (
                <Fragment key={c.key}>
                  {c.key === firstLater && laterMark}
                  {c.chip}
                </Fragment>
              ))}
              {hidden > 0 && (
                <Button variant="outline" size="xs" className={SMALL_BUTTON} onClick={() => grouping.open(group)} title={t("Spoiler.title")}>
                  <EyeIcon className="size-3" /> {t("Spoiler.open", { n: hidden })}
                </Button>
              )}
              {moreOf?.(group)}
            </div>
          </div>
        );
      })}
      {children && <div className="flex flex-wrap items-center gap-1">{children}</div>}
    </div>
  );
}
