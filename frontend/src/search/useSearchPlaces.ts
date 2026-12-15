import { useEffect, useRef, useState } from "react";
import { api, refKey, unwrap, type ItemSummary, type SearchMatch } from "@/api/client";

/** A place found, and the passage it was found around: shown while the card is shown with that passage. */
type Found = { passage: string; match: SearchMatch };

/**
 * WHERE THE LINE IS SAID IN THE WORKS A SEARCH SHOWS (docs/search.md, "The place"): a work found by meaning comes with
 * the passage nearest, and where in it, or around it, the line is said is asked apart, once its card is shown — the
 * cards shown together, every card with its passage once while the line is the same. What comes is shown in place of
 * the passage; the snippet the user judges stays the passage the card came with. Another line forgets them all.
 */
export function useSearchPlaces(type: string, search: string, rows: ItemSummary[]) {
  const [places, setPlaces] = useState(new Map<string, Found>());
  const asked = useRef(new Set<string>());
  // Another line: what was found for the one before goes, and its works are asked anew
  // biome-ignore lint/correctness/useExhaustiveDependencies: a reset run on a change of the line alone, which it does not read
  useEffect(() => {
    asked.current = new Set();
    setPlaces(new Map());
  }, [type, search]);
  useEffect(() => {
    if (!search) return;
    const shown = rows.filter((card) => {
      const match = card.searchMatch;
      return match?.byMeaning && !asked.current.has(`${refKey(card)}\n${match.text}`);
    });
    if (shown.length === 0) return;
    for (const card of shown) asked.current.add(`${refKey(card)}\n${card.searchMatch?.text}`);
    const passages = new Map(shown.map((card) => [refKey(card), card.searchMatch?.text ?? ""]));
    const ownAsked = asked.current;
    api
      .POST("/api/types/{type}/search/places", {
        params: { path: { type } },
        body: {
          query: search,
          shown: shown.map((card) => ({
            source: card.source,
            item: card.item,
            field: card.searchMatch?.field ?? "",
            text: card.searchMatch?.text ?? "",
          })),
        },
      })
      .then(unwrap)
      .then((found) => {
        // Of a line still searched for: another one's answer is not shown
        if (asked.current !== ownAsked || found.length === 0) return;
        setPlaces((before) => {
          const next = new Map(before);
          for (const f of found) {
            const key = refKey(f);
            next.set(key, { passage: passages.get(key) ?? "", match: f.match });
          }
          return next;
        });
      })
      // A place not found leaves the passage shown, as it is
      .catch(() => undefined);
  }, [type, search, rows]);
  return (card: ItemSummary): SearchMatch | undefined => {
    const found = places.get(refKey(card));
    return found && found.passage === card.searchMatch?.text ? found.match : undefined;
  };
}
