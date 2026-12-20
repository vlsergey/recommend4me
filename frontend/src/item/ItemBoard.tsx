import { memo, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { keepPreviousData, useInfiniteQuery, useQuery, useQueryClient, type InfiniteData } from "@tanstack/react-query";
import { InboxIcon, Loader2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, refKey, unwrap, type ContentTypeInfo, type Grade, type ItemPage, type ItemSummary, type ItemView, type PageRefinement, type SearchFit } from "@/api/client";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { useSearchPlaces } from "@/search/useSearchPlaces";
import { useShownLate } from "@/lib/useShownLate";
import { cn } from "@/lib/utils";
import { facetQuery, isFiltered, type FacetSelection } from "@/facet/FacetFilters";
import { scraping } from "@/job/JobControl";
import { useModelScale } from "@/model/useModel";
import { rangeParams, type NumberRanges } from "@/number/NumberFilters";
import { ItemCard } from "./ItemCard";
import { workDialogOpen } from "./dialogStack";
import { ItemDialog } from "./ItemDialog";
import { ItemRow } from "./ItemRow";
import { countKey, pageKey } from "./lists";
import { readVersions } from "./pageVersions";
import { KEY_GRADES } from "./pieces";
import { asShown, type CardsChange, useCardFill } from "./useCardFill";
import { useMarkInterest } from "./useMarkInterest";
import { useRateItem } from "./useRateItem";
import type { SortChoice } from "./sort";

const PAGE_SIZE = 48;

export type Layout = "grid" | "list";

/**
 * What the board tells of its list: how many works it holds, whether what is shown is still the list of
 * the conditions before — a new search, filter, source, range, order or view asked for, its list not come
 * ([pending], marked only after a moment) — and whether the search is at work: among what changed, or its
 * page shown in a version the search still refines ([searching]).
 */
export type ListState = { total?: number; pending: boolean; searching: boolean };

type Props = {
  type: ContentTypeInfo;
  view: ItemView;
  sort: SortChoice;
  search: string;
  facets: FacetSelection;
  /** The sources shown; all when empty. */
  sources: string[];
  /** The ranges of numbers the list is limited to. */
  ranges: NumberRanges;
  layout: Layout;
  onState: (state: ListState) => void;
  /** The window of the browser extension opened: where the works of the sites the application loads nothing of come from. */
  onExtension: () => void;
};

/**
 * THE LIST OF THE WORKS, a page at a time. A change of what it lists keeps the list before till the new
 * one comes, MARKED AS THE OLD ONE while it waits — the usual way of a list read anew (React's stale
 * content, TanStack's placeholder data): dimmed, still to open and grade, a thin bar running over it,
 * busy to a screen reader; nothing marked for a list back in a moment ([useShownLate]). Drawn anew only when
 * what it is given changes: the screen around it is drawn every time the loads are read, every second while
 * they run, and a tablet drew the whole list each time.
 *
 * THE FIRST PAGE OF A SEARCH COMES IN VERSIONS as the search makes them ([readVersions]): the works found by
 * words and by meaning in a few seconds, then reordered as the reranker reads them, then with the places of
 * the line in their texts. Each is shown as it comes, the line over the list telling what the search still
 * does; the cards move to their new places calmly ([useCalmUpdates], docs/ui.md 1, 11), as every list read
 * anew here does.
 *
 * A PAGE'S CARDS COME AS THE INDEX OF THE LIST HOLDS THEM, and the board reads itself what their sites say and their
 * facets ([useCardFill]), of the cards it does not show already: a card on the screen is taken as it is shown
 * ([asShown]), with what the page tells anew of it.
 */
export const ItemBoard = memo(function ItemBoard({ type, view, sort, search, facets, sources, ranges, layout, onState, onExtension }: Props) {
  const { t } = useTranslation("item");
  // The work selected — by a hover, the arrows, the dialog —, kept out of the board's state: a hover draws nothing, the
  // card marked on the page itself ([mark], `data-selected`), hundreds of cards not drawn again for it (#80)
  const selected = useRef(0);
  const marked = useRef<HTMLElement | null>(null);
  const [opened, setOpened] = useState<number | null>(null);
  const cards = useRef(new Map<string, HTMLElement>());
  const grid = useRef<HTMLDivElement>(null);
  const sentinel = useRef<HTMLDivElement>(null);
  const rate = useRateItem();
  const interest = useMarkInterest();
  // Read once for every card, the same object while the model is the same (#80)
  const scale = useModelScale(type.id);
  const queryClient = useQueryClient();

  // Every facet's choice as kept — the shorter list at the choice: two fandoms checked are sent as two
  const facetChoices = useMemo(() => facetQuery(facets), [facets]);
  const filters = useMemo(() => ({
    view,
    offset: 0,
    limit: PAGE_SIZE,
    facets: facetChoices.length ? facetChoices : undefined,
    sources: sources.length ? sources : undefined,
    ranges: Object.keys(ranges).length ? rangeParams(ranges) : undefined,
  }), [view, facetChoices, sources, ranges]);
  const queryKey = useMemo(() => pageKey(type.id, filters, sort, search), [type.id, filters, sort, search]);
  const listKey = useMemo(() => JSON.stringify(queryKey), [queryKey]);
  // THE EARLY VERSION OF A PAGE NOT SHOWN YET, of the list of [key]: shown over the pages kept till the page itself
  // comes — kept here, never in the cache of the list, which a page given up mid-way (a list read again cancels the
  // page it was reading, not taking it back) would leave holding a version still at work, its line turning for ever
  const [early, setEarly] = useState<{ key: string; at: number; version: ItemPage } | null>(null);
  // The cards the screen shows now, by their key: a page read takes them as they are, nothing of them read again
  const onScreen = useRef(new Map<string, ItemSummary>());
  const changeEarly = useCallback(
    (change: CardsChange) => setEarly((e) => e && { ...e, version: { ...e.version, items: change(e.version.items) } }),
    [],
  );
  const fill = useCardFill(type.id, onScreen, changeEarly);
  const list = useInfiniteQuery({
    queryKey,
    initialPageParam: 0,
    // A line searched for is stemmed as the language of the interface: read again in another (#84)
    meta: { worded: search !== "" },
    // A list given up — another search, filter or order asked for — is cancelled, its request aborted: a
    // search is seconds of the reranker, and those left to run piled up behind the one waited for
    queryFn: async ({ pageParam, signal, queryKey }): Promise<ItemPage> => {
      const body = {
        ...filters,
        sort: sort.sort,
        sortNumber: sort.sort === "NUMBER" ? sort.number : undefined,
        search: search || undefined,
        offset: pageParam,
      };
      // Of a search, the page in versions as it is found: a page not shown yet shows its every version as it comes, a
      // page read again keeps what it shows till its last. Every version's cards as the screen shows them, the rest
      // filled by the board
      const fresh = !queryClient.getQueryData<InfiniteData<ItemPage, number>>(queryKey)?.pageParams.includes(pageParam);
      const key = JSON.stringify(queryKey);
      const shown = (page: ItemPage): ItemPage => {
        const items = page.items.map((card) => asShown(card, onScreen.current.get(refKey(card))));
        fill(items);
        return { ...page, items };
      };
      let came = false;
      try {
        const last = await readVersions(type.id, body, signal, (version) => {
          if (version.refining && fresh) setEarly({ key, at: pageParam, version: shown(version) });
        });
        if (!last || last.refining) throw new Error(t("ItemBoard.pageBroken"));
        came = true;
        return shown(last);
      } finally {
        // Failed or given up, the early version goes at once; come, it goes as the page is in the list
        if (!came) setEarly((e) => (e && e.key === key && e.at === pageParam ? null : e));
      }
    },
    // A new filter or order keeps the list it changes until the new one comes: a checkbox ticked
    // after another blanked the whole board each time
    placeholderData: keepPreviousData,
    // The cursor counts matching site items. A page may add fewer cards, even none.
    getNextPageParam: (last) => last.nextOffset,
  });

  // The early version of a page of this list not in it yet: the list's own pages are of this list unless they are
  // the placeholder of the list before
  const ownPages = list.isPlaceholderData ? undefined : list.data;
  const shownEarly = early && early.key === listKey && !ownPages?.pageParams.includes(early.at) ? early : null;
  useEffect(() => {
    if (early && !shownEarly) setEarly(null);
  }, [early, shownEarly]);
  const pages = useMemo(
    () => (shownEarly ? [...(ownPages?.pages ?? []), shownEarly.version] : (list.data?.pages ?? [])),
    [shownEarly, ownPages, list.data],
  );
  const items: ItemSummary[] = useMemo(() => {
    // A work can span pages. An item may also move between pages or works during a refresh.
    const works = new Set<string>();
    const refs = new Set<string>();
    return pages.flatMap((p) => p.items).filter((card) => {
      const key = refKey(card);
      if (works.has(card.work) || refs.has(key)) return false;
      works.add(card.work);
      refs.add(key);
      return true;
    });
  }, [pages]);
  // The list shown is of the conditions before while the new one is asked for
  const waiting = list.isPlaceholderData && !shownEarly;
  // Let the first page arrive first. A text search already has its count. Scrolling and sorting share the same count.
  const first = waiting ? undefined : pages[0];
  const needsCount = first !== undefined && first.total == null;
  const count = useQuery({
    queryKey: countKey(type.id, filters),
    enabled: needsCount,
    staleTime: 30_000,
    queryFn: async ({ signal }) => unwrap(await api.POST("/api/types/{type}/items/count", { params: { path: { type: type.id } }, body: filters, signal })),
  });
  const total = needsCount ? count.data : first?.total;
  const stale = useShownLate(waiting);
  // The step of the search still at work after the early version shown: none once the page itself is in the list
  const refining = shownEarly?.version.refining;
  // The search the list shown was found by: the search is among what changed while it is another
  const shownSearch = useRef(search);
  useEffect(() => {
    if (!waiting) shownSearch.current = search;
    onState({ total, pending: stale, searching: (stale && shownSearch.current !== search) || refining !== undefined });
  }, [total, waiting, stale, search, refining, onState]);
  // Every list read shown calmly: the cards moved to their new places, the list locked while they move
  const calm = useCalmUpdates(items, refKey, (a, b) => a === b);
  const rows = calm.shown ?? items;
  onScreen.current = new Map(rows.map((card) => [refKey(card), card]));
  // Every card shown still lacking what its sites say or its facets asked for — not only as its page is read: a page
  // read again as the board opened put its cards back as they came, over what was filled in meanwhile, and the first
  // page stayed without its covers, links and the user's grade. Those at work are not asked again
  useEffect(() => fill(rows), [rows, fill]);
  // Where the line is said in the works shown by meaning, asked once they are shown
  const placeOf = useSearchPlaces(type.id, search, rows);

  const { isFetchingNextPage, fetchNextPage } = list;
  // Recheck the sentinel on every cursor advance, even if every work was already visible.
  const nextOffset = ownPages?.pages.at(-1)?.nextOffset;
  const more = useCallback(() => {
    if (nextOffset != null && !isFetchingNextPage) fetchNextPage();
  }, [nextOffset, isFetchingNextPage, fetchNextPage]);

  // What the handlers handed to the cards read as they are called: the cards are given the same handlers every drawing
  const rowsNow = useRef(rows);
  rowsNow.current = rows;
  const moreNow = useRef(more);
  moreNow.current = more;
  const calmNow = useRef(calm);
  calmNow.current = calm;

  /** The selected work's card marked as such on the page, the one marked before no more. */
  const mark = useCallback(() => {
    const summary = rowsNow.current[selected.current];
    const card = (summary && cards.current.get(refKey(summary))) ?? null;
    if (card === marked.current) return;
    marked.current?.removeAttribute("data-selected");
    card?.setAttribute("data-selected", "true");
    marked.current = card;
  }, []);
  /** The work at [index] selected; the dialog walks the list too: a page ahead of it kept. */
  const select = useCallback(
    (index: number) => {
      selected.current = index;
      mark();
      if (index >= rowsNow.current.length - 6) moreNow.current();
    },
    [mark],
  );
  // Of every list drawn, the selection within it and its card marked: the cards drawn anew are not marked yet
  useLayoutEffect(() => {
    if (selected.current >= rows.length && rows.length > 0) selected.current = rows.length - 1;
    mark();
  });
  const open = useCallback(
    (index: number) => {
      select(index);
      setOpened(index);
    },
    [select],
  );

  // Every card's element, by one function of its key for as long as it is shown: a card is given the same one every
  // drawing, as every other prop
  const refs = useRef(new Map<string, (element: HTMLElement | null) => void>());
  const refOf = (key: string) => {
    let ref = refs.current.get(key);
    if (!ref) {
      ref = (element: HTMLElement | null) => {
        if (element) cards.current.set(key, element);
        else {
          cards.current.delete(key);
          refs.current.delete(key);
        }
        calmNow.current.rowRef(key)(element);
      };
      refs.current.set(key, ref);
    }
    return ref;
  };

  // Endless scrolling: the next page is asked for when the end of the list comes into view
  useEffect(() => {
    const el = sentinel.current;
    if (!el) return;
    const observer = new IntersectionObserver((entries) => entries[0].isIntersecting && more(), { rootMargin: "800px" });
    observer.observe(el);
    return () => observer.disconnect();
  }, [more]);

  // The dialog walks the list too: keep a page ahead of it
  useEffect(() => {
    const at = opened ?? selected.current;
    if (at >= rows.length - 6) more();
  }, [opened, rows.length, more]);

  // Another list asked for: the selection back to its first work, no work opened
  // biome-ignore lint/correctness/useExhaustiveDependencies: a reset run on a change of the list's conditions alone, which it does not read
  useEffect(() => {
    selected.current = 0;
    mark();
    setOpened(null);
  }, [view, sort, search, facets, sources, ranges]);

  // The handlers of the cards, the same every drawing (#80): the mutations' functions are
  const rateAsync = rate.mutateAsync;
  // A card of the list offers to undo by a toast, the screen of a work by a press again (owner, 2026-12-05)
  const onRate = useCallback((summary: ItemSummary, grade: Grade | null) => rateAsync({ summary, grade, undo: true }).catch(() => undefined), [rateAsync]);
  const onRateOnScreen = useCallback(
    (summary: ItemSummary, grade: Grade | null) => rateAsync({ summary, grade, undo: false }).catch(() => undefined),
    [rateAsync],
  );
  const markAsync = interest.mutateAsync;
  const onInterest = useCallback(
    (summary: ItemSummary, level: number | null) => markAsync({ summary, level, undo: true }).catch(() => undefined),
    [markAsync],
  );

  /** How many cards stand in a row of the grid, for the up and down arrows. */
  const columns = () => {
    if (layout === "list" || !grid.current) return 1;
    return getComputedStyle(grid.current).gridTemplateColumns.split(" ").length;
  };

  // Keys of the board; a work's dialog has its own while it is open — this board's, or one a link opened over it
  useEffect(() => {
    if (opened !== null) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      if (workDialogOpen() || calm.locked) return;
      if ((e.target as HTMLElement).closest("input, textarea, select, [role=dialog], [role=menu]")) return;
      const move = (to: number) => {
        e.preventDefault();
        const next = Math.max(0, Math.min(rows.length - 1, to));
        select(next);
        const summary = rows[next];
        if (summary) cards.current.get(refKey(summary))?.scrollIntoView({ block: "nearest", behavior: "smooth" });
      };
      const at = selected.current;
      switch (e.key) {
        case "ArrowRight":
        case "l":
          return move(at + 1);
        case "ArrowLeft":
        case "h":
          return move(at - 1);
        case "ArrowDown":
        case "j":
          return move(at + columns());
        case "ArrowUp":
        case "k":
          return move(at - columns());
        case "Enter":
        case " ":
          e.preventDefault();
          if (rows[at]) setOpened(at);
          return;
        default:
          if (KEY_GRADES[e.key] && rows[at]) {
            e.preventDefault();
            onRate(rows[at], KEY_GRADES[e.key]);
          }
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  });

  /**
   * The user's word on how far the snippet a work found by the search is shown with answers the line: of
   * that snippet, never of the work whole — another snippet of it is judged apart. The same while the search is.
   */
  const judgeFound = useCallback(
    async (summary: ItemSummary, fit: SearchFit | null) => {
      const match = summary.searchMatch;
      if (!match) return;
      ensureOk(
        await api.PUT("/api/types/{type}/search/judgments", {
          params: { path: { type: type.id } },
          body: { query: search, source: summary.source, item: summary.item, field: match.field, text: match.text, fit: fit ?? undefined },
        }),
      );
    },
    [type.id, search],
  );
  const judge = search ? judgeFound : undefined;

  if (list.isLoading) {
    return (
      <div className="grid grid-cols-[repeat(auto-fill,minmax(20rem,1fr))] gap-4">
        {Array.from({ length: 8 }, (_, i) => (
          // biome-ignore lint/suspicious/noArrayIndexKey: eight alike placeholders while the list loads, never reordered
          <Skeleton key={i} className="aspect-[4/3] rounded-xl" />
        ))}
      </div>
    );
  }
  if (list.isError) return <div className="py-20 text-center text-destructive">{t("ItemBoard.loadFailed", { message: list.error.message })}</div>;
  /** The old list's look while the new one is asked for: dimmed, still to press. */
  const dimmed = cn("transition-opacity duration-200", stale && "opacity-50");
  if (rows.length === 0) {
    const allRated = view === "UNRATED" && !search && !isFiltered(facets) && sources.length === 0 && Object.keys(ranges).length === 0;
    return (
      <>
        <Busy shown={stale} />
        <div className={cn("flex flex-col items-center gap-3 py-24 text-muted-foreground", dimmed)} aria-busy={waiting}>
          <InboxIcon className="size-12 opacity-50" />
          <div className="text-lg">{allRated ? t("ItemBoard.allRated") : t("ItemBoard.nothingFound")}</div>
          {/* Where new works come from: the loads of the menu where the type's sites have any, the extension always */}
          {allRated && (
            <div className="flex flex-col items-center gap-1 text-center text-sm">
              {t(scraping(type).length > 0 ? "ItemBoard.allRatedHint" : "ItemBoard.allRatedHint.browser")}
              <Button variant="link" size="sm" onClick={onExtension}>
                {t("ItemBoard.extension")}
              </Button>
            </div>
          )}
        </div>
      </>
    );
  }

  const View = layout === "grid" ? ItemCard : ItemRow;
  return (
    <>
      <Busy shown={stale || calm.locked} />
      <Refining step={refining} />
      <div
        ref={grid}
        aria-busy={waiting || calm.locked}
        className={cn(
          layout === "grid" ? "grid grid-cols-[repeat(auto-fill,minmax(20rem,1fr))] gap-4" : "flex flex-col gap-2",
          dimmed,
          // The cards moving to their new places take no press, and look so (docs/ui.md 2)
          calm.locked && "pointer-events-none [&_button]:opacity-50",
        )}
      >
        {rows.map((summary, i) => {
          const key = refKey(summary);
          return (
            <View
              key={key}
              ref={refOf(key)}
              type={type}
              summary={summary}
              place={placeOf(summary)}
              index={i}
              scale={scale}
              onSelect={select}
              onOpen={open}
              onRate={onRate}
              onInterest={onInterest}
              onJudge={judge}
            />
          );
        })}
      </div>
      <div ref={sentinel} className="flex justify-center py-8 text-muted-foreground">
        {isFetchingNextPage && <Loader2Icon className="size-6 animate-spin" />}
      </div>
      <ItemDialog
        items={rows}
        placeOf={placeOf}
        index={opened}
        total={total}
        onIndex={(i) => {
          setOpened(i);
          if (i !== null) select(i);
        }}
        onRate={onRateOnScreen}
        ratedLeaves={view === "UNRATED" || view === "UPDATED_AFTER_RATING"}
        onJudge={judge}
      />
    </>
  );
});

/**
 * What the search still does after the version of a page shown, over the list under the sticky header: the works
 * read against the line by the reranker, or the places of the line in their texts looked for. It takes no room, as
 * the bar of a list asked for: the cards do not move as it comes and goes.
 */
function Refining({ step }: { step: PageRefinement | undefined }) {
  const { t } = useTranslation("item");
  return (
    <div className="sticky top-14 z-30 h-0" role="status" aria-live="polite">
      {step && (
        <div className="mx-auto mt-2 flex w-fit items-center gap-2 rounded-full border bg-background/95 px-3 py-1 text-sm text-muted-foreground shadow-sm">
          <Loader2Icon className="size-4 animate-spin motion-reduce:animate-none" aria-hidden />
          {t(`ItemBoard.refining.${step}`)}
        </div>
      )}
    </div>
  );
}

/**
 * The thin bar running over the list while its new list is asked for: under the sticky header, so it is
 * seen wherever the list is scrolled; still, of the width of the list, when motion is to be reduced. It
 * takes no room: the list does not move as it comes and goes.
 */
function Busy({ shown }: { shown: boolean }) {
  return (
    <div className="sticky top-14 z-30 -mb-0.5 h-0.5 overflow-hidden" aria-hidden>
      {shown && <div className="h-full w-1/3 animate-[list-busy_1.1s_ease-in-out_infinite] bg-primary motion-reduce:w-full motion-reduce:animate-none motion-reduce:opacity-60" />}
    </div>
  );
}
