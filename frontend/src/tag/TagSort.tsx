import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { XIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type TagGroupKey, type TagInfo, type TagUniverse } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Button } from "@/components/ui/button";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { useSettled } from "@/lib/useSettled";
import { type Option, Picker } from "@/universe/Picker";
import { useUniversesOfEveryType } from "@/universe/universeQueries";
import { UNSORTED, useTagGroups } from "./tagGroups";
import { useTagsChanged } from "./tagQueries";

/** How many universes the picker offers of the line typed, the most works first. */
const PICKED = 30;

/** The look of a choice among the filters and the tools of the tags. */
const SELECT = "h-7 rounded-md border border-input bg-transparent px-1.5 text-xs text-foreground outline-none focus-visible:border-ring disabled:opacity-50 dark:bg-input/30";

/**
 * WHAT A TAG IS SORTED BY (docs/tagging.md, sections 3 and 5): its group and the universes it is bound to by hand, set
 * of one tag or of many at once — each tag as the application kept it shown at once in every list of the tags, the
 * lists read anew after the quiet.
 */
function useTagSorting() {
  const changed = useTagsChanged();
  const shown = (kept: TagInfo[]) => {
    for (const tag of kept) changed(tag);
  };
  return {
    group: async (tags: string[], group: TagGroupKey) => shown(unwrap(await api.PUT("/api/tags/group", { body: { tags, group } }))),
    /**
     * The tags bound by hand to the [universe], or bound to it so no more ([bound] false) — of none, to any. Bound to a
     * universe, they take the general tags under them with them (docs/tagging.md, section 3): how many, the answer.
     */
    place: async (tags: string[], universe: string | undefined, bound: boolean) => {
      const placed = unwrap(await api.PUT("/api/tags/universe", { body: { tags, universe, bound } }));
      shown(placed.tags);
      return placed.under;
    },
  };
}

/**
 * How many general tags under the tags made of a universe went with them, as the last press was answered: said under
 * the tools till the next press, nothing when none did.
 */
function useTakenUnder() {
  const [under, setUnder] = useState(0);
  return {
    /** The press [placing] of the universe, its answer kept. */
    placed: async (placing: Promise<number>) => {
      setUnder(0);
      setUnder(await placing);
    },
    line: under > 0 ? <TakenUnder n={under} /> : null,
  };
}

/** The line telling that [n] general tags under the tags went with them to the universe. */
function TakenUnder({ n }: { n: number }) {
  const { t } = useTranslation("tag");
  return <span className="text-xs text-muted-foreground">{t("TagSort.underToo", { count: n })}</span>;
}

/** A choice of a group of the tags, in the groups' order, by their words; with [any], the choice of none first. */
export function GroupSelect({
  value,
  onChange,
  any,
  disabled,
  title,
}: {
  value: TagGroupKey | null;
  onChange: (group: TagGroupKey | null) => void;
  /** The word of no group chosen: the choice of a filter. */
  any?: string;
  disabled?: boolean;
  title?: string;
}) {
  const { t } = useTranslation("tag");
  const groups = useTagGroups();
  return (
    <select
      value={value ?? ""}
      disabled={disabled || !groups.data}
      title={title}
      onChange={(e) => onChange((e.target.value || null) as TagGroupKey | null)}
      className={SELECT}
    >
      {any !== undefined && <option value="">{any}</option>}
      {(groups.data ?? []).map((g) => (
        <option key={g.key} value={g.key}>
          {t(`Group.${g.key}`)}
        </option>
      ))}
    </select>
  );
}

/**
 * The universes' picker of the tags: the universes the server finds by the line typed, by any of their names — the
 * likeliest thirty, never every universe; those [current] shown taken.
 */
export function UniversePicker({ label, current, onPick }: { label: string; current?: string[]; onPick: (universe: { value: string; name: string }) => Promise<unknown> }) {
  const { t } = useTranslation("tag");
  const [line, setLine] = useState<string | null>(null);
  const settled = useSettled(line);
  const found = useUniversesOfEveryType({ query: settled ?? "", limit: PICKED }, settled !== null);
  const universes = found.data?.universes ?? [];
  const options: Option[] = universes.map((u) => ({
    key: u.value,
    name: u.name,
    note: u.description,
    names: [...new Set([u.name, ...u.sites.map((s) => s.name), ...u.entries.map((e) => e.name)])],
    taken: current?.includes(u.value) ?? false,
  }));
  return (
    <Picker
      label={label}
      placeholder={t("TagSort.placeholder")}
      options={options}
      onFilter={setLine}
      loading={found.isLoading}
      error={found.error?.message}
      empty={t("TagSort.empty")}
      onPick={(value) => onPick({ value, name: universes.find((u) => u.value === value)?.name ?? value })}
    />
  );
}

/**
 * The group and the universes of one tag, on its page: the group chosen; every universe the tag is of with who said it
 * — by hand, taken back by its ✕, or the sites by their fandoms, as they say —, another picked, every one bound by hand
 * taken back at once.
 */
