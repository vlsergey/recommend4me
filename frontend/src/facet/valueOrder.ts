import { useRef } from "react";
import type { FacetValueInfo } from "@/api/client";

/** The user has answered on the value: it is the work's by the user's word, or taken away by it. */
export const decided = (v: FacetValueInfo) => v.corrected !== undefined && v.corrected !== null;

/**
 * The first order of a facet's values: the server's — by the model's chance, the likeliest first,
 * the user's answers aside, a rejected value too, a value the model has no chance of after them;
 * and a tag above another before it, whatever its chance.
 */
function firstOrder(values: { key: string }[]): string[] {
  return values.map((v) => v.key);
}

/**
 * The values in the order they were first shown in: an answer changes how a value looks, never
 * where it is — the next value stays under the cursor — until the card is opened again. A value
 * that comes later goes after them.
 */
export function useStableOrder<T extends { key: string }>(values: T[]): T[] {
  const order = useRef<string[]>([]);
  const known = new Set(order.current);
  const fresh = firstOrder(values.filter((v) => !known.has(v.key)));
  if (fresh.length > 0) order.current = [...order.current, ...fresh];
  const at = new Map(order.current.map((k, i) => [k, i]));
  return [...values].sort((a, b) => (at.get(a.key) ?? 0) - (at.get(b.key) ?? 0));
}

/**
 * The offers that came after the values were first shown: the server refills them as they are
 * answered on, and they stand after a quiet line, not among the first — in a line of groups, the
 * first of them in each group.
 */
export function useLaterOffers(values: FacetValueInfo[]): ReadonlySet<string> {
  const first = useRef<Set<string> | null>(null);
  if (first.current === null && values.length > 0) first.current = new Set(values.map((v) => v.key));
  const seen = first.current;
  return new Set(values.filter((v) => v.offered && seen !== null && !seen.has(v.key)).map((v) => v.key));
}
