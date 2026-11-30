import { useCallback, useRef } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { api, refKey, unwrap, type ItemFacet, type ItemSummary } from "@/api/client";
import { patchLists } from "./lists";

/** A card still without what its sites' databases say (CardPart.SITES): its grade unknown, not to be graded. */
const unsited = (card: ItemSummary) => card.partial === "SITES";

/** A card still without its facets. */
const unfaceted = (card: ItemSummary) => card.facets === undefined;

/** What a card still lacks, after what came of it: none, its facets, or what its sites say. */
const partOf = (sited: boolean, faceted: boolean): ItemSummary["partial"] => (!sited ? "SITES" : !faceted ? "FACETS" : undefined);

/** The [card] with what its sites say, [sited]: what the page told of it — the search — kept, and its facets if come. */
const withSites = (card: ItemSummary, sited: ItemSummary): ItemSummary => ({
  ...sited,
  searchMatch: card.searchMatch,
  searchFit: card.searchFit,
  facets: card.facets,
  partial: partOf(true, !unfaceted(card)),
});

/** The [card] with its [facets]. */
const withFacets = (card: ItemSummary, facets: ItemFacet[]): ItemSummary => ({ ...card, facets, partial: partOf(!unsited(card), true) });

/**
 * The card [fresh] of a page as the screen shows it already, [shown]: what is read of its sites not read again (owner,
 * 2026-11-30: "or does not request it, if it already sees these cards on the current screen"), what the page tells
 * anew taken — the prediction, the chance of interest, what the search found.
 */
export function asShown(fresh: ItemSummary, shown: ItemSummary | undefined): ItemSummary {
  if (!shown || (unsited(shown) && unfaceted(shown))) return fresh;
  return { ...shown, prediction: fresh.prediction, interestChance: fresh.interestChance, searchMatch: fresh.searchMatch, searchFit: fresh.searchFit };
}

/** A change of the cards of a list: every card by its key, those [changed] as their function makes them. */
export type CardsChange = (cards: ItemSummary[]) => ItemSummary[];

/**
 * THE CARDS OF THE LIST FILLED BY THE INTERFACE ITSELF: a page comes as the index of the list holds its cards
 * (listItems), and of those it does not show whole yet the board reads what their sites say (readItemCards) and their
 * facets (readItemFacets), the two at once, each card once while its reading is at work. What comes is put into every
 * list of the [type] kept ([patchLists]), into what the board holds beside them ([alsoChange]: the early version of a
 * search's page) and into what the screen shows ([onScreen]) at once, so a version read next takes it. A reading that
 * failed leaves its cards as they were, read again with the next page that shows them.
 */
export function useCardFill(type: string, onScreen: React.RefObject<Map<string, ItemSummary>>, alsoChange: (change: CardsChange) => void) {
  const queryClient = useQueryClient();
  const asking = useRef({ sites: new Set<string>(), facets: new Set<string>() });
  return useCallback(
    (cards: ItemSummary[]) => {
      const put = (changed: Map<string, (card: ItemSummary) => ItemSummary>) => {
        const change: CardsChange = (list) => list.map((c) => changed.get(refKey(c))?.(c) ?? c);
        patchLists(queryClient, type, change);
        alsoChange(change);
        for (const [key, made] of changed) {
          const shown = onScreen.current.get(key);
          if (shown) onScreen.current.set(key, made(shown));
        }
      };
      /** The cards [missing] read by [read], each one's change by [merge], those at work not asked again. */
      const ask = <T extends { source: string; item: number }>(
        at: Set<string>,
        missing: ItemSummary[],
        read: (items: { source: string; item: number }[]) => Promise<T[]>,
        merge: (card: ItemSummary, came: T) => ItemSummary,
      ) => {
        const asked = missing.filter((c) => !at.has(refKey(c)));
        if (asked.length === 0) return;
        const keys = asked.map(refKey);
        for (const k of keys) at.add(k);
        read(asked.map(({ source, item }) => ({ source, item })))
          .then((came) => put(new Map(came.map((c) => [refKey(c), (card: ItemSummary) => merge(card, c)]))))
          // Left as they were: read again with the next page that shows them
          .catch(() => undefined)
          .finally(() => {
            for (const k of keys) at.delete(k);
          });
      };
      ask(
        asking.current.sites,
        cards.filter(unsited),
        async (items) => unwrap(await api.POST("/api/types/{type}/items/cards", { params: { path: { type } }, body: { items } })),
        withSites,
      );
      ask(
        asking.current.facets,
        cards.filter(unfaceted),
        async (items) => unwrap(await api.POST("/api/types/{type}/items/facets", { params: { path: { type } }, body: { items } })),
        (card, came) => withFacets(card, came.facets),
      );
    },
    [queryClient, type, onScreen, alsoChange],
  );
}
