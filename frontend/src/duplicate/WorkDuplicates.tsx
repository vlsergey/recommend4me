import { type ReactNode, useEffect, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ExternalLinkIcon, LibraryBigIcon, SearchIcon, Undo2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, refKey, sameItem, unwrap, type ContentTypeInfo, type DuplicatePair, type DuplicateWork, type ItemRef, type WorkRelation, type WorkSite } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import type { Corrections } from "@/correction/useCorrections";
import { percent } from "@/i18n/format";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { itemKey } from "@/item/lists";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { cn } from "@/lib/utils";
import { afterWord } from "./pairWorks";
import { useWorkSearch } from "./workSearch";

type Verdict = NonNullable<DuplicatePair["answer"]>;

const VERDICTS: { verdict: Verdict; word: "same" | "different" | "translation" | "partial" | "series" }[] = [
  { verdict: "SAME", word: "same" },
  { verdict: "DIFFERENT", word: "different" },
  { verdict: "TRANSLATION", word: "translation" },
  { verdict: "PARTIAL", word: "partial" },
  { verdict: "SERIES", word: "series" },
];

/** The word of a kind of relation of two works, as the buttons name it; works of one series are shown with their series. */
const RELATION_WORDS = {
  TRANSLATION: "PairRow.translation",
  PARTIAL: "PairRow.partial",
} as const satisfies Record<WorkRelation["kind"], string>;

/** How many pairs are shown at first and by each press for more: a work may be the likeliest of hundreds of others, none hidden. */
const STEP = 10;

const duplicatesKey = (item: ItemRef) => ["itemDuplicates", item.source, item.item];

/** The cache key of a pair of this work and a work found by hand: [PAIR, type, this item, the other]. */
const PAIR = "workPair";

const ref = (w: ItemRef): ItemRef => ({ source: w.source, item: w.item });

/**
 * THE POSSIBLE DUPLICATES OF THIS WORK, one list under a search field. Of an empty field, what the search of the
 * duplicates found for the work, of any item of it, the likeliest first; of a line typed, the works it finds
 * ([useWorkSearch] — by words as the list searches, or at an address pasted), each compared with this work as the
 * screen of the duplicates compares a pair, in the search's order, its versions shown calmly ([useCalmUpdates],
 * docs/ui.md 1). Either answered alike, as on the screen of the duplicates; "one work" links them as the work's own
 * search does. An answer is written and shown once kept: nothing is read for it.
 */
export function WorkDuplicates({ type, item, sites, corrections }: { type: ContentTypeInfo; item: ItemRef; sites: WorkSite[]; corrections: Corrections }) {
  const { t } = useTranslation("duplicate");
  const [input, setInput] = useState("");
  const [line, setLine] = useState("");
  useEffect(() => {
    const timer = setTimeout(() => setLine(input.trim()), 300);
    return () => clearTimeout(timer);
  }, [input]);
  const queryClient = useQueryClient();
  /** The word on [p] kept: every pair read of the same two works has it at once, a word being on the works ([afterWord]). */
  const answered = (p: DuplicatePair, answer: Verdict | undefined) => {
    queryClient.setQueryData<DuplicatePair[]>(duplicatesKey(item), (all) => all && afterWord(p, answer, all));
    for (const [key, pair] of queryClient.getQueriesData<DuplicatePair>({ queryKey: [PAIR, type.id, refKey(item)] }))
      if (pair) queryClient.setQueryData(key, afterWord(p, answer, [pair])[0]);
  };
  const answer = async (p: DuplicatePair, other: ItemRef, verdict: Verdict) => {
    if (verdict === "SAME") await corrections.link(other);
    else ensureOk(await api.PUT("/api/types/{type}/duplicates/answer", { params: { path: { type: type.id } }, body: { first: ref(p.first), second: ref(p.second), verdict } }));
    answered(p, verdict);
  };
  const unanswer = async (p: DuplicatePair) => {
    ensureOk(
      await api.DELETE("/api/types/{type}/duplicates/answer", {
        params: { path: { type: type.id }, query: { source: p.first.source, item: p.first.item, otherSource: p.second.source, otherItem: p.second.item } },
      }),
    );
    answered(p, undefined);
  };
  const row = (p: DuplicatePair, other: DuplicateWork) => <PairRow p={p} other={other} onAnswer={(v) => answer(p, ref(other), v)} onUnanswer={() => unanswer(p)} />;
  return (
    // biome-ignore lint/a11y/noStaticElementInteractions: not a control itself; it only keeps the keys typed in its search from reaching the screen around it
    <div className="flex flex-col gap-2" onKeyDown={(e) => e.stopPropagation()}>
      <div className="relative">
        <SearchIcon className="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input value={input} onChange={(e) => setInput(e.target.value)} placeholder={t("WorkDuplicates.search")} className="h-8 pl-8" type="search" />
      </div>
      {line === "" ? <FoundPairs item={item} sites={sites} row={row} /> : <SearchedPairs type={type} item={item} sites={sites} line={line} row={row} />}
    </div>
  );
}

