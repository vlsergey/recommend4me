import { type ReactNode, useEffect, useState } from "react";
import { keepPreviousData, type UseQueryResult, useQueries, useQueryClient } from "@tanstack/react-query";
import { CheckIcon, HelpCircleIcon, Loader2Icon, Undo2Icon, XIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, unwrap, type MarkedWork, type MarkedWorks, type MarkingOrder, type MarkingRow, type MarkVerdict } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Refreshable } from "@/components/Refreshable";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { percent } from "@/i18n/format";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { itemHref } from "@/item/itemHash";
import { SiteLinks } from "@/item/pieces";
import { ITEMS, itemKey } from "@/item/lists";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { pressKeys } from "@/lib/pressKeys";
import { usePref } from "@/lib/usePref";
import { cn } from "@/lib/utils";

/** How many works a page shows, and how many more each "more" adds. */
const PAGE = 50;


export const markingKey = (facet: string, value: string) => ["marking", facet, value];

/** The orders of the works, as the list of the works is sorted: what the index of the list holds of each. */
const ORDERS: MarkingOrder[] = ["SCORE", "INTEREST", "GRADE", "UPDATED", "ADDED"];

/** The words of an order: the list's own ([SortMenu]). */
const ORDER_WORDS = {
  SCORE: "score",
  INTEREST: "interest",
  GRADE: "grade",
  UPDATED: "updated",
  ADDED: "added",
} as const satisfies Record<MarkingOrder, string>;

/** A row of the table: a work. */
const rowOf = (w: { source: string; item: number }) => `${w.source}/${w.item}`;

/** A row read again the same: its answer. */
const sameRow = (a: MarkingRow, b: MarkingRow) => a.answer === b.answer;

/** The key of the card of the work [row] by the value in the cache of the queries, under the value's tables. */
const cardKey = (facet: string, value: string, row: string) => [...markingKey(facet, value), "card", row];

/** Of every value, the works whose cards are asked for and not read yet: read together, a page of them a request. */
const waiting = new Map<string, { row: MarkingRow; done: (card: MarkedWork | null) => void; failed: (e: unknown) => void }[]>();

