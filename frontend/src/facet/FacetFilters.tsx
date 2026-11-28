import { useEffect, useState } from "react";
import { useInfiniteQuery, useQuery } from "@tanstack/react-query";
import { ChevronDownIcon, Loader2Icon, SearchIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type FacetFilter, type FilterValue } from "@/api/client";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuCheckboxItem,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { label, valueName } from "@/i18n/label";
import { cn } from "@/lib/utils";

/**
 * What a filter facet shows, kept as the user meant it: the values hidden — every other shows, a
 * value a site adds later too — or, given [shown], those alone — every other hidden, one added
 * later too; and whether the works without any value of it are hidden. Two fandoms checked of
 * none are those two; one unchecked of all is that one hidden.
 */
export type FacetChoice = {
  hidden?: string[];
  shown?: string[];
  withoutHidden?: boolean;
  /** Of a scale (FacetFilter.ordered): the mildest value shown and the strongest, by key; an end left out open. */
  from?: string;
  to?: string;
};

/** The facets that hide anything, by facet id. */
export type FacetSelection = Record<string, FacetChoice>;

export const NOTHING_HIDDEN: FacetSelection = {};

export function isFiltered(s: FacetSelection): boolean {
  return Object.keys(s).length > 0;
}

/** Whether a value of a facet shows by the choice. */
function isShown(choice: FacetChoice | undefined, key: string): boolean {
  if (!choice) return true;
  return choice.shown ? choice.shown.includes(key) : !(choice.hidden ?? []).includes(key);
}

/**
 * The choice of a facet with the value [key] shown or not ([on]), in its own kind: of a list of the
 * shown, that list; else of the hidden — a value a site adds later showing. Null when it hides
 * nothing. Every value of the facet is not needed: a page of them is read at a time.
 */
export function toggled(choice: FacetChoice | undefined, key: string, on: boolean): FacetChoice | null {
  const withoutHidden = choice?.withoutHidden ?? false;
  if (choice?.shown) {
    const shown = on ? [...new Set([...choice.shown, key])] : choice.shown.filter((k) => k !== key);
    return { shown, withoutHidden };
  }
  const hidden = on ? (choice?.hidden ?? []).filter((k) => k !== key) : [...new Set([...(choice?.hidden ?? []), key])];
  return hidden.length === 0 && !withoutHidden ? null : { hidden, withoutHidden };
}

/**
 * The choices as the list asks for them, as they are kept — the shorter list at the choice: the
 * values of a filter are not read till it is opened, and the list waits for none of them.
 */
export function facetQuery(selection: FacetSelection) {
  return Object.entries(selection).map(([facet, choice]) =>
    // Of a scale, its ends alone
    choice.from !== undefined || choice.to !== undefined ? { facet, from: choice.from, to: choice.to } : { facet, ...choice },
  );
}

/**
 * A remembered selection as it is kept now: of the old form — every value hidden as
 * "<facet id>=<value key>", and the facets hiding their works without values — the hidden values
 * of each facet; without the facets of the old "<source>:<key>" ids, which the backend knows no more.
 */
export function validSelection(s: unknown): FacetSelection {
  const current = (facetId: string) => !facetId.includes(":");
  if (s && typeof s === "object" && Array.isArray((s as { hidden?: unknown }).hidden)) {
    const old = s as { hidden: string[]; hiddenWithout?: string[] };
    const out: FacetSelection = {};
    for (const ref of old.hidden) {
      const at = ref.indexOf("=");
      const facet = ref.slice(0, Math.max(0, at));
      if (at > 0 && current(facet)) out[facet] = { ...out[facet], hidden: [...(out[facet]?.hidden ?? []), ref.slice(at + 1)] };
    }
    for (const facet of (old.hiddenWithout ?? []).filter(current)) out[facet] = { hidden: [], ...out[facet], withoutHidden: true };
    return out;
  }
  return (s as FacetSelection | null) ?? NOTHING_HIDDEN;
}

/** A list this long gets a line to find a value in. */
const FINDABLE = 15;

