import { useState } from "react";
import { keepPreviousData, useQuery, useQueryClient } from "@tanstack/react-query";
import { CombineIcon, Loader2Icon, SearchIcon, XIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type TagGroupKey } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { usePref } from "@/lib/usePref";
import { useSettled } from "@/lib/useSettled";
import { cn } from "@/lib/utils";
import { followLink, screenHref } from "@/screen/screens";
import { IgnoreButton, type IgnoredFilter, IgnoredSelect, ignoredParam } from "./IgnoreTag";
import { KeepOutButton } from "./KeepOutTag";
import { UNSORTED } from "./tagGroups";
import { TAGS } from "./tagQueries";
import { GroupSelect, TagSortBar, UniversePicker } from "./TagSort";
import { SiteNames, TagNames } from "./TagNames";

/** How many tags a page of the list shows, and adds by "more". */
const PAGE = 100;

/** Whether a tag of the list must come from a site or a catalogue — used on it, bound to an entry of it — must not, or either. */
const SOURCE_FILTERS = ["any", "with", "without"] as const;
type SourceFilter = (typeof SOURCE_FILTERS)[number];

/**
 * The list of the tags, searched by their names and filtered by their sites, by being ignored, by their group and
 * their universe, a page at a time; every row with its marks the user says — keeping its works out, ignored, its group
 * and universe — and the buttons that say them; the tags chosen in it given a group or a universe at once.
 */