/** The card of the work [row] by the value — null of a work there is not —, read with the others asked for at the same moment. */
function readCard(facet: string, value: string, row: MarkingRow): Promise<MarkedWork | null> {
  return new Promise((done, failed) => {
    const of = JSON.stringify([facet, value]);
    const queue = waiting.get(of) ?? [];
    if (queue.length === 0) {
      waiting.set(of, queue);
      // Every card asked for by this drawing of the rows, read together after it
      setTimeout(() => {
        waiting.delete(of);
        for (let from = 0; from < queue.length; from += PAGE) {
          const chunk = queue.slice(from, from + PAGE);
          const items = chunk.map(({ row: r }) => ({ source: r.source, item: r.item }));
          api
            .POST("/api/marking/works/cards", { body: { facet, value, items } })
            .then((answer) => {
              const read = new Map(unwrap(answer).map((c) => [rowOf(c), c]));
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
 * THE CARDS OF THE WORKS SHOWN, read by the interface itself after their rows came of the index of the list (owner,
 * 2026-12-01: "give the information of the index, as on the other pages, and the UI loads the rest"): of every row
 * shown its card — the title, the description, the lines, the tags, the model's chance — in the cache of the queries
 * by its own key, those not read yet asked for together, a page of them a request. A card is kept: another tab,
 * another order, a row answered on leave the others as they are. A work asked of no card given is gone (null).
 */
function useMarkingCards(facet: string, value: string, rows: MarkingRow[]) {
  const results = useQueries({
    queries: rows.map((r) => ({
      queryKey: cardKey(facet, value, rowOf(r)),
      queryFn: () => readCard(facet, value, r),
      staleTime: Number.POSITIVE_INFINITY,
    })),
  });
  const cards = new Map<string, MarkedWork | null | undefined>(rows.map((r, k) => [rowOf(r), results[k]?.data]));
  const failed = results.find((q) => q.error)?.error?.message;
  return { cards, failed };
}

const VERDICTS: { verdict: MarkVerdict; icon: React.ReactNode; word: "yes" | "unknown" | "no" }[] = [
  { verdict: "YES", icon: <CheckIcon />, word: "yes" },
  { verdict: "UNKNOWN", icon: <HelpCircleIcon />, word: "unknown" },
  { verdict: "NO", icon: <XIcon />, word: "no" },
];

/**
 * THE CONFIRMING OF THE APPLICATION'S MARKING of one value of a facet of the layer — a pairing, a
 * character, a tag: the works the index of the list holds it of, in an order of the list's — the
 * choice kept in the browser for each tab apart —, a page of them its rows as the index holds them,
 * their cards read after ([useMarkingCards]): each with its title (opening the work), the model's
 * chance, its description folded, the site's line of its pairings and characters and the site's
 * tags, and three answers, disabled till its card is read: the work has it (and, of a pairing, its
 * two characters as main ones), it does not say it outright (asked so no more, nothing learnt), it
 * has it not. A row answered on leaves; the answered ones apart, their answer changed or taken back
 * there. A row whose card comes of none leaves as one answered on does. Read again as often as
 * chosen and shown calmly ([useCalmUpdates]).
 */
export function MarkingTable({
  facet,
  value,
  onAnswered,
  className,
}: {
  facet: string;
  value: string;
  /** An answer kept: what the screen shows of the value's answers read anew (the counts of a pairing). */
  onAnswered?: () => void;
  className?: string;
}) {
  const [answered, setAnswered] = useState(false);
  const tab = answered ? "answered" : "open";
  const [kept, setOrder] = usePref<MarkingOrder>(`marking.order.${tab}`, "SCORE");
  const order = ORDERS.includes(kept) ? kept : "SCORE";
  const [limit, setLimit] = useState(PAGE);
  const queryClient = useQueryClient();
  const listOf = (count: number) => ({
    queryKey: [...markingKey(facet, value), answered, order, count],
    queryFn: async () => unwrap(await api.GET("/api/marking/works", { params: { query: { facet, value, answered, order, offset: 0, limit: count } } })),
  });
  // The rows shown stay while more of them are read
  return (
    <Refreshable id="marking" read={{ ...listOf(limit), placeholderData: keepPreviousData }}>
      {(list, controls) => (
        <MarkingList
          facet={facet}
          value={value}
          onAnswered={onAnswered}
          className={className}
          list={list}
          controls={controls}
          answered={answered}
          onTabChange={(a) => {
            setAnswered(a);
            setLimit(PAGE);
          }}
          order={order}
          onOrder={(o) => {
            setOrder(o);
            setLimit(PAGE);
          }}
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

/**
 * The table as read: its tabs, its count, its order and the controls of reading it again in its bar, its rows, a page
 * more on asking.
 */
function MarkingList({
  facet,
  value,
  onAnswered,
  className,
  list,
  controls,
  answered,
  onTabChange,
  order,
  onOrder,
  more,
}: {
  facet: string;
  value: string;
  onAnswered?: () => void;
  className?: string;
  list: UseQueryResult<MarkedWorks>;
  controls: ReactNode;
  answered: boolean;
  onTabChange: (answered: boolean) => void;
  order: MarkingOrder;
  onOrder: (order: MarkingOrder) => void;
  more: () => Promise<void>;
}) {
  const { t } = useTranslation("marking");
  const { t: common } = useTranslation();
  const tab = answered ? "answered" : "open";
  const queryClient = useQueryClient();
  const data = list.data;
  const calm = useCalmUpdates(data?.works, rowOf, sameRow);
  const shown = calm.shown ?? [];
  const { cards, failed } = useMarkingCards(facet, value, shown);
  // A row whose card came of none — its work gone from its site or merged away — leaves as one answered on does
  const gone = shown.filter((r) => cards.get(rowOf(r)) === null).map(rowOf);
  const goneKey = gone.join(",");
  const remove = calm.remove;
  useEffect(() => {
    if (goneKey) remove(goneKey.split(","));
  }, [goneKey, remove]);
  /** What else shows the works' values: their dialogs and their cards read when shown next, what the screen counts told. */
  const changed = (w: MarkingRow) => {
    queryClient.invalidateQueries({ queryKey: itemKey(w), refetchType: "none" });
    queryClient.invalidateQueries({ queryKey: [ITEMS], refetchType: "none" });
    onAnswered?.();
  };
  /** The user's word on a work: once kept, the row leaves — of the answered ones, it shows the new word. */
  const answer = async (w: MarkingRow, verdict: MarkVerdict) => {
    ensureOk(await api.PUT("/api/marking/answer", { body: { source: w.source, item: w.item, facet, value, verdict } }));
    // Of the answered ones the row stays, its new word shown in its place
    if (answered) calm.change((rows) => rows.map((x) => (rowOf(x) === rowOf(w) ? { ...x, answer: verdict } : x)));
    else calm.remove([rowOf(w)]);
    changed(w);
  };
  /** The user's word taken back: once kept, the row leaves the answered ones. */
  const unanswer = async (w: MarkingRow) => {
    ensureOk(await api.DELETE("/api/marking/answer", { params: { query: { source: w.source, item: w.item, facet, value } } }));
    calm.remove([rowOf(w)]);
    changed(w);
  };
  return (
    <div className={cn("flex min-h-0 flex-col gap-3", className)}>
      <div className="flex flex-wrap items-center gap-2">
        <Tabs
          value={tab}
          onValueChange={(v) => onTabChange(v === "answered")}
        >
          <TabsList>
            <TabsTrigger value="open">{t("MarkingTable.open")}</TabsTrigger>
            <TabsTrigger value="answered">{t("MarkingTable.answered")}</TabsTrigger>
          </TabsList>
        </Tabs>
        {data && <span className="text-sm text-muted-foreground tabular-nums">{t("MarkingTable.total", { count: data.total })}</span>}
        {calm.locked && <Loader2Icon className="size-4 animate-spin text-muted-foreground" />}
        <label className="flex items-center gap-1.5 text-xs text-muted-foreground" title={t("MarkingTable.orderHint")}>
          {t("MarkingTable.order")}
          <select
            value={order}
            onChange={(e) => onOrder(e.target.value as MarkingOrder)}
            className="h-8 rounded-md border border-input bg-transparent px-1.5 text-sm text-foreground outline-none focus-visible:border-ring dark:bg-input/30"
          >
            {ORDERS.map((o) => (
              <option key={o} value={o} title={common(`SortMenu.${ORDER_WORDS[o]}.title`)}>
                {common(`SortMenu.${ORDER_WORDS[o]}`)}
              </option>
            ))}
          </select>
        </label>
        <span className="ml-auto">{controls}</span>
      </div>
      {list.isLoading && <p className="text-sm text-muted-foreground">{t("MarkingTable.loading")}</p>}
      {list.isError && <p className="text-sm text-destructive">{t("MarkingTable.failed", { error: list.error.message })}</p>}
      {failed && <p className="text-sm text-destructive">{t("MarkingTable.failed", { error: failed })}</p>}
      {data && shown.length === 0 && <p className="text-sm text-muted-foreground">{t(answered ? "MarkingTable.noneAnswered" : "MarkingTable.none")}</p>}
      {shown.length > 0 && (
        <ul className={cn("flex flex-col gap-2", calm.locked && "pointer-events-none")} aria-busy={calm.locked}>
          {shown.map((w) => (
            <WorkRow
              key={rowOf(w)}
              rowRef={calm.rowRef(rowOf(w))}
              locked={calm.locked}
              row={w}
              card={cards.get(rowOf(w)) ?? undefined}
              answer={(verdict) => answer(w, verdict)}
              unanswer={() => unanswer(w)}
            />
          ))}
        </ul>
      )}
      {data && data.total > shown.length && (
        <AsyncButton
          variant="outline"
          size="sm"
          className="self-start"
          disabled={calm.locked}
          onClick={more}
        >
          {t("MarkingTable.more", { count: Math.min(PAGE, data.total - shown.length) })}
        </AsyncButton>
      )}
    </div>
  );
}

/**
 * A work of the table: its title opening the work, its sites each a link to its page there in a new
 * tab, the model's chance, the line of its pairings and characters of each of its sites that writes
 * one, by the site's short name, its description folded to
 * three lines till pressed, the site's tags, and the answers — the one given marked, of a work
 * answered on, with the taking back beside. Till its card is read, the row says it is being read,
 * its answers disabled.
 */
function WorkRow({
  row: w,
  card,
  rowRef,
  locked,
  answer,
  unanswer,
}: {
  row: MarkingRow;
  /** The work's card; none while it is read. */
  card?: MarkedWork;
  rowRef: (e: HTMLElement | null) => void;
  /** The table's rows moving: its buttons shown disabled, the reason no press is taken. */
  locked: boolean;
  answer: (verdict: MarkVerdict) => Promise<void>;
  unanswer: () => Promise<void>;
}) {
  const { t } = useTranslation("marking");
  const [whole, setWhole] = useState(false);
  return (
    <li ref={rowRef} className="flex flex-col gap-1.5 rounded-lg border p-3">
      <div className="flex flex-wrap items-center gap-2">
        {card ? (
          <>
            <a href={itemHref({ source: w.source, item: w.item })} className="font-semibold underline-offset-2 hover:underline">
              {card.title}
            </a>
            <SiteLinks sites={[card, ...card.linked]} />
            {card.chance != null && <span className="text-xs text-muted-foreground tabular-nums">{percent(card.chance)}</span>}
          </>
        ) : (
          <span className="flex items-center gap-1.5 text-sm text-muted-foreground">
            <Loader2Icon className="size-4 animate-spin" />
            {t("MarkingTable.cardLoading")}
          </span>
        )}
        <div className="ml-auto flex flex-wrap gap-1.5">
          {VERDICTS.map(({ verdict, icon, word }) => (
            <AsyncButton
              key={verdict}
              size="sm"
              variant={w.answer === verdict ? "default" : "outline"}
              icon={icon}
              disabled={locked || !card || w.answer === verdict}
              title={t(`MarkingTable.${word}Hint`)}
              onClick={() => answer(verdict)}
            >
              {t(`MarkingTable.${word}`)}
            </AsyncButton>
          ))}
          {w.answer && (
            <AsyncButton size="sm" variant="ghost" icon={<Undo2Icon />} disabled={locked} title={t("MarkingTable.unanswerHint")} onClick={unanswer}>
              {t("MarkingTable.unanswer")}
            </AsyncButton>
          )}
        </div>
      </div>
      {card?.lines.map((l) => (
        <div key={`${l.source}/${l.item}`} className="text-sm">
          <span className="text-muted-foreground" title={sourceTitle(l.source)}>
            {sourceShort(l.source)}:{" "}
          </span>
          {l.line}
        </div>
      ))}
      {card?.description && (
        // Text to select and copy: unfolded or folded by a press that selects nothing
        // biome-ignore lint/a11y/useSemanticElements: text to select and copy, which a button's text cannot be
        <div
          role="button"
          tabIndex={0}
          className={cn("cursor-pointer text-sm whitespace-pre-line select-text text-muted-foreground", !whole && "line-clamp-3")}
          title={t(whole ? "MarkingTable.fold" : "MarkingTable.unfold")}
          onClick={() => {
            if (!window.getSelection()?.toString()) setWhole(!whole);
          }}
          onKeyDown={pressKeys(() => setWhole(!whole))}
        >
          {card.description}
        </div>
      )}
      {card && card.tags.length > 0 && (
        <div className="text-xs">
          <span className="text-muted-foreground">{t("MarkingTable.tags")}: </span>
          {card.tags.join(", ")}
        </div>
      )}
    </li>
  );
}
