import { partialMatchKey, type QueryKey, type UseQueryOptions, type UseQueryResult, useIsFetching, useQuery, useQueryClient } from "@tanstack/react-query";
import { RefreshCwIcon } from "lucide-react";
import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Button } from "@/components/ui/button";
import { usePref } from "@/lib/usePref";
import { cn } from "@/lib/utils";

/** How often an area may read its data again; 0 — only when the user presses. */
const EVERY = [0, 1_000, 2_000, 5_000, 10_000, 30_000, 60_000];

/** How often an area reads till the user chooses: only when pressed. */
const UNCHOSEN = 0;

/** How often a reading is asked again while what it shows is under way — a job, a computation asked for —, whatever the choice. */
const PENDING_MS = 1500;

/** The reading of an area: its key and the method of its data, and what else its query is told. */
export type Reading<T> = Omit<UseQueryOptions<T, Error, T, QueryKey>, "refetchInterval">;

/** Whether what was read is under way, so read again soon. */
export type Pending<T> = (data: T | undefined) => boolean;

/**
 * How often the area [id] reads itself again, and the choice of it: kept in the browser's localStorage under
 * `<id>.refresh`, the same wherever on the page the area is read (usePref tells every place of a choice made).
 */
function useEvery(id: string | undefined): [number, (ms: number) => void] {
  const [kept, keep] = usePref<number>(`${id ?? "none"}.refresh`, UNCHOSEN);
  return [id && EVERY.includes(kept) ? kept : UNCHOSEN, keep];
}

/**
 * The data of the area [id] read by [read] as often as the user chose for it, and while what it read is [pending] every
 * 1.5 s: the reading of a part of an area whose choice and button ([RefreshControls]) stand in a heading above it, or
 * that has no heading of its own (the header's status reads as the queue's area does). Of no [id] — a list in a card
 * of another area — never by itself.
 */
export function useRefreshable<T>(id: string | undefined, read: Reading<T>, pending?: Pending<T>): UseQueryResult<T> {
  const [every] = useEvery(id);
  return useQuery({ ...read, refetchInterval: (q) => (pending?.(q.state.data) ? PENDING_MS : every || false) });
}

/**
 * AN AREA THAT READS ITS DATA AGAIN (docs/ui.md, section 5; owner, 2026-12-15: "a common component of the refreshed
 * section: it holds the select box and the buttons, decides itself when to call the refresh, the method handed to it,
 * its result going to the child"): of its [id] it keeps how often the user chose it to read itself, reads by [read] —
 * the query's key and method — as [useRefreshable] says, hands the choice and the button reading it now
 * ([RefreshControls]) to [heading] to stand where the area's heading puts them, and what it read to [children] and to
 * the heading too.
 */
export function Refreshable<T>({
  id,
  read,
  pending,
  also = [],
  controls,
  heading,
  children,
}: {
  id: string;
  read: Reading<T>;
  pending?: Pending<T>;
  /** What else the area shows read anew at the button's press: the parts reading their own data as often. */
  also?: QueryKey[];
  /** The classes of the controls where the heading needs them so: room for a dialog's ✕. */
  controls?: string;
  heading: (controls: ReactNode, read: UseQueryResult<T>) => ReactNode;
  children: (read: UseQueryResult<T>) => ReactNode;
}) {
  const query = useRefreshable(id, read, pending);
  return (
    <>
      {heading(<RefreshControls id={id} reads={[read.queryKey, ...also]} className={controls} />, query)}
      {children(query)}
    </>
  );
}

/**
 * The choice of how often the area [id] reads itself again, and after it the button reading it now — an icon alone:
 * while any of the area's readings [reads] (each a key or the beginning of keys) is under way, by itself or pressed,
 * it turns and takes no press.
 */
export function RefreshControls({ id, reads, className }: { id: string; reads: QueryKey[]; className?: string }) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [every, setEvery] = useEvery(id);
  const fetching = useIsFetching({ predicate: (q) => reads.some((key) => partialMatchKey(q.queryKey, key)) }) > 0;
  const word = (ms: number) =>
    ms === 0 ? t("Refresh.off") : ms < 60_000 ? t("Refresh.seconds", { value: ms / 1000 }) : t("Refresh.minutes", { value: ms / 60_000 });
  return (
    <span className={cn("ml-auto flex items-center gap-1", className)}>
      <label className="flex items-center gap-1.5 text-xs font-normal text-muted-foreground" title={t("Refresh.title")}>
        {t("Refresh.label")}
        <select
          value={every}
          onChange={(e) => setEvery(Number(e.currentTarget.value))}
          className="h-7 rounded-md border bg-background px-1.5 text-foreground"
        >
          {EVERY.map((ms) => (
            <option key={ms} value={ms}>
              {word(ms)}
            </option>
          ))}
        </select>
      </label>
      <Button
        variant="ghost"
        size="icon-sm"
        disabled={fetching}
        title={t("Refresh.now")}
        aria-label={t("Refresh.now")}
        onClick={() => reads.forEach((queryKey) => void queryClient.refetchQueries({ queryKey, type: "active" }))}
      >
        <RefreshCwIcon className={cn(fetching && "animate-spin")} aria-hidden />
      </Button>
    </span>
  );
}
