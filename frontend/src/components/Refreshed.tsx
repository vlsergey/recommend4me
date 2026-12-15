import { type QueryKey, type UseQueryOptions, type UseQueryResult, useQuery, useQueryClient } from "@tanstack/react-query";
import { RefreshCwIcon } from "lucide-react";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { AsyncButton } from "@/components/AsyncButton";
import { RefreshSelect } from "@/components/RefreshSelect";
import { useRefresh } from "@/lib/useRefresh";
import { cn } from "@/lib/utils";

/**
 * An area that reads its data again (docs/ui.md, section 5): the key its choice of how often is kept under in the
 * browser, and how often it reads till the user chooses.
 */
export type RefreshArea = { key: string; fallback: number };

/** The reading of an area: its key and the method of its data, and what else its query is told. */
export type Reading<T> = Omit<UseQueryOptions<T, Error, T, QueryKey>, "refetchInterval">;

/** How soon to read again of what was read, when it is not the user's choice alone; false — not by itself. */
export type Interval<T> = (every: number, data: T | undefined) => number | false;

/** How often [area] reads itself again, as the user chose — the same wherever on the page it is asked. */
export function useRefreshOf(area: RefreshArea): number {
  return useRefresh(area.key, area.fallback)[0];
}

/** The key no choice is kept under: of a reading that is of no area, never read again by itself. */
const NO_AREA: RefreshArea = { key: "refresh.none", fallback: 0 };

/**
 * The data of [area] read by [read] as often as the user chose for it, or as [interval] says of what was read where a
 * reading asks itself sooner: the reading of an area whose choice and button ([RefreshControls]) stand in a heading
 * above the part reading it. Of no [area] — a list shown inside another area's window — never by itself.
 */
export function useRefreshedQuery<T>(area: RefreshArea | undefined, read: Reading<T>, interval?: Interval<T>): UseQueryResult<T> {
  const chosen = useRefreshOf(area ?? NO_AREA);
  const every = area ? chosen : 0;
  return useQuery({ ...read, refetchInterval: (q) => (interval ? interval(every, q.state.data) : every || false) });
}

/**
 * AN AREA THAT READS ITS DATA AGAIN (owner, 2026-12-15: "a common component of the refreshed section: the select box
 * and the buttons inside, it decides itself when to call the refresh, the method handed to it, its result going to the
 * child"): it reads by the [read] it is given — the query's key and method — as [useRefreshedQuery] says, makes the
 * choice and the button reading it now ([RefreshControls]) and hands them to [heading] to stand where the area's heading
 * puts them; what it read goes to [children], and to the heading too.
 */
export function Refreshed<T>({
  area,
  read,
  interval,
  also = [],
  controls,
  heading,
  children,
}: {
  area: RefreshArea;
  read: Reading<T>;
  interval?: Interval<T>;
  /** What else the area shows read anew at the button's press: the parts reading their own data as often. */
  also?: QueryKey[];
  /** The classes of the controls where the heading needs them so: room for a dialog's ✕. */
  controls?: string;
  heading: (controls: ReactNode, read: UseQueryResult<T>) => ReactNode;
  children: (read: UseQueryResult<T>) => ReactNode;
}) {
  const query = useRefreshedQuery(area, read, interval);
  return (
    <>
      {heading(<RefreshControls area={area} reads={[read.queryKey, ...also]} className={controls} />, query)}
      {children(query)}
    </>
  );
}

/**
 * The choice of how often an area reads itself again, kept under its [area]'s key, and after it the button reading it
 * now — an icon alone, busy while its own reading is under way, its failure told: the queries of [reads] (each a key or
 * the beginning of keys) shown on the page read anew.
 */
export function RefreshControls({ area, reads, className }: { area: RefreshArea; reads: QueryKey[]; className?: string }) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [every, setEvery] = useRefresh(area.key, area.fallback);
  const readNow = () => Promise.all(reads.map((queryKey) => queryClient.refetchQueries({ queryKey, type: "active" }, { throwOnError: true })));
  return (
    <span className={cn("ml-auto flex items-center gap-1", className)}>
      <RefreshSelect every={every} onChange={setEvery} />
      <AsyncButton variant="ghost" size="icon-sm" icon={<RefreshCwIcon />} title={t("Refresh.now")} aria-label={t("Refresh.now")} onClick={readNow} />
    </span>
  );
}
