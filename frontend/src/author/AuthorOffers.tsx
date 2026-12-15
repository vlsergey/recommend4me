import { type ReactNode, useEffect, useState } from "react";
import { keepPreviousData, type QueryClient, type UseQueryResult, useQueries, useQueryClient } from "@tanstack/react-query";
import { CheckIcon, Loader2Icon, PercentIcon, RefreshCwIcon, SplitIcon, Undo2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, unwrap, type AuthorOffer, type AuthorOfferPage, type AuthorOfferRow, type AuthorSaid, type AuthorWork, type ContentTypeInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Refreshable } from "@/components/Refreshable";
import { WorkPairDialog } from "@/duplicate/WorkPairDialog";
import { Button } from "@/components/ui/button";
import { ago, formatDate, percent } from "@/i18n/format";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { cn } from "@/lib/utils";
import { useTask } from "@/task/useTask";
import { AuthorHead, authorsKey, WorkLink } from "./pieces";

/** How many pairs a page shows, and how many more each "more" adds. */
const PAGE = 30;

/** How many pairs of works an offer shows before they are asked for: the strongest, enough to judge by. */
const PAIRS_SHOWN = 5;

type Verdict = "SAME" | "DIFFERENT" | "PARTIAL" | "NONE";

/** Of a site, whether one of the two authors of a pair has an account with works there: it does not matter, yes, no. */
export type Has = "any" | "yes" | "no";

/** The sites a filter of [has] asks for — one of the two has an account there — and those it refuses — neither has. */
const sitesOf = (has: Record<string, Has>, which: Has) => {
  const out = Object.entries(has)
    .filter(([, h]) => h === which)
    .map(([site]) => site)
    .sort();
  return out.length > 0 ? out : undefined;
};

/** The author of a site an answer names a side by: theirs whatever the normalized authors merged since the row was read. */
const accountOf = ({ sites: [site] }: AuthorOffer["first"]) => ({ source: site.source, author: site.author });

/** A row: a pair of authors, the smaller id first. */
const rowOf = (o: AuthorOfferRow) => `${o.first}|${o.second}`;

/** The row a card is of. */
const cardRowOf = (c: AuthorOffer) => `${c.first.id}|${c.second.id}`;

/** A row read again the same: what tells of it. */
const sameRow = (a: AuthorOfferRow, b: AuthorOfferRow) =>
  a.matching === b.matching &&
  Math.round(a.expected * 10) === Math.round(b.expected * 10) &&
  a.said === b.said &&
  a.saidBy === b.saidBy &&
  a.oneEntry === b.oneEntry &&
  Math.round((a.chance ?? 0) * 1000) === Math.round((b.chance ?? 0) * 1000) &&
  Math.round((a.manner ?? -1) * 1000) === Math.round((b.manner ?? -1) * 1000);

/** The key of the card of the pair [row] in the cache of the queries, under the lists of the authors. */
const cardKey = (type: string, row: string) => [...authorsKey(type), "offerCard", row];

/** Of every type, the rows whose cards are asked for and not read yet: read together, a page of them a request. */
const waiting = new Map<string, { row: AuthorOfferRow; done: (card: AuthorOffer | null) => void; failed: (e: unknown) => void }[]>();

/**
 * The card of the pair [row] — null of a pair gone: an author of it merged into another since the search —, read with
 * the cards of the other rows asked for at the same moment, a page of them a request.
 */
function readCard(type: string, row: AuthorOfferRow): Promise<AuthorOffer | null> {
  return new Promise((done, failed) => {
    const queue = waiting.get(type) ?? [];
    if (queue.length === 0) {
      waiting.set(type, queue);
      // Every card asked for by this drawing of the rows, read together after it
      setTimeout(() => {
        waiting.delete(type);
        for (let from = 0; from < queue.length; from += PAGE) {
          const chunk = queue.slice(from, from + PAGE);
          const pairs = chunk.map(({ row: r }) => ({ first: r.first, second: r.second }));
          api
            .POST("/api/types/{type}/authors/offers/cards", { params: { path: { type } }, body: { pairs } })
            .then((answer) => {
              const read = new Map(unwrap(answer).map((c) => [cardRowOf(c), c]));
              for (const w of chunk) w.done(read.get(rowOf(w.row)) ?? null);
            })
            .catch((e: unknown) => {
              for (const w of chunk) w.failed(e);
            });
        }
      }, 0);
    }
    queue.push({ row, done, failed });
  });
}

