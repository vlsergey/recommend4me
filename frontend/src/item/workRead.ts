import type { QueryClient, QueryKey } from "@tanstack/react-query";
import { api, refKey, unwrap, type ItemDetails, type ItemFacet, type ItemPrediction, type ItemRef } from "@/api/client";
import { applyPrediction, facetsKey, itemKey, predictionKey } from "./lists";

/** How many answers on each work, by "source/item", the application has kept: a read of the work begun before one is stale. */
const kept = new Map<string, number>();

/** How many answers on the work were kept: a read begun at one count and ended at another is stale. */
export const keptOn = (item: ItemRef) => kept.get(refKey(item)) ?? 0;

/** An answer on the work kept, shown by the page: a read of the work begun before it would show the work without it. */
export function answerKept(item: ItemRef) {
  kept.set(refKey(item), keptOn(item) + 1);
}

/**
 * What [read] reads of the work, read so that the page never shows it older than it already does: an answer kept
 * while it was read — the page showing it already, a read of seconds — makes the read stale, and what the page shows
 * under [key] is kept, read anew after the answers' quiet all the same (useCorrections settleLater); of nothing shown
 * yet, read again.
 */
async function readFresh<T>(queryClient: QueryClient, item: ItemRef, key: QueryKey, read: () => Promise<T>): Promise<T> {
  for (;;) {
    const before = keptOn(item);
    const got = await read();
    if (keptOn(item) === before) return got;
    const shown = queryClient.getQueryData<T>(key);
    if (shown) return shown;
  }
}

/** The path of the work [item] in the application's API. */
const pathOf = (item: ItemRef) => ({ params: { path: { source: item.source, item: item.item } } });

/** The work as its sites and the user say it, read of the databases alone: the screen shows it at once. */
export function readWork(queryClient: QueryClient, item: ItemRef): Promise<ItemDetails> {
  return readFresh(queryClient, item, itemKey(item), async () => unwrap(await api.GET("/api/items/{source}/{item}", pathOf(item))));
}

/** The facets of the work, its chances made now by their models: what the answers are given on. */
export function readFacets(queryClient: QueryClient, item: ItemRef): Promise<ItemFacet[]> {
  return readFresh(queryClient, item, facetsKey(item), async () => unwrap(await api.GET("/api/items/{source}/{item}/facets", pathOf(item))));
}

/** The query of the work's details, read by [readWork]. */
export function workQuery(queryClient: QueryClient, item: ItemRef) {
  return { queryKey: itemKey(item), queryFn: () => readWork(queryClient, item) };
}

/** The query of the work's facets, read by [readFacets] apart from the work: the screen shows the work meanwhile. */
export function facetsQuery(queryClient: QueryClient, item: ItemRef) {
  return { queryKey: facetsKey(item), queryFn: () => readFacets(queryClient, item) };
}

/**
 * The query of what the model of the grades makes of the work now, apart from the work and its facets: shown as it
 * comes, the prediction put on the work's card wherever it is shown. Nothing of an answer is shown in it: a read an
 * answer came during is read anew after the quiet.
 */
export function predictionQuery(queryClient: QueryClient, item: ItemRef) {
  return {
    queryKey: predictionKey(item),
    queryFn: async (): Promise<ItemPrediction> => {
      const made = unwrap(await api.GET("/api/items/{source}/{item}/prediction", pathOf(item)));
      applyPrediction(queryClient, item, made);
      return made;
    },
  };
}