export function TagList({ selected }: { selected?: string }) {
  const { t } = useTranslation("tag");
  const [input, setInput] = useState("");
  const query = useSettled(input.trim());
  const [limit, setLimit] = useState(PAGE);
  // Another search: from the first page again
  const [searched, setSearched] = useState(query);
  if (searched !== query) {
    setSearched(query);
    setLimit(PAGE);
  }
  const [bySource, setBySource] = useState<Record<string, SourceFilter>>({});
  const [ignored, setIgnored] = useState<IgnoredFilter>("any");
  // The group and the universe filtered by, kept in the browser (docs/ui.md, section 8)
  const [group, setGroup] = usePref<TagGroupKey | null>("tags.group", null);
  const [universe, setUniverse] = usePref<{ value: string; name: string } | null>("tags.universe", null);
  // The tags marked for the tools of many at once, by their keys
  const [marked, setMarked] = useState<ReadonlySet<string>>(new Set());
  const chosen = (filter: SourceFilter) => Object.keys(bySource).filter((s) => bySource[s] === filter).sort();
  const withSources = chosen("with");
  const withoutSources = chosen("without");
  const queryClient = useQueryClient();
  const listOf = (count: number) => ({
    queryKey: [TAGS, "list", query, withSources, withoutSources, ignored, group, universe?.value, count],
    queryFn: async () =>
      unwrap(
        await api.GET("/api/tags", {
          params: {
            query: {
              query: query || undefined,
              with: withSources,
              without: withoutSources,
              ignored: ignoredParam(ignored),
              group: group ?? undefined,
              universe: universe?.value,
              limit: count,
            },
          },
        }),
      ),
  });
  // The rows shown stay while more of them are read
  const tags = useQuery({ ...listOf(limit), placeholderData: keepPreviousData });
  const page = tags.data;
  const calm = useCalmUpdates(page?.tags, (tag) => tag.key, (a, b) => JSON.stringify(a) === JSON.stringify(b));
  const rows = calm.shown ?? [];
  const choose = (source: string, filter: SourceFilter) => {
    setBySource((was) => ({ ...was, [source]: filter }));
    setLimit(PAGE);
  };
  const toggle = (key: string) => setMarked((was) => (was.has(key) ? new Set([...was].filter((k) => k !== key)) : new Set([...was, key])));
  const allMarked = rows.length > 0 && rows.every((r) => marked.has(r.key));
  return (
    <section className="flex flex-col gap-2">
      <div className="relative">
        <SearchIcon className="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input value={input} onChange={(e) => setInput(e.target.value)} placeholder={t("TagList.searchPlaceholder")} className="pl-8" type="search" />
      </div>
      {page && (
        <div className="flex flex-wrap gap-x-3 gap-y-1.5">
          <IgnoredSelect
            value={ignored}
            onChange={(f) => {
              setIgnored(f);
              setLimit(PAGE);
            }}
          />
          <GroupSelect
            value={group}
            any={t("TagList.anyGroup")}
            title={t("TagList.groupFilter")}
            onChange={(g) => {
              setGroup(g);
              setLimit(PAGE);
            }}
          />
          {page.sources.map((source) => (
            <label key={source} className="flex items-center gap-1.5 text-xs text-muted-foreground" title={t("TagList.sourceFilter", { source: sourceTitle(source) })}>
              {sourceShort(source)}
              <select
                value={bySource[source] ?? "any"}
                onChange={(e) => choose(source, e.target.value as SourceFilter)}
                className={cn(
                  "h-7 rounded-md border border-input bg-transparent px-1.5 text-xs text-foreground outline-none focus-visible:border-ring dark:bg-input/30",
                  (bySource[source] ?? "any") !== "any" && "border-primary",
                )}
              >
                {SOURCE_FILTERS.map((f) => (
                  <option key={f} value={f}>
                    {t(`TagList.source.${f}`)}
                  </option>
                ))}
              </select>
            </label>
          ))}
        </div>
      )}
      {universe ? (
        <span className="flex items-center gap-1 self-start text-xs">
          {t("TagList.universeShown", { name: universe.name })}
          <Button variant="ghost" size="icon-xs" onClick={() => setUniverse(null)} title={t("TagList.universeClear")} aria-label={t("TagList.universeClear")}>
            <XIcon />
          </Button>
        </span>
      ) : (
        <UniversePicker
          label={t("TagList.universeFilter")}
          onPick={async (u) => {
            setUniverse(u);
            setLimit(PAGE);
          }}
        />
      )}
      {marked.size > 0 && <TagSortBar chosen={[...marked]} onClear={() => setMarked(new Set())} disabled={calm.locked} />}
      <div className="flex items-center gap-2 text-xs text-muted-foreground">
        {rows.length > 0 && (
          <input
            type="checkbox"
            checked={allMarked}
            disabled={calm.locked}
            onChange={() => setMarked(allMarked ? new Set() : new Set([...marked, ...rows.map((r) => r.key)]))}
            title={t("TagList.chooseAll")}
            aria-label={t("TagList.chooseAll")}
            className="ml-3 size-3.5"
          />
        )}
        {page && <span>{t("TagList.total", { count: page.total })}</span>}
        {(tags.isFetching || calm.locked) && <Loader2Icon className="size-3.5 animate-spin" />}
      </div>
      {tags.isError && <p className="text-sm text-destructive">{t("TagList.loadError", { error: tags.error.message })}</p>}
      <ul className={cn("flex flex-col divide-y rounded-lg border", calm.locked && "pointer-events-none")} aria-busy={calm.locked}>
        {rows.map((row) => (
          <li key={row.key} ref={calm.rowRef(row.key)} className="flex items-center pr-1.5">
            <input
              type="checkbox"
              checked={marked.has(row.key)}
              disabled={calm.locked}
              onChange={() => toggle(row.key)}
              title={t("TagList.choose")}
              aria-label={t("TagList.choose")}
              className="ml-3 size-3.5 shrink-0"
            />
            <a
              href={screenHref({ kind: "tags", tag: row.key })}
              onClick={(e) => followLink(e, { kind: "tags", tag: row.key })}
              aria-current={row.key === selected ? "page" : undefined}
              className={cn("flex min-w-0 flex-1 items-center gap-2 px-3 py-1.5 text-sm hover:bg-muted/50", row.key === selected && "bg-muted", row.ignored && "opacity-60")}
            >
              {/* The names come first: at least half the row, the sites cut before them */}
              <TagNames tag={row} className="min-w-[50%] flex-1" />
              {row.variants.length > 1 && (
                <Badge variant="secondary" className="shrink-0" title={t("TagList.siteTags", { names: row.variants.map((v) => v.name).join(", ") })}>
                  <CombineIcon /> {row.variants.length}
                </Badge>
              )}
              <SiteNames tag={row} className="min-w-0" />
              {/* Its group, once sorted, and the universes it is of */}
              {(row.group !== UNSORTED || row.universes.length > 0) && (
                <span className="shrink-0 text-[11px] text-muted-foreground">{[row.group !== UNSORTED && t(`Group.${row.group}`), ...row.universes.map((u) => u.name)].filter(Boolean).join(" · ")}</span>
              )}
              <span className="w-10 text-right text-xs tabular-nums text-muted-foreground" title={t("TagList.works")}>
                {row.works}
              </span>
            </a>
            <KeepOutButton tag={row} disabled={calm.locked} />
            <IgnoreButton tag={row} disabled={calm.locked} />
          </li>
        ))}
      </ul>
      {page && rows.length < page.total && (
        <AsyncButton
          variant="outline"
          size="sm"
          disabled={calm.locked}
          onClick={async () => {
            // Read by its own press: busy while it is, the list shown once it is there
            await queryClient.fetchQuery(listOf(limit + PAGE));
            setLimit(limit + PAGE);
          }}
        >
          {t("TagList.more")}
        </AsyncButton>
      )}
    </section>
  );
}