/** The filter facets of the type, without their values: no work read, at once. */
export function useFacets(type: string) {
  return useQuery({
    queryKey: ["facets", type],
    queryFn: async () => unwrap(await api.GET("/api/types/{type}/facets", { params: { path: { type } } })),
  });
}

/** How many values of a filter a page of it holds: the next page asked for by a press. */
const PAGE = 50;

/**
 * The values of one filter with how many works have each, read apart — when it is opened, or has a
 * choice to name ([enabled]) — a page at a time, the most works first, of those named holding
 * [query] when one is; the values [keys] of the choice told besides, to name it. Of a scale every
 * value, in its order, one page.
 */
function useFilterValues(type: string, facet: string, enabled: boolean, query = "", keys: string[] = []) {
  return useInfiniteQuery({
    queryKey: ["facets", type, facet, query, keys],
    enabled,
    initialPageParam: 0,
    queryFn: async ({ pageParam }) =>
      unwrap(
        await api.GET("/api/types/{type}/facets/{facet}/values", {
          params: { path: { type, facet }, query: { query: query || undefined, offset: pageParam, limit: PAGE, keys: keys.length ? keys : undefined } },
        }),
      ),
    getNextPageParam: (last, pages) => {
      const read = pages.reduce((n, p) => n + p.values.length, 0);
      return read < last.total && last.values.length > 0 ? read : undefined;
    },
  });
}

/** The [text] as it stands once it has not changed for a quarter of a second: what is asked of the server. */
function useSettled(text: string): string {
  const [settled, setSettled] = useState(text);
  useEffect(() => {
    const timer = setTimeout(() => setSettled(text), 250);
    return () => clearTimeout(timer);
  }, [text]);
  return settled;
}

/** How many works have a value: the model's expectation marked "≈"; nothing when not known. */
function Count({ value }: { value: FilterValue }) {
  const { t } = useTranslation("facet");
  if (value.items === undefined) return null;
  return (
    <span className="text-xs tabular-nums text-muted-foreground" title={value.estimated ? t("FacetDropdown.estimatedHint") : undefined}>
      {value.estimated ? "≈" : ""}
      {value.items}
    </span>
  );
}

/** What the drop-down shows while its values are read, or why they are not. */
function Reading({ values }: { values: { isLoading: boolean; isError: boolean; error: Error | null } }) {
  const { t } = useTranslation("facet");
  if (values.isLoading) return <Loader2Icon className="mx-auto my-2 size-4 animate-spin text-muted-foreground" />;
  if (values.isError) return <p className="px-2 py-1 text-xs text-destructive">{t("FacetDropdown.loadFailed", { error: values.error?.message })}</p>;
  return null;
}

/**
 * A drop-down list of checkboxes for every filter facet of the content type, all checked at
 * first. A work shows when, in every facet, it has a checked value — or none of the facet's, with
 * that line checked.
 */
export function FacetFilters({ type, value, onChange }: { type: string; value: FacetSelection; onChange: (v: FacetSelection) => void }) {
  const facets = useFacets(type);
  return (
    // No box of its own: every facet is an item of the toolbar, wrapped to the next line alone
    <div className="contents">
      {(facets.data ?? []).map((f) =>
        f.ordered ? (
          <ScaleDropdown key={f.id} type={type} facet={f} value={value} onChange={onChange} />
        ) : (
          <FacetDropdown key={f.id} type={type} facet={f} value={value} onChange={onChange} />
        ),
      )}
    </div>
  );
}

/**
 * A facet whose values are a scale — the age rating: the works from one value of it to another, both
 * in — two rows of its values, from the mildest, the ends chosen; every one at first.
 */