export function TagSortFields({ tag }: { tag: TagInfo }) {
  const { t } = useTranslation("tag");
  const sorting = useTagSorting();
  const under = useTakenUnder();
  // A choice is its own press: disabled while it is kept, its failure said under it
  const group = useMutation({ mutationFn: (g: TagGroupKey) => sorting.group([tag.key], g) });
  const byHand = tag.universes.some((u) => u.byHand);
  return (
    <div className="flex flex-col gap-1.5 text-sm">
      <div className="flex flex-wrap items-center gap-2">
        <span className="text-muted-foreground">{t("TagSort.group")}</span>
        <GroupSelect value={tag.group} onChange={(g) => g && group.mutate(g)} disabled={group.isPending} title={t("TagSort.groupTitle")} />
        {group.isError && <span className="text-xs text-destructive">{group.error.message}</span>}
      </div>
      <div className="flex flex-wrap items-center gap-2" title={t("TagSort.universeTitle")}>
        <span className="text-muted-foreground">{t("TagSort.universe")}</span>
        {tag.universes.length === 0 && <span>{t("TagSort.general")}</span>}
        {tag.universes.map((u) => (
          <UniverseSaid key={u.value} universe={u} onUnbind={() => under.placed(sorting.place([tag.key], u.value, false))} />
        ))}
        {byHand && (
          <AsyncButton variant="ghost" size="sm" onClick={() => under.placed(sorting.place([tag.key], undefined, false))} title={t("TagSort.makeGeneralTitle")}>
            {t("TagSort.makeGeneral")}
          </AsyncButton>
        )}
        <UniversePicker label={t("TagSort.choose")} current={tag.universes.map((u) => u.value)} onPick={(u) => under.placed(sorting.place([tag.key], u.value, true))} />
        {under.line}
      </div>
    </div>
  );
}

/**
 * A universe a tag is of, with who said it: bound by hand — by the owner, or by an AI agent, quietly marked —, its ✕
 * taking it back; the sites saying it, by their short titles.
 */
function UniverseSaid({ universe: u, onUnbind }: { universe: TagUniverse; onUnbind: () => Promise<unknown> }) {
  const { t } = useTranslation("tag");
  const hand = u.byHand && (u.saidBy ? t("TagSort.byAgent") : t("TagSort.byHand"));
  const said = [hand, u.sites.length > 0 && t("TagSort.bySites", { sites: u.sites.map(sourceShort).join(", ") })].filter(Boolean).join(", ");
  const titles = [u.saidBy && t("TagSort.byAgentTitle", { agent: u.saidBy }), u.sites.length > 0 && t("TagSort.bySitesTitle", { sites: u.sites.map(sourceTitle).join(", ") })].filter(Boolean);
  return (
    <span className="inline-flex items-center gap-1 rounded-md border px-1.5 py-0.5" title={titles.length > 0 ? titles.join("; ") : undefined}>
      <span>{u.name}</span>
      <span className="text-xs text-muted-foreground">{said}</span>
      {u.byHand && (
        <AsyncButton variant="ghost" size="icon-xs" onClick={onUnbind} title={t("TagSort.unbindTitle")} aria-label={t("TagSort.unbindTitle")}>
          <XIcon />
        </AsyncButton>
      )}
    </span>
  );
}

/**
 * The tools of the tags [chosen] in the list: the group of all of them set at once, a universe they are bound to by
 * hand picked or every one bound so taken back, the choice cleared.
 */
export function TagSortBar({ chosen, onClear, disabled }: { chosen: string[]; onClear: () => void; disabled?: boolean }) {
  const { t } = useTranslation("tag");
  const sorting = useTagSorting();
  const under = useTakenUnder();
  const [group, setGroup] = useState<TagGroupKey>(UNSORTED);
  return (
    <div className="flex flex-wrap items-center gap-2 rounded-lg border bg-muted/40 p-2 text-xs">
      <span className="font-medium">{t("TagList.chosen", { n: chosen.length })}</span>
      <GroupSelect value={group} onChange={(g) => g && setGroup(g)} disabled={disabled} />
      <AsyncButton size="xs" variant="outline" disabled={disabled} onClick={() => sorting.group(chosen, group)} title={t("TagList.setGroupTitle")}>
        {t("TagList.setGroup")}
      </AsyncButton>
      <AsyncButton size="xs" variant="outline" disabled={disabled} onClick={() => under.placed(sorting.place(chosen, undefined, false))} title={t("TagSort.makeGeneralTitle")}>
        {t("TagSort.makeGeneral")}
      </AsyncButton>
      <Button size="xs" variant="ghost" onClick={onClear}>
        {t("TagList.unchoose")}
      </Button>
      <UniversePicker label={t("TagSort.choose")} onPick={(u) => under.placed(sorting.place(chosen, u.value, true))} />
      {under.line}
    </div>
  );
}
