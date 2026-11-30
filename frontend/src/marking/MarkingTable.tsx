import { useState } from "react";
import { keepPreviousData, useQuery, useQueryClient } from "@tanstack/react-query";
import { CheckIcon, HelpCircleIcon, Loader2Icon, Undo2Icon, XIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, unwrap, type MarkedWork, type MarkingOrder, type MarkVerdict } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { RefreshSelect } from "@/components/RefreshSelect";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { percent } from "@/i18n/format";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { itemHref } from "@/item/itemHash";
import { SiteLinks } from "@/item/pieces";
import { ITEMS, itemKey } from "@/item/lists";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { pressKeys } from "@/lib/pressKeys";
import { usePref } from "@/lib/usePref";
import { useRefresh } from "@/lib/useRefresh";
import { cn } from "@/lib/utils";

/** How many works a page shows, and how many more each "more" adds. */
const PAGE = 50;

/**
 * How often the table is read again till the user chooses ([RefreshSelect]): never — every reading
 * ranks every work of the universes anew, seconds of a large one.
 */
const EVERY_MS = 0;

export const markingKey = (facet: string, value: string) => ["marking", facet, value];

/** The orders of the works without an answer and of the answered ones: the model believing an answer least only of the answered. */
const ORDERS: Record<"open" | "answered", MarkingOrder[]> = {
  open: ["LIKELY", "DISPUTED"],
  answered: ["LIKELY", "DISPUTED", "CONTRADICTORY"],
};

/** A row of the table: a work. */
const rowOf = (w: MarkedWork) => `${w.source}/${w.item}`;

/** A row read again the same: its chance to the shown digits, its answer. */
const sameRow = (a: MarkedWork, b: MarkedWork) => Math.round((a.chance ?? -1) * 100) === Math.round((b.chance ?? -1) * 100) && a.answer === b.answer;

const VERDICTS: { verdict: MarkVerdict; icon: React.ReactNode; word: "yes" | "unknown" | "no" }[] = [
  { verdict: "YES", icon: <CheckIcon />, word: "yes" },
  { verdict: "UNKNOWN", icon: <HelpCircleIcon />, word: "unknown" },
  { verdict: "NO", icon: <XIcon />, word: "no" },
];