type Row = (p: DuplicatePair, other: DuplicateWork) => ReactNode;

/** What the search of the duplicates found for this work, the likeliest first, [STEP] more by a press: a work may be the likeliest of hundreds of others, none hidden. */
function FoundPairs({ item, sites, row }: { item: ItemRef; sites: WorkSite[]; row: Row }) {
  const { t } = useTranslation("duplicate");
  const [count, setCount] = useState(STEP);
  const pairs = useQuery({
    queryKey: duplicatesKey(item),
    queryFn: async () => unwrap(await api.GET("/api/items/{source}/{item}/duplicates", { params: { path: item } })),
  });
  if (pairs.isLoading) return <Skeleton className="h-16 w-full" />;
  if (!pairs.data || pairs.data.length === 0) return null;
  return (
    <ul className="flex flex-col gap-2 text-sm">
      {pairs.data.slice(0, count).map((p) => {
        // The side of the pair that is not of this work
        const other = sites.some((s) => sameItem(s, p.first)) ? p.second : p.first;
        return <li key={refKey(other)}>{row(p, other)}</li>;
      })}
      {pairs.data.length > count && (
        <li>
          <Button variant="ghost" size="xs" onClick={() => setCount(count + STEP)}>
            {t("WorkDuplicates.more", { shown: count, total: pairs.data.length })}
          </Button>
        </li>
      )}
    </ul>
  );
}

/** The works [line] finds, [STEP] at most, none of this work's items, each a pair with this work. */
function SearchedPairs({ type, item, sites, line, row }: { type: ContentTypeInfo; item: ItemRef; sites: WorkSite[]; line: string; row: Row }) {
  const { t } = useTranslation("duplicate");
  const ofThisWork = (found: ItemRef) => sameItem(found, item) || sites.some((s) => sameItem(s, found));
  const search = useWorkSearch(type.id, line, STEP + sites.length, ofThisWork);
  const calm = useCalmUpdates(search.found?.slice(0, STEP), refKey, sameItem);
  const shown = calm.shown ?? [];
  return (
    <>
      {(search.searching || calm.locked) && shown.length === 0 && <Skeleton className="h-16 w-full" />}
      {search.done && shown.length === 0 && <div className="text-xs text-muted-foreground">{t("WorkDuplicates.nothingFound")}</div>}
      <ul className={cn("flex flex-col gap-2 text-sm", calm.locked && "pointer-events-none opacity-70")} aria-busy={calm.locked || search.searching}>
        {shown.map((found) => (
          <li key={refKey(found)} ref={calm.rowRef(refKey(found))}>
            <SearchedPair type={type} item={item} found={found} row={row} />
          </li>
        ))}
      </ul>
    </>
  );
}

/** A work found compared with this one as the screen of the duplicates compares a pair. */
function SearchedPair({ type, item, found, row }: { type: ContentTypeInfo; item: ItemRef; found: ItemRef; row: Row }) {
  const pair = useQuery({
    queryKey: [PAIR, type.id, refKey(item), refKey(found)],
    queryFn: async () =>
      unwrap(
        await api.GET("/api/types/{type}/duplicates/pair", {
          params: { path: { type: type.id }, query: { source: item.source, item: item.item, otherSource: found.source, otherItem: found.item } },
        }),
      ),
  });
  if (!pair.data) return <Skeleton className="h-14 w-full" />;
  const p = pair.data;
  return row(p, sameItem(p.first, found) ? p.first : p.second);
}