/**
 * THE CARDS OF THE PAIRS SHOWN, read by the interface itself after their rows came (owner, 2026-11-30: "the card of a
 * pair need not be made in the same answer: give the authors' ids and the rest of DuckDB to draw the answer quickly,
 * the UI loads what it needs of the cards of the pairs"): of every row shown its card in the cache of the queries by
 * its own key, those not read yet asked for together, a page of them a request. A card is kept — another tab, another
 * filter, a row answered on leave the others as they are —; read again where its authors changed: of the two merged
 * (`forgetCards`), of every pair once a search has ended, the card shown till the new one comes. A pair asked of no card
 * given is gone (null).
 */
function useOfferCards(type: string, rows: AuthorOfferRow[]) {
  const results = useQueries({
    queries: rows.map((r) => ({
      queryKey: cardKey(type, rowOf(r)),
      queryFn: () => readCard(type, r),
      staleTime: Number.POSITIVE_INFINITY,
    })),
  });
  const cards = new Map<string, AuthorOffer | null | undefined>(rows.map((r, k) => [rowOf(r), results[k]?.data]));
  const failed = results.find((q) => q.error)?.error?.message;
  return { cards, failed };
}

/** The cards of the pairs of the authors [ids] read again where they are shown: their authors changed. */
function forgetCards(queryClient: QueryClient, type: string, ids: number[]) {
  queryClient.invalidateQueries({
    queryKey: [...authorsKey(type), "offerCard"],
    predicate: (q) => {
      const [first, second] = String(q.queryKey[3]).split("|").map(Number);
      return ids.includes(first) || ids.includes(second);
    },
  });
}

const noneWord = { OFFERED: "Offers.none", DIFFERENT: "Offers.noneDifferent", PARTIAL: "Offers.nonePartial", ALL: "Offers.noneOfAuthor" } as const;

/**
 * The pairs of authors by what was [said] of them, of one [author] when given, of the sites [has] lets. A filter
 * changed starts the list again from its first page, the rows shown calmly. On a tab of the screen
 * a row answered on leaves at once, nothing read again for it. In an author's card the pair stays with its
 * word, shown in its place, the other lists read when shown next; [onMerged] is told of a merge — the author the
 * card is of may be no more — and the lists of the authors are read anew.
 */
type OffersProps = {
  type: ContentTypeInfo;
  said: AuthorSaid;
  author?: number;
  has?: Record<string, Has>;
  onOpen: (id: number) => void;
  onMerged?: () => void;
};

export function Offers({
  area,
  ...props
}: OffersProps & {
  /** The area reading the list again as often as the user chose; of none — the list in an author's card — never by itself. */
  area?: string;
}) {
  const { type, said, author, has = {} } = props;
  const queryClient = useQueryClient();
  const [limit, setLimit] = useState(PAGE);
  const onSite = sitesOf(has, "yes");
  const offSite = sitesOf(has, "no");
  // Another filter: from the first page again
  const filtered = JSON.stringify([onSite, offSite]);
  const [filteredBefore, setFilteredBefore] = useState(filtered);
  if (filteredBefore !== filtered) {
    setFilteredBefore(filtered);
    setLimit(PAGE);
  }
  const listOf = (count: number) => ({
    queryKey: [...authorsKey(type.id), "offers", said, author, onSite, offSite, count],
    queryFn: async () =>
      unwrap(
        await api.GET("/api/types/{type}/authors/offers", { params: { path: { type: type.id }, query: { said, author, onSite, offSite, offset: 0, limit: count } } }),
      ),
  });
  // The rows shown stay while more of them are read
  return (
    <Refreshable id={area} read={{ ...listOf(limit), placeholderData: keepPreviousData }}>
      {(list, controls) => (
        <OffersView
          {...props}
          list={list}
          controls={controls}
          more={async () => {
            // Read by its own press: busy while it is, the list shown once it is there
            await queryClient.fetchQuery(listOf(limit + PAGE));
            setLimit(limit + PAGE);
          }}
        />
      )}
    </Refreshable>
  );
}