/**
 * THE CONFIRMING OF THE APPLICATION'S MARKING of one value of a facet of the layer — a pairing, a
 * character, a tag: the works that may have it in the order chosen — the likeliest, the disputed
 * (whose answer teaches the model most), of the answered the ones the model believes least — the
 * choice kept in the browser for each tab apart, each with its title (opening
 * the work), its description folded, the site's line of its pairings and characters and the site's
 * tags, and three answers: the work has it (and, of a pairing, its two characters as main ones), it
 * does not say it outright (asked so no more, nothing learnt), it has it not. A row answered on
 * leaves; the answered ones apart, their answer changed or taken back there. Read again as often as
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
  const { t } = useTranslation("marking");
  const [answered, setAnswered] = useState(false);
  const tab = answered ? "answered" : "open";
  const [kept, setOrder] = usePref<MarkingOrder>(`marking.order.${tab}`, "LIKELY");
  const order = ORDERS[tab].includes(kept) ? kept : "LIKELY";
  const [limit, setLimit] = useState(PAGE);
  const [every, setEvery] = useRefresh("marking.refresh", EVERY_MS);
  const queryClient = useQueryClient();
  const listOf = (count: number) => ({
    queryKey: [...markingKey(facet, value), answered, order, count],
    queryFn: async () => unwrap(await api.GET("/api/marking/works", { params: { query: { facet, value, answered, order, offset: 0, limit: count } } })),
  });
  // The rows shown stay while more of them are read
  const list = useQuery({ ...listOf(limit), placeholderData: keepPreviousData, refetchInterval: every || false });
  const data = list.data;
  const calm = useCalmUpdates(data?.works, rowOf, sameRow);
  const shown = calm.shown ?? [];
  /** What else shows the works' values: their dialogs and their cards read when shown next, what the screen counts told. */
  const changed = (w: MarkedWork) => {
    queryClient.invalidateQueries({ queryKey: itemKey(w), refetchType: "none" });
    queryClient.invalidateQueries({ queryKey: [ITEMS], refetchType: "none" });
    onAnswered?.();
  };
  /** The user's word on a work: once kept, the row leaves — of the answered ones, it shows the new word. */
  const answer = async (w: MarkedWork, verdict: MarkVerdict) => {
    ensureOk(await api.PUT("/api/marking/answer", { body: { source: w.source, item: w.item, facet, value, verdict } }));
    // Of the answered ones the row stays, its new word shown in its place
    if (answered) calm.change((rows) => rows.map((x) => (rowOf(x) === rowOf(w) ? { ...x, answer: verdict } : x)));
    else calm.remove([rowOf(w)]);
    changed(w);
  };
  /** The user's word taken back: once kept, the row leaves the answered ones. */
  const unanswer = async (w: MarkedWork) => {
    ensureOk(await api.DELETE("/api/marking/answer", { params: { query: { source: w.source, item: w.item, facet, value } } }));
    calm.remove([rowOf(w)]);
    changed(w);
  };
  return (
    <div className={cn("flex min-h-0 flex-col gap-3", className)}>
      <div className="flex flex-wrap items-center gap-2">
        <Tabs
          value={tab}
          onValueChange={(v) => {
            setAnswered(v === "answered");
            setLimit(PAGE);
          }}
        >
          <TabsList>
            <TabsTrigger value="open">{t("MarkingTable.open")}</TabsTrigger>
            <TabsTrigger value="answered">{t("MarkingTable.answered")}</TabsTrigger>
          </TabsList>
        </Tabs>
        {data && <span className="text-sm text-muted-foreground tabular-nums">{t("MarkingTable.total", { count: data.total })}</span>}
        {calm.locked && <Loader2Icon className="size-4 animate-spin text-muted-foreground" />}
        <label className="flex items-center gap-1.5 text-xs text-muted-foreground" title={t(`MarkingTable.orderHint.${tab}`)}>
          {t("MarkingTable.order")}
          <select
            value={order}
            onChange={(e) => {
              setOrder(e.target.value as MarkingOrder);
              setLimit(PAGE);
            }}
            className="h-8 rounded-md border border-input bg-transparent px-1.5 text-sm text-foreground outline-none focus-visible:border-ring dark:bg-input/30"
          >
            {ORDERS[tab].map((o) => (
              <option key={o} value={o}>
                {t(`MarkingTable.orderBy.${o}`)}
              </option>
            ))}
          </select>
        </label>
        <RefreshSelect every={every} onChange={setEvery} className="ml-auto" />
      </div>
      {list.isLoading && <p className="text-sm text-muted-foreground">{t("MarkingTable.loading")}</p>}
      {list.isError && <p className="text-sm text-destructive">{t("MarkingTable.failed", { error: list.error.message })}</p>}
      {data && shown.length === 0 && <p className="text-sm text-muted-foreground">{t(answered ? "MarkingTable.noneAnswered" : "MarkingTable.none")}</p>}
      {shown.length > 0 && (
        <ul className={cn("flex flex-col gap-2", calm.locked && "pointer-events-none")} aria-busy={calm.locked}>
          {shown.map((w) => (
            <WorkRow
              key={rowOf(w)}
              rowRef={calm.rowRef(rowOf(w))}
              locked={calm.locked}
              work={w}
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
          onClick={async () => {
            // Read by its own press: busy while it is, the list shown once it is there
            await queryClient.fetchQuery(listOf(limit + PAGE));
            setLimit(limit + PAGE);
          }}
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
 * answered on, with the taking back beside.
 */
function WorkRow({
  work: w,
  rowRef,
  locked,
  answer,
  unanswer,
}: {
  work: MarkedWork;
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
        <a href={itemHref({ source: w.source, item: w.item })} className="font-semibold underline-offset-2 hover:underline">
          {w.title}
        </a>
        <SiteLinks sites={[w, ...w.linked]} />
        {w.chance != null && <span className="text-xs text-muted-foreground tabular-nums">{percent(w.chance)}</span>}
        <div className="ml-auto flex flex-wrap gap-1.5">
          {VERDICTS.map(({ verdict, icon, word }) => (
            <AsyncButton
              key={verdict}
              size="sm"
              variant={w.answer === verdict ? "default" : "outline"}
              icon={icon}
              disabled={locked || w.answer === verdict}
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
      {w.lines.map((l) => (
        <div key={`${l.source}/${l.item}`} className="text-sm">
          <span className="text-muted-foreground" title={sourceTitle(l.source)}>
            {sourceShort(l.source)}:{" "}
          </span>
          {l.line}
        </div>
      ))}
      {w.description && (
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
          {w.description}
        </div>
      )}
      {w.tags.length > 0 && (
        <div className="text-xs">
          <span className="text-muted-foreground">{t("MarkingTable.tags")}: </span>
          {w.tags.join(", ")}
        </div>
      )}
    </li>
  );
}