/** A pair of this work and [other]: its site, title and chances, and the words to say of it. */
function PairRow({ p, other, onAnswer, onUnanswer }: { p: DuplicatePair; other: DuplicateWork; onAnswer: (v: Verdict) => Promise<void>; onUnanswer: () => Promise<void> }) {
  const { t } = useTranslation("duplicate");
  return (
    <div className="flex flex-col gap-1 rounded-lg border p-2">
      <div className="flex items-baseline gap-2">
        <span className="shrink-0 text-xs text-muted-foreground" title={sourceTitle(other.source)}>
          {sourceShort(other.source)}
        </span>
        <a href={other.url} target="_blank" rel="noreferrer" className="min-w-0 flex-1 underline-offset-2 hover:underline">
          {other.title}
          <ExternalLinkIcon className="ml-1 inline size-3 opacity-60" />
        </a>
        {p.chance != null && (
          <span className="shrink-0 text-xs tabular-nums text-muted-foreground" title={t("PairRow.chanceHint")}>
            {percent(p.chance)}
          </span>
        )}
        {p.seriesChance != null && (
          <span className="flex shrink-0 items-center gap-0.5 text-xs tabular-nums text-muted-foreground" title={t("PairRow.seriesChanceHint")}>
            <LibraryBigIcon className="size-3" /> {percent(p.seriesChance)}
          </span>
        )}
      </div>
      <div className="flex flex-wrap gap-1">
        {VERDICTS.map(({ verdict, word }) => (
          <AsyncButton
            key={verdict}
            size="xs"
            variant={p.answer === verdict ? "default" : "outline"}
            disabled={p.answer === verdict || (verdict === "DIFFERENT" && p.inOneSeries === true)}
            title={t(verdict === "DIFFERENT" && p.inOneSeries ? "PairRow.differentHeldHint" : `PairRow.${word}Hint`)}
            onClick={() => onAnswer(verdict)}
          >
            {t(`PairRow.${word}`)}
          </AsyncButton>
        ))}
        {p.derived && (
          <span className="self-center text-xs text-muted-foreground" title={t("PairRow.derivedHint")}>
            {t("PairRow.derived")}
          </span>
        )}
        {/* Always in its place, of no answer disabled: a word given moves no button */}
        <AsyncButton size="xs" variant="ghost" icon={<Undo2Icon />} disabled={!p.answer} title={t("PairRow.unanswerHint")} onClick={onUnanswer}>
          {t("PairRow.unanswer")}
        </AsyncButton>
      </div>
    </div>
  );
}

/** The works said to be related to this one, each word taken back by ↺: the work read anew, its list here being of it. */
export function WorkRelations({ type, item, relations }: { type: ContentTypeInfo; item: ItemRef; relations: WorkRelation[] }) {
  const { t } = useTranslation("duplicate");
  const queryClient = useQueryClient();
  if (relations.length === 0) return null;
  const takeBack = async (r: WorkRelation) => {
    ensureOk(
      await api.DELETE("/api/types/{type}/duplicates/answer", {
        params: { path: { type: type.id }, query: { source: item.source, item: item.item, otherSource: r.source, otherItem: r.item } },
      }),
    );
    queryClient.invalidateQueries({ queryKey: itemKey(item) });
  };
  return (
    <ul className="flex flex-col gap-1 text-sm">
      {relations.map((r) => (
        <li key={refKey(r)} className="flex items-baseline gap-2">
          <span className="shrink-0 text-xs text-muted-foreground">{t(RELATION_WORDS[r.kind])}</span>
          <span className="shrink-0 text-xs text-muted-foreground" title={sourceTitle(r.source)}>
            {sourceShort(r.source)}
          </span>
          <a href={r.url} target="_blank" rel="noreferrer" className="min-w-0 flex-1 underline-offset-2 hover:underline">
            {r.title}
          </a>
          <AsyncButton size="icon-xs" variant="ghost" icon={<Undo2Icon />} title={t("PairRow.unanswerHint")} onClick={() => takeBack(r)} />
        </li>
      ))}
    </ul>
  );
}