/** The pairs as read: their bar with the controls of reading them again, their rows, a page more on asking. */
function OffersView({
  type,
  said,
  author,
  onOpen,
  onMerged,
  list,
  controls,
  more,
}: OffersProps & { list: UseQueryResult<AuthorOfferPage>; controls: ReactNode; more: () => Promise<void> }) {
  const { t } = useTranslation("author");
  const queryClient = useQueryClient();
  const data = list.data;
  // The search of the authors' duplicates, a work of the queue as the works' is: by the user's pressing, its state read
  // again while it is to come, the pairs read once it has ended
  const search = useTask({ what: "searchAuthorDuplicates", type: type.id }, () => queryClient.invalidateQueries({ queryKey: authorsKey(type.id) }));
  const searchAnew = async () => {
    ensureOk(await api.POST("/api/types/{type}/authors/search", { params: { path: { type: type.id } } }));
    search.asked();
  };
  const calm = useCalmUpdates(data?.offers, rowOf, sameRow);
  const offers = calm.shown ?? [];
  const cards = useOfferCards(type.id, offers);
  // A pair whose card came of none is gone — an author of it merged into another, the pair gone from the store with
  // them —: it leaves the list as a row answered on does, once
  const goneRows = offers.filter((o) => cards.cards.get(rowOf(o)) === null).map(rowOf);
  const goneKey = goneRows.join(",");
  // biome-ignore lint/correctness/useExhaustiveDependencies: the rows gone alone tell it; [calm] is made anew at every drawing
  useEffect(() => {
    if (goneRows.length > 0 && !calm.locked) calm.remove(goneRows);
  }, [goneKey, calm.locked]);
  const answer = async (o: AuthorOfferRow, card: AuthorOffer, verdict: Verdict) => {
    ensureOk(await api.PUT("/api/authors/answer", { body: { first: accountOf(card.first), second: accountOf(card.second), verdict } }));
    if (verdict === "SAME") {
      // The cards of the two merged read again where they are shown: one is gone, the other has the accounts of both
      forgetCards(queryClient, type.id, [o.first, o.second]);
      onMerged?.();
      // Two authors merged: the lists of the authors, a dictionary, read anew in the background
      queryClient.invalidateQueries({ queryKey: authorsKey(type.id), refetchType: author === undefined ? "none" : "active" });
    }
    if (author === undefined || verdict === "SAME") calm.remove([rowOf(o)]);
    else {
      // The pair stays in the card with its word, shown in its place; the other lists of the authors read when shown next
      const word = verdict === "NONE" ? undefined : verdict;
      calm.change((rows) => rows.map((x) => (rowOf(x) === rowOf(o) ? { ...x, said: word, saidBy: undefined } : x)));
      queryClient.invalidateQueries({ queryKey: authorsKey(type.id), refetchType: "none" });
    }
  };
  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center gap-2">
        {data && <span className="text-sm text-muted-foreground tabular-nums">{t("Offers.total", { count: data.total })}</span>}
        {calm.locked && <Loader2Icon className="size-4 animate-spin text-muted-foreground" />}
        {author === undefined && (
          <div className="ml-auto flex flex-wrap items-center gap-2">
            {search.busy ? (
              <span className="flex items-center gap-1.5 text-sm text-muted-foreground">
                <Loader2Icon className="size-4 animate-spin" /> {t("Offers.pending")}
              </span>
            ) : (
              data?.searchedAt && (
                <span className="text-xs text-muted-foreground" title={formatDate(data.searchedAt)}>
                  {t("Offers.searchedAt", { ago: ago(data.searchedAt), works: data.works ?? 0 })}
                </span>
              )
            )}
            <AsyncButton size="sm" variant="outline" icon={<RefreshCwIcon />} disabled={search.busy} title={t("Offers.searchHint")} onClick={searchAnew}>
              {t("Offers.search")}
            </AsyncButton>
          </div>
        )}
        <span className={cn(author !== undefined && "ml-auto")}>{controls}</span>
      </div>
      {list.isLoading && <p className="text-sm text-muted-foreground">{t("Offers.loading")}</p>}
      {list.isError && <p className="text-sm text-destructive">{t("Offers.failed", { error: list.error.message })}</p>}
      {cards.failed && <p className="text-sm text-destructive">{t("Offers.cardsFailed", { error: cards.failed })}</p>}
      {data && offers.length === 0 && <p className="text-sm text-muted-foreground">{t(!data.searchedAt ? "Offers.neverSearched" : noneWord[said])}</p>}
      {offers.length > 0 && (
        <ul className={cn("flex flex-col gap-3", calm.locked && "pointer-events-none")} aria-busy={calm.locked}>
          {offers.map((o) => (
            <OfferRow
              key={rowOf(o)}
              type={type}
              rowRef={calm.rowRef(rowOf(o))}
              locked={calm.locked}
              row={o}
              card={cards.cards.get(rowOf(o))}
              onOpen={onOpen}
              answer={(card, verdict) => answer(o, card, verdict)}
              onPairAnswered={() => {
                // The card read again to show the word on the pair of works; the lists, whose tallies change, when shown next
                forgetCards(queryClient, type.id, [o.first, o.second]);
                queryClient.invalidateQueries({ queryKey: [...authorsKey(type.id), "offers"], refetchType: "none" });
              }}
            />
          ))}
        </ul>
      )}
      {data && data.total > offers.length && (
        <AsyncButton
          variant="outline"
          size="sm"
          className="self-start"
          disabled={calm.locked}
          onClick={more}
        >
          {t("Offers.more", { count: Math.min(PAGE, data.total - offers.length) })}
        </AsyncButton>
      )}
    </div>
  );
}

