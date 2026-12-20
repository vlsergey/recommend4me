import { hashKey, type InfiniteData, type QueryClient, type QueryKey } from "@tanstack/react-query";
import { sameItem, type ItemDetails, type ItemPage, type ItemPrediction, type ItemQuery, type ItemRef, type ItemSummary } from "@/api/client";
import type { SortChoice } from "./sort";

/** Invalidating a list by type also invalidates its counts. Only the pages contain cards. */
export const ITEMS = "items";

export function pageKey(type: string, filters: ItemQuery, sort: SortChoice, search: string) {
  return [ITEMS, type, "pages", filters, sort, search] as const;
}

export function countKey(type: string, filters: ItemQuery) {
  return [ITEMS, type, "count", filters] as const;
}

export function itemKey(ref: ItemRef): QueryKey {
  return ["item", ref.source, ref.item];
}

/** The key of the facets of the work, made by their models apart from it: under its key, read anew whenever it is. */
export function facetsKey(ref: ItemRef): QueryKey {
  return [...itemKey(ref), "facets"];
}

/** The key of what the model of the grades makes of the work, apart from it: under its key, read anew whenever it is. */
export function predictionKey(ref: ItemRef): QueryKey {
  return [...itemKey(ref), "prediction"];
}

type Lists = InfiniteData<ItemPage>;

function eachList(queryClient: QueryClient, change: (data: Lists, key: QueryKey) => Lists) {
  for (const [key] of queryClient.getQueriesData<Lists>({ queryKey: [ITEMS], predicate: (q) => q.queryKey[2] === "pages" })) {
    queryClient.setQueryData<Lists>(key, (data) => (data ? change(data, key) : data));
  }
}

/** The cards of every loaded list of the [type] as [change] makes them: their order is not touched. */
export function patchLists(queryClient: QueryClient, type: string, change: (cards: ItemSummary[]) => ItemSummary[]) {
  for (const [key] of queryClient.getQueriesData<Lists>({ queryKey: [ITEMS, type, "pages"] })) {
    queryClient.setQueryData<Lists>(key, (data) => data && { ...data, pages: data.pages.map((page) => ({ ...page, items: change(page.items) })) });
  }
}

/** The card of an item is replaced in place in every loaded list: its order is not touched. */
export function replaceInLists(queryClient: QueryClient, updated: ItemSummary) {
  eachList(queryClient, (data) => ({
    ...data,
    pages: data.pages.map((page) => ({ ...page, items: page.items.map((s) => (sameItem(s, updated) ? updated : s)) })),
  }));
}

/** A card of the work the item is of: its own, or that of another item linked to it. */
function ofWork(card: ItemSummary, item: ItemSummary): boolean {
  return sameItem(card, item) || card.work === item.work;
}

/**
 * The card after a grade of an item of its work: the item's own card is replaced; the card of
 * another item of the work takes the grade over — the work is graded, on whichever site.
 */
function graded(card: ItemSummary, updated: ItemSummary): ItemSummary {
  if (sameItem(card, updated)) return updated;
  const { grade, updatedAfterRating, previousGrade, previousGradeVersion } = updated;
  return { ...card, grade, updatedAfterRating, previousGrade, previousGradeVersion };
}

/**
 * A grade changed: a card graded in the "unrated" view leaves it at once, so the next one moves
 * up under the cursor; one ungraded in the "rated" view leaves that. Elsewhere it is replaced.
 */
export function applyGrade(queryClient: QueryClient, updated: ItemSummary) {
  // The same work can occur on several pages and in several sorts of one filter.
  const changed = new Set<string>();
  eachList(queryClient, (data, key) => {
    const [, type, , filters, , search] = key as ReturnType<typeof pageKey>;
    const leaves =
      (filters.view === "UNRATED" && updated.grade) ||
      (filters.view === "RATED" && !updated.grade) ||
      (filters.view === "UPDATED_AFTER_RATING" && !updated.updatedAfterRating);
    if (leaves && !search && data.pages.some((page) => page.items.some((s) => ofWork(s, updated)))) {
      const count = countKey(type, filters);
      const hash = hashKey(count);
      if (!changed.has(hash)) {
        changed.add(hash);
        queryClient.setQueryData<number>(count, (n) => n === undefined ? n : Math.max(0, n - 1));
      }
    }
    return {
      ...data,
      pages: data.pages.map((page) => {
        const had = page.items.some((s) => ofWork(s, updated));
        return {
          ...page,
          total: leaves && had && page.total != null ? Math.max(0, page.total - 1) : page.total,
          items: leaves ? page.items.filter((s) => !ofWork(s, updated)) : page.items.map((s) => (ofWork(s, updated) ? graded(s, updated) : s)),
        };
      }),
    };
  });
}

/**
 * A mark of interest changed: the item's card is replaced in place and every other card of its
 * work takes the mark over, as the application writes it to each. The order waits for the model.
 */
export function applyInterest(queryClient: QueryClient, updated: ItemSummary) {
  eachList(queryClient, (data) => ({
    ...data,
    pages: data.pages.map((page) => ({
      ...page,
      items: page.items.map((s) => (sameItem(s, updated) ? updated : ofWork(s, updated) ? { ...s, interest: updated.interest } : s)),
    })),
  }));
}

/**
 * A word kept on a work shown — a mark of a picture or a review, a verdict on a match — put into the work as it is
 * shown: nothing is read again because of it (docs/ui.md, section 4).
 */
export function keptOnWork(queryClient: QueryClient, item: ItemRef, change: (d: ItemDetails) => ItemDetails) {
  queryClient.setQueryData<ItemDetails>(itemKey(item), (d) => d && change(d));
}

/** A word kept on what the model of the grades made of a work shown — a mark, a verdict on a match — put into it so. */
export function keptOnPrediction(queryClient: QueryClient, item: ItemRef, change: (made: ItemPrediction) => ItemPrediction) {
  queryClient.setQueryData<ItemPrediction>(predictionKey(item), (made) => made && change(made));
}

/** The card [summary] with the prediction [made] now of its work, over the one the list keeps. */
function withMade(summary: ItemSummary, made: ItemPrediction | undefined): ItemSummary {
  return made ? { ...summary, prediction: made.prediction, modelInterest: made.modelInterest } : summary;
}

/** The prediction made now of the work [item]: on its screen and on its card in every loaded list. */
export function applyPrediction(queryClient: QueryClient, item: ItemRef, made: ItemPrediction) {
  queryClient.setQueryData<ItemDetails>(itemKey(item), (d) => d && { ...d, summary: withMade(d.summary, made) });
  eachList(queryClient, (data) => ({
    ...data,
    pages: data.pages.map((page) => ({ ...page, items: page.items.map((s) => (sameItem(s, item) ? withMade(s, made) : s)) })),
  }));
}

/**
 * New details of an item from a correction or a download: the dialog and the lists get them at once — the card with
 * the prediction made last of the work, not the one the list keeps —, and what the models make of the work is read
 * anew, its facets and its prediction.
 */
export function applyDetails(queryClient: QueryClient, details: ItemDetails, asked: ItemRef) {
  const shown = { ...details, summary: withMade(details.summary, queryClient.getQueryData<ItemPrediction>(predictionKey(asked))) };
  queryClient.setQueryData(itemKey(asked), shown);
  if (!sameItem(asked, details.summary)) queryClient.setQueryData(itemKey(details.summary), shown);
  replaceInLists(queryClient, shown.summary);
  for (const item of [asked, details.summary]) {
    queryClient.invalidateQueries({ queryKey: facetsKey(item) });
    queryClient.invalidateQueries({ queryKey: predictionKey(item) });
  }
}