function ScaleDropdown({ type, facet, value, onChange }: { type: string; facet: FacetFilter; value: FacetSelection; onChange: (v: FacetSelection) => void }) {
  const { t } = useTranslation("facet");
  const choice = value[facet.id];
  const [open, setOpen] = useState(false);
  const read = useFilterValues(type, facet.id, open || choice !== undefined);
  const scale = read.data?.pages[0]?.values ?? [];
  const keys = scale.map((v) => v.key);
  const from = Math.max(0, choice?.from ? keys.indexOf(choice.from) : 0);
  const toAt = choice?.to ? keys.indexOf(choice.to) : -1;
  const to = toAt >= 0 ? toAt : keys.length - 1;
  const whole = from === 0 && to === keys.length - 1;
  const name = (i: number) => (scale[i] ? valueName(scale[i]) : "…");
  const summary = whole || keys.length === 0 ? null : from === to ? name(from) : `${name(from)} – ${name(to)}`;
  /** The ends chosen anew: the whole scale is no choice; the other facets' kept. */
  const choose = (lo: number, hi: number) => {
    const rest = { ...value };
    delete rest[facet.id];
    const [a, b] = lo <= hi ? [lo, hi] : [hi, lo];
    onChange(a === 0 && b === keys.length - 1 ? rest : { ...rest, [facet.id]: { from: a > 0 ? keys[a] : undefined, to: b < keys.length - 1 ? keys[b] : undefined } });
  };
  const row = (word: string, at: number, pick: (i: number) => void) => (
    <div className="flex items-center gap-1 px-1 py-1">
      <span className="w-8 text-xs text-muted-foreground">{word}</span>
      {scale.map((v, i) => (
        <Button
          key={v.key}
          size="xs"
          variant={i === at ? "default" : "outline"}
          onClick={() => pick(i)}
          title={v.items === undefined ? undefined : t(v.estimated ? "ScaleDropdown.worksEstimated" : "ScaleDropdown.works", { count: v.items })}
        >
          {valueName(v)}
        </Button>
      ))}
    </div>
  );
  return (
    <DropdownMenu onOpenChange={setOpen}>
      <DropdownMenuTrigger render={<Button variant="outline" size="sm" className={cn(summary && "border-primary/60")} />}>
        <span className="max-w-44 truncate">
          {label(facet.labelKey)}
          {summary && <span className="font-semibold">: {summary}</span>}
        </span>
        <ChevronDownIcon className="opacity-60" />
      </DropdownMenuTrigger>
      <DropdownMenuContent className="w-auto">
        <Reading values={read} />
        {keys.length > 0 && row(t("ScaleDropdown.from"), from, (i) => choose(i, Math.max(i, to)))}
        {keys.length > 0 && row(t("ScaleDropdown.to"), to, (i) => choose(Math.min(from, i), i))}
        <DropdownMenuSeparator />
        <DropdownMenuItem className="justify-center" onClick={() => choose(0, keys.length - 1)} closeOnClick={false} disabled={whole || keys.length === 0}>
          {t("FacetDropdown.all")}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

function FacetDropdown({ type, facet, value, onChange }: { type: string; facet: FacetFilter; value: FacetSelection; onChange: (v: FacetSelection) => void }) {
  const { t } = useTranslation("facet");
  const [find, setFind] = useState("");
  const [open, setOpen] = useState(false);
  const noneLabelKey = facet.noneLabelKey;
  const hasWithout = noneLabelKey !== undefined && noneLabelKey !== "";
  const withoutLabel = hasWithout ? label(noneLabelKey) : "";
  const choice = value[facet.id];
  // Read when opened, or when chosen by: its summary names what is shown — the values of the choice told besides
  const needle = useSettled(find.trim());
  const read = useFilterValues(type, facet.id, open || choice !== undefined, needle, choice?.shown ?? []);
  const listed = read.data?.pages.flatMap((p) => p.values) ?? [];
  const first = read.data?.pages[0];
  // Of every value, not of those found by a name
  const whole = useFilterValues(type, facet.id, choice !== undefined && needle !== "", "", choice?.shown ?? []);
  const unfound = needle ? whole.data?.pages[0] : first;
  const count = unfound?.total ?? 0;
  const withoutShown = !choice?.withoutHidden;
  const total = count + (hasWithout ? 1 : 0);
  const shownValues = choice?.shown ?? null;
  const shown = (shownValues ? shownValues.length : count - (choice?.hidden?.length ?? 0)) + (hasWithout && withoutShown ? 1 : 0);
  const named = (key: string) => {
    const v = [...(unfound?.asked ?? []), ...listed].find((x) => x.key === key);
    return v ? valueName(v) : key;
  };
  // All shown says nothing; one shown is named; else how many of how many
  const summary = !unfound
    ? null
    : !choice
      ? null
      : shown === 0
        ? t("FacetDropdown.summaryNone")
        : shown === 1 && shownValues
          ? (shownValues[0] ? named(shownValues[0]) : withoutLabel)
          : t("FacetDropdown.summaryCount", { shown, total });

  // The facet's own choice written anew; the other facets' kept
  const set = (next: FacetChoice | null) => {
    const rest = { ...value };
    delete rest[facet.id];
    onChange(next ? { ...rest, [facet.id]: next } : rest);
  };
  const toggle = (key: string, on: boolean) => set(toggled(choice, key, on));
  const toggleWithout = (on: boolean) => {
    const next = { ...(choice ?? { hidden: [] }), withoutHidden: !on };
    set(!next.shown && (next.hidden ?? []).length === 0 && !next.withoutHidden ? null : next);
  };
  const all = () => set(null);
  const none = () => set({ shown: [], withoutHidden: hasWithout });

  return (
    <DropdownMenu
      onOpenChange={(opened) => {
        setOpen(opened);
        if (!opened) setFind("");
      }}
    >
      <DropdownMenuTrigger render={<Button variant="outline" size="sm" className={cn(summary && "border-primary/60")} />}>
        <span className="max-w-44 truncate">
          {label(facet.labelKey)}
          {summary && <span className="font-semibold">: {summary}</span>}
        </span>
        <ChevronDownIcon className="opacity-60" />
      </DropdownMenuTrigger>
      <DropdownMenuContent className="max-h-[70vh] w-auto min-w-56">
        <div className="flex gap-1">
          <DropdownMenuItem className="flex-1 justify-center" onClick={all} closeOnClick={false} disabled={!choice}>
            {t("FacetDropdown.all")}
          </DropdownMenuItem>
          <DropdownMenuItem className="flex-1 justify-center" onClick={none} closeOnClick={false} disabled={shown === 0}>
            {t("FacetDropdown.none")}
          </DropdownMenuItem>
        </div>
        {(count > FINDABLE || needle !== "") && (
          <div className="relative px-1 py-1">
            <SearchIcon className="pointer-events-none absolute top-1/2 left-3 size-3.5 -translate-y-1/2 text-muted-foreground" />
            <input
              value={find}
              onChange={(e) => setFind(e.target.value)}
              // The menu's own keys (type-ahead, arrows) must not take the letters typed here
              onKeyDown={(e) => e.key !== "Escape" && e.stopPropagation()}
              placeholder={t("FacetDropdown.findPlaceholder")}
              className="h-7 w-full rounded-md border border-input bg-transparent pr-2 pl-7 text-sm outline-none focus-visible:border-ring"
            />
          </div>
        )}
        <DropdownMenuSeparator />
        <Reading values={read} />
        {read.data && listed.length === 0 && <p className="px-2 py-1 text-xs text-muted-foreground">{t("FacetDropdown.noValues")}</p>}
        {listed.map((v) => (
          <DropdownMenuCheckboxItem key={v.key} checked={isShown(choice, v.key)} onCheckedChange={(on) => toggle(v.key, on)} closeOnClick={false}>
            <span className="flex-1">{valueName(v)}</span>
            <Count value={v} />
          </DropdownMenuCheckboxItem>
        ))}
        {read.hasNextPage && (
          <DropdownMenuItem className="justify-center" onClick={() => void read.fetchNextPage()} closeOnClick={false} disabled={read.isFetchingNextPage}>
            {read.isFetchingNextPage && <Loader2Icon className="animate-spin" />} {t("FacetDropdown.more", { shown: listed.length, total: first?.total ?? 0 })}
          </DropdownMenuItem>
        )}
        {hasWithout && first && !needle && (
          <DropdownMenuCheckboxItem checked={withoutShown} onCheckedChange={toggleWithout} closeOnClick={false}>
            <span className="flex-1 italic">{withoutLabel}</span>
            {first.itemsWithout !== undefined && <span className="text-xs tabular-nums text-muted-foreground">{first.itemsWithout}</span>}
          </DropdownMenuCheckboxItem>
        )}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