/**
 * Two authors side by side, the answers under them at one place of every row, then the works that tell: the row as
 * the page gave it at once, the authors, their works and the pairs of them once its [card] is read. Till then the
 * answers are disabled: an answer names the authors of the sites, which the card tells. A pair of works' chance, or
 * the word on it, opens the two compared ([WorkPairDialog]), to answer on there; [onPairAnswered] told of a word kept.
 */
function OfferRow({
  type,
  row: o,
  card,
  rowRef,
  locked,
  onOpen,
  answer,
  onPairAnswered,
}: {
  type: ContentTypeInfo;
  row: AuthorOfferRow;
  /** Its card: none while it is read, null of a pair gone — the row leaving the list. */
  card?: AuthorOffer | null;
  rowRef: (e: HTMLElement | null) => void;
  /** The rows moving: the buttons shown disabled, the reason no press is taken. */
  locked: boolean;
  onOpen: (id: number) => void;
  answer: (card: AuthorOffer, verdict: Verdict) => Promise<void>;
  onPairAnswered: () => void;
}) {
  const { t } = useTranslation("author");
  const [allPairs, setAllPairs] = useState(false);
  const [comparing, setComparing] = useState<AuthorOffer["pairs"][number] | null>(null);
  const all = card?.pairs ?? [];
  const pairs = allPairs ? all : all.slice(0, PAIRS_SHOWN);
  const off = locked || !card;
  const say = (verdict: Verdict) => (card ? answer(card, verdict) : Promise.resolve());
  return (
    <li ref={rowRef} className="flex flex-col gap-2 rounded-lg border p-3">
      {card ? (
        <div className="grid gap-x-4 gap-y-2 md:grid-cols-2">
          <AuthorHead author={card.first} onOpen={onOpen} />
          <AuthorHead author={card.second} onOpen={onOpen} />
        </div>
      ) : (
        <div className="flex items-center gap-2 text-sm text-muted-foreground">
          <Loader2Icon className="size-4 animate-spin" /> {t("OfferRow.reading", { sites: o.sites.join(", ") })}
        </div>
      )}
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5 border-y py-1.5 text-xs text-muted-foreground">
        {o.oneEntry && (
          <span className="font-semibold text-foreground" title={t("OfferRow.oneEntryHint")}>
            {t("OfferRow.oneEntry")}
          </span>
        )}
        {o.chance !== undefined && (
          <span className="font-semibold text-foreground tabular-nums" title={t("OfferRow.chanceHint")}>
            {t("OfferRow.chance", { value: percent(o.chance) })}
          </span>
        )}
        <span className="font-semibold text-foreground tabular-nums" title={t("OfferRow.matchingHint")}>
          {t("OfferRow.matching", { count: o.matching })}
        </span>
        <span className="tabular-nums" title={t("OfferRow.expectedHint")}>
          {t("OfferRow.expected", { value: o.expected.toFixed(1) })}
        </span>
        {o.manner !== undefined && (
          <span className="tabular-nums" title={t("OfferRow.mannerHint")}>
            {t("OfferRow.manner", { value: percent(o.manner) })}
          </span>
        )}
        <div className="ml-auto flex flex-wrap items-center gap-1.5">
          {o.said ? (
            <>
              <span className="font-semibold text-foreground">{t(`OfferRow.said.${o.said}`)}</span>
              {o.saidBy && (
                <span className="text-xs text-muted-foreground" title={t("OfferRow.saidByHint")}>
                  {t("OfferRow.saidBy", { model: o.saidBy })}
                </span>
              )}
              <AsyncButton size="sm" variant="ghost" icon={<Undo2Icon />} disabled={off} title={t("OfferRow.takeBackHint")} onClick={() => say("NONE")}>
                {t("OfferRow.takeBack")}
              </AsyncButton>
            </>
          ) : (
            <>
              <AsyncButton size="sm" variant="outline" icon={<CheckIcon />} disabled={off} title={t("OfferRow.sameHint")} onClick={() => say("SAME")}>
                {t("OfferRow.same")}
              </AsyncButton>
              <AsyncButton size="sm" variant="outline" icon={<SplitIcon />} disabled={off} title={t("OfferRow.differentHint")} onClick={() => say("DIFFERENT")}>
                {t("OfferRow.different")}
              </AsyncButton>
              <AsyncButton size="sm" variant="outline" icon={<PercentIcon />} disabled={off} title={t("OfferRow.partialHint")} onClick={() => say("PARTIAL")}>
                {t("OfferRow.partial")}
              </AsyncButton>
            </>
          )}
        </div>
      </div>
      {pairs.length > 0 && (
        <ul className="flex flex-col gap-1 text-sm">
          {pairs.map((p) => (
            <li key={`${p.first.source}/${p.first.item}|${p.second.source}/${p.second.item}`} className="grid items-baseline gap-x-4 md:grid-cols-[1fr_1fr_5.5rem]">
              <WorkLink work={p.first} />
              <WorkLink work={p.second} />
              <button
                type="button"
                className={cn(
                  "cursor-pointer text-right text-xs tabular-nums underline-offset-2 hover:underline",
                  p.answer ? "font-semibold text-foreground" : "text-muted-foreground",
                )}
                title={t("OfferRow.comparePairHint")}
                onClick={() => setComparing(p)}
              >
                {p.answer ? t(`OfferRow.answer.${p.answer}`) : percent(p.chance)}
              </button>
            </li>
          ))}
        </ul>
      )}
      {all.length > PAIRS_SHOWN && (
        <Button variant="ghost" size="xs" className="self-start" onClick={() => setAllPairs(!allPairs)}>
          {allPairs ? t("OfferRow.fewerPairs") : t("OfferRow.allPairs", { count: all.length })}
        </Button>
      )}
      {comparing && (
        <WorkPairDialog
          type={type}
          first={{ source: comparing.first.source, item: comparing.first.item }}
          second={{ source: comparing.second.source, item: comparing.second.item }}
          onClose={() => setComparing(null)}
          onAnswered={onPairAnswered}
        />
      )}
      {card && (
        <div className="grid gap-x-4 md:grid-cols-2">
          <Rest works={card.first.rest} />
          <Rest works={card.second.rest} />
        </div>
      )}
    </li>
  );
}

/** The works of an author in no pair, folded. */
function Rest({ works }: { works: AuthorWork[] }) {
  const { t } = useTranslation("author");
  if (works.length === 0) return <div />;
  return (
    <details className="text-sm">
      <summary className="cursor-pointer text-xs text-muted-foreground">{t("Rest.more", { count: works.length })}</summary>
      <ul className="mt-1 flex max-h-60 flex-col overflow-y-auto">
        {works.map((w) => (
          <li key={`${w.source}/${w.item}`}>
            <WorkLink work={w} />
          </li>
        ))}
      </ul>
    </details>
  );
}
