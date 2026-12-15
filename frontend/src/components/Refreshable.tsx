import { type QueryKey, type UseQueryOptions, type UseQueryResult, useIsFetching, useQuery, useQueryClient } from "@tanstack/react-query";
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

type Props<T> = {
  /**
   * The area: how often it reads is kept in the browser's localStorage under `<id>.refresh`, the same wherever on the
   * page the area is read. Of none — a list in a card of another area — it reads by itself never, and has no controls.
   */
  id?: string;
  /** The key of its query and the method of its data. */
  read: Reading<T>;
  /** Whether what was read is under way: read again every 1.5 s then, whatever the choice. */
  pending?: Pending<T>;
  /** What else the area shows read anew at the button's press: the parts reading their own data as often. */
  also?: QueryKey[];
};

/**
 * AN AREA THAT READS ITS DATA AGAIN (docs/ui.md, section 5; owner, 2026-12-15: "a common component of the refreshed
 * section: it holds the select box and the buttons, decides itself when to call the refresh, the method handed to it,
 * its result going to the child"): it keeps how often the user chose it to read itself, reads by [read] as often, and
 * hands its child what it read and the controls — the choice and the button reading it now —, which the child puts
 * where its heading has them.
 */
export function Refreshable<T>({
  id,
  read,
  pending,
  also = [],
  children,
}: Props<T> & { children: (read: UseQueryResult<T>, controls: ReactNode) => ReactNode }) {
  const [every, choose] = useEvery(id);
  const query = useRead(every, read, pending);
  const controls = id && <RefreshControls every={every} onChoose={choose} reads={[read.queryKey, ...also]} />;
  return children(query, controls);
}

/**
 * The reading of a part that shows no controls of its own — the header's status, the jobs in the header, the model of
 * the grades in its row — read as often as the area [id] it belongs to is chosen to read where that area shows them.
 */
export function useRefreshable<T>(id: string, read: Reading<T>, pending?: Pending<T>): UseQueryResult<T> {
  return useRead(useEvery(id)[0], read, pending);
}

/** How often the area [id] reads, as kept in the browser, and the choice of it; of no area, never by itself. */
function useEvery(id: string | undefined): [number, (ms: number) => void] {
  const [kept, keep] = usePref<number>(`${id ?? "none"}.refresh`, UNCHOSEN);
  return [id && EVERY.includes(kept) ? kept : UNCHOSEN, keep];
}

/** The query of [read], read again every [every] ms, and while what it read is [pending] every 1.5 s. */
function useRead<T>(every: number, read: Reading<T>, pending?: Pending<T>): UseQueryResult<T> {
  return useQuery({ ...read, refetchInterval: (q) => (pending?.(q.state.data) ? PENDING_MS : every || false) });
}

/**
 * A SECTION THAT READS ITS DATA AGAIN, as a card: its heading — its [title], the [actions] of what was read, then the
 * controls of the area put in by the section itself —, its [hint] under it, and what was read given to [children].
 */
export function RefreshableSection<T>({
  title,
  actions,
  hint,
  children,
  ...area
}: Props<T> & {
  title: ReactNode;
  actions?: (read: UseQueryResult<T>) => ReactNode;
  hint?: ReactNode;
  children: (read: UseQueryResult<T>) => ReactNode;
}) {
  return (
    <section className="flex flex-col gap-2 rounded-lg border bg-card p-4">
      <Refreshable {...area}>
        {(read, controls) => (
          <>
            <h2 className="flex items-center gap-2 font-semibold">
              {title}
              <span className="ml-auto flex items-center gap-2">
                {actions?.(read)}
                {controls}
              </span>
            </h2>
            {hint && <p className="text-xs text-muted-foreground">{hint}</p>}
            {children(read)}
          </>
        )}
      </Refreshable>
    </section>
  );
}

/**
 * The choice of how often an area reads itself again, and after it the button reading it now — an icon alone: while
 * any of the area's readings [reads] is under way, by itself or pressed, it turns and takes no press.
 */
function RefreshControls({ every, onChoose, reads }: { every: number; onChoose: (ms: number) => void; reads: QueryKey[] }) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const fetching = useIsFetching({ predicate: (q) => reads.some((key) => JSON.stringify(q.queryKey) === JSON.stringify(key)) }) > 0;
  const word = (ms: number) =>
    ms === 0 ? t("Refresh.off") : ms < 60_000 ? t("Refresh.seconds", { value: ms / 1000 }) : t("Refresh.minutes", { value: ms / 60_000 });
  return (
    <span className="flex items-center gap-1">
      <label className="flex items-center gap-1.5 text-xs font-normal text-muted-foreground" title={t("Refresh.title")}>
        {t("Refresh.label")}
        <select value={every} onChange={(e) => onChoose(Number(e.currentTarget.value))} className="h-7 rounded-md border bg-background px-1.5 text-foreground">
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
        onClick={() => reads.forEach((queryKey) => void queryClient.refetchQueries({ queryKey, exact: true, type: "active" }))}
      >
        <RefreshCwIcon className={cn(fetching && "animate-spin")} aria-hidden />
      </Button>
    </span>
  );
}
